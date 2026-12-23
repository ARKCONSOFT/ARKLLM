package dev.arkcon.llm

import android.app.*
import android.content.*
import android.database.sqlite.*
import com.google.ai.edge.litertlm.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class State(val phase:String,val line:String,val percent:Int=-1)
class History(ctx:Context):SQLiteOpenHelper(ctx,"chat.db",null,1) {
    override fun onCreate(db:SQLiteDatabase) = db.execSQL("CREATE TABLE turns(id INTEGER PRIMARY KEY, q TEXT, a TEXT)")
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int) {}
    fun recent()=readableDatabase.rawQuery("SELECT q,a FROM turns ORDER BY id DESC LIMIT 60",null).use {
        buildList { while(it.moveToNext()) add(Turn(it.getString(0),it.getString(1))) }.reversed()
    }
    fun save(t:Turn)=writableDatabase.execSQL("INSERT INTO turns(q,a) VALUES(?,?)",arrayOf(t.question,t.answer))
}
const val SYSTEM="You are a helpful local assistant. Answer clearly in the user's language."
// UTF-8 bytes conservatively budget text tokens, plus room for role markers.
fun window(history:List<Turn>,q:String,instruction:String=SYSTEM):List<Turn> {
    var left=2048-512-96-instruction.toByteArray().size-q.toByteArray().size
    return history.asReversed().filter { it.answer.isNotBlank() }.takeWhile {
        left-=it.question.toByteArray().size+it.answer.toByteArray().size+32
        left>=0
    }.reversed()
}

class Ark:Application() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    val status=MutableStateFlow(State("Idle","Checking device…"))
    val turns=MutableStateFlow<List<Turn>>(emptyList())
    private val db by lazy { CompatibleHistory(this) }
    private var engine:Engine?=null
    private var backend=""
    private var visible=false
    private var timer:Job?=null
    private var pendingRelease=false
    private var verified=false
    @Volatile private var active:Conversation?=null
    @Volatile private var stopped=false
    fun fail(e:Throwable) {
        status.value=State("Retry",e.message?.take(180) ?: "Unable to continue. Please retry.")
    }
    fun enter() {
        visible=true
        pendingRelease=false
        timer?.cancel()
        if(status.value.phase=="Idle") start()
    }
    fun leave() {
        visible=false
        timer=scope.launch { delay(120000); if(!visible) release() }
    }
    fun start() {
        if(status.value.phase !in listOf("Idle","Retry")) return
        status.value=State("Checking","Checking local files…")
        scope.launch {
            try {
                turns.value=withContext(Dispatchers.IO){ db.recent() }
                if(engine!=null) { ready(); return@launch }
                if(!verified) verified=withContext(Dispatchers.IO) {
                    if(model.verified()) true else {
                        if(model.exists()) check(model.delete())
                        check(noBackupFilesDir.usableSpace>=4_000_000_000L) { "Free at least 4 GB of storage, then retry." }
                        false
                    }
                }
                if(verified) installed()
                else {
                    status.value=State("Install","Gemma 4 E2B  •  2.48 GB")
                }
            } catch(e:Throwable) { fail(e) }
        }
    }
    fun download() {
        if(status.value.phase!="Install") return
        status.value=State("Download","Connecting…")
        try { startForegroundService(Intent(this,Transfer::class.java)) } catch(e:Exception) { fail(e) }
    }
    fun installed() {
        verified=true
        if(!visible) { status.value=State("Idle","Model installed"); return }
        status.value=State("Loading","Loading Gemma on this device…")
        scope.launch {
            try {
                engine=withContext(Dispatchers.IO) {
                    val info=ActivityManager.MemoryInfo()
                    getSystemService(ActivityManager::class.java)!!.getMemoryInfo(info)
                    check(!info.lowMemory) { "Low RAM. Close other apps and retry." }
                    fun open(gpu:Boolean):Engine {
                        val e=Engine(EngineConfig(modelPath=model.path,backend=if(gpu) Backend.GPU() else Backend.CPU(),
                            cacheDir=cacheDir.path,maxNumTokens=2048))
                        try {
                            e.initialize()
                            backend=if(gpu) "GPU" else "CPU"
                            return e
                        } catch(t:Throwable) { runCatching { e.close() }; throw t }
                    }
                    if(info.totalMem<4_000_000_000L) open(false)
                    else try { open(true) } catch(e:Exception) { open(false) } catch(e:LinkageError) { open(false) }
                }
                ready()
            } catch(e:Throwable) { fail(e) }
        }
    }
    private fun ready() {
        status.value=State("Ready","Offline  •  $backend")
        if(pendingRelease) release()
    }
    fun stop() {
        stopped=true
        val c=active
        scope.launch(Dispatchers.Default) { runCatching { c?.cancelProcess() } }
    }
    fun send(q:String,spokenLanguage:String?=null,isolated:Boolean=false,complete:((String?)->Unit)?=null) {
        if(status.value.phase!="Ready" || q.isBlank()) { complete?.invoke(null);return }
        val runner=engine ?: run {complete?.invoke(null);return}
        val old=turns.value.takeLast(59)
        stopped=false
        status.value=State("Generating","Responding  •  $backend")
        turns.value=old+Turn(q)
        scope.launch {
            val answer=StringBuilder()
            var problem:Throwable?=null
            try {
                withContext(Dispatchers.Default) {
                    val base=if(spokenLanguage==null) SYSTEM else "Answer in $spokenLanguage in 1-3 short spoken sentences. Use plain text."
                    val prefs=getSharedPreferences("work",MODE_PRIVATE)
                    val memory=memoryPrompt(prefs.getString("profile","").orEmpty(),prefs.getString("rules","").orEmpty())
                    val system=if((base+memory+q).toByteArray().size<=1440) base+memory else base
                    val prior=window(if(isolated) emptyList() else old,q,system).flatMap { listOf(Message.user(it.question),Message.model(it.answer)) }
                    val config=ConversationConfig(systemInstruction=Contents.of(system),initialMessages=prior,
                        samplerConfig=SamplerConfig(topK=40,topP=0.9,temperature=0.7),maxOutputToken=if(spokenLanguage==null) 512 else 256)
                    runner.createConversation(config).use { c ->
                        active=c
                        try {
                            if(!stopped) c.sendMessageStream(q).collect { chunk ->
                                if(stopped) { c.cancelProcess(); throw CancellationException() }
                                answer.append(chunk.contents.toString())
                                turns.value=old+Turn(q,answer.toString())
                            }
                        } finally { active=null }
                    }
                }
            } catch(t:Throwable) { if(!stopped) problem=t }
            val turn=Turn(q,answer.toString())
            turns.value=old+turn
            try { withContext(Dispatchers.IO) { db.save(turn) } }
            catch(t:Throwable) { problem=Exception("Could not save chat. Check free storage.") }
            if(problem==null) ready() else fail(problem)
            complete?.invoke(turn.answer.takeIf { !stopped && problem==null && it.isNotBlank() })
        }
    }
    private fun release() {
        pendingRelease=true
        if(status.value.phase in listOf("Generating","Loading")) return
        val e=engine ?: return
        engine=null
        status.value=State("Closing","Releasing memory…")
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { e.close() } }
            status.value=State("Idle","Model paused to free memory")
            if(visible && !pendingRelease) start()
        }
    }
    override fun onTrimMemory(level:Int) {
        super.onTrimMemory(level)
        if(level in 10..15 || level>=40) release()
    }
    override fun onLowMemory() { super.onLowMemory(); release() }
}
