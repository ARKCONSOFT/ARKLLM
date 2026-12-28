package dev.arkcon.llm

import android.app.*
import android.content.*
import android.os.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.*
import java.net.*
import java.security.MessageDigest
import java.util.Locale

val Ark.model get() = File(noBackupFilesDir,selected.filename)
val Ark.part get() = File(noBackupFilesDir,selected.key+".part")

suspend fun File.verified(spec:LocalModel): Boolean {
    if(length()!=spec.bytes) return false
    val md=MessageDigest.getInstance("SHA-256")
    inputStream().use {
        val buf=ByteArray(1024*1024)
        while(true) {
            currentCoroutineContext().ensureActive()
            val n=it.read(buf)
            if(n<0) break
            md.update(buf,0,n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) } == spec.digest
}

class Transfer: Service() {
    // A cancelled HTTP read can outlive its service. Serialize access to the partial file.
    private companion object { val fileAccess=Mutex() }
    private val ark get() = application as Ark
    private lateinit var spec:LocalModel
    private val part get()=File(noBackupFilesDir,spec.key+".part")
    private val model get()=File(noBackupFilesDir,spec.filename)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val nm by lazy { getSystemService(NotificationManager::class.java)!! }
    private var work:Job?=null
    private lateinit var lock:PowerManager.WakeLock
    override fun onBind(intent:Intent?)=null
    private fun note(s:String,p:Int) = Notification.Builder(this,"model")
        .setContentTitle("ARK ONE. • ${spec.title}").setContentText(s)
        .setSmallIcon(android.R.drawable.stat_sys_download).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this,0,Intent(this,Chat::class.java),PendingIntent.FLAG_IMMUTABLE))
        .setProgress(100,p.coerceAtLeast(0),p<0).setOngoing(true).build()
    private var last=0L
    private suspend fun progress(s:String,p:Int=-1) = withContext(Dispatchers.Main.immediate) {
        ark.status.value=State("Download",s,p)
        val now=SystemClock.elapsedRealtime()
        if(now-last>2000 || p<0) {
            last=now
            runCatching { nm.notify(1,note(s,p)) }
        }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,id:Int):Int {
        if(work?.isActive==true) return START_NOT_STICKY
        try {
            spec=ark.selected
            nm.createNotificationChannel(NotificationChannel("model","Model download",NotificationManager.IMPORTANCE_LOW))
            startForeground(1,note("Connecting…",-1))
            lock=getSystemService(PowerManager::class.java)!!.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ark:model")
            lock.acquire(6*3600000L)
        } catch(e:RuntimeException) {
            ark.fail(e)
            stopSelf(id)
            return START_NOT_STICKY
        }
        work=scope.launch {
            val result=runCatching {
                fileAccess.withLock { install() }
            }
            withContext(Dispatchers.Main) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                result.fold({ark.installed()},{ark.fail(it)})
            }
        }
        return START_NOT_STICKY
    }
    private suspend fun install() {
        currentCoroutineContext().ensureActive()
        if(part.length()>spec.bytes) check(part.delete())
        for(i in 0..5) {
            try {
                if(part.length()<spec.bytes) receive()
                if(part.length()!=spec.bytes) throw EOFException("Download incomplete. Tap Retry.")
                break
            } catch(e:IOException) {
                if(i==5) throw e
                progress("Connection interrupted. Retrying…")
                delay(2000L shl i)
            }
        }
        progress("Checking SHA-256…",100)
        if(!part.verified(spec)) {
            currentCoroutineContext().ensureActive()
            check(part.delete()) {"Could not remove incomplete download. Check storage."}
            error("Model checksum mismatch. Tap Retry for a fresh download.")
        }
        currentCoroutineContext().ensureActive()
        try {
            android.system.Os.rename(part.absolutePath,model.absolutePath)
        } catch(e:android.system.ErrnoException) {
            error("Could not install verified file (errno ${e.errno}). File retained. Check storage and retry.")
        }
    }
    private suspend fun receive() {
        var pos=part.length()
        val c=URL(spec.url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout=20000
            c.readTimeout=35000
            c.setRequestProperty("Accept-Encoding","identity")
            if(pos>0) c.setRequestProperty("Range","bytes=$pos-")
            when(val code=c.responseCode) {
                206 -> {
                    val range=c.getHeaderField("Content-Range").orEmpty()
                    check(range.matches(Regex("bytes $pos-[0-9]+/${spec.bytes}"))) { "Unexpected download range." }
                }
                200 -> pos=0L
                else -> throw IOException("Model server returned HTTP $code. Retry on Wi-Fi.")
            }
            val expected=c.contentLengthLong
            check(expected<0 || expected in 1L..(spec.bytes-pos)) { "Unexpected model response length." }
            check(noBackupFilesDir.usableSpace>=spec.spaceNeeded(pos)) {"Free storage for the remaining download plus 800 MB, then retry."}
            val start=pos
            var tick=0L
            c.inputStream.use { input ->
                FileOutputStream(part,pos>0).buffered(128*1024).use { out ->
                    val buf=ByteArray(256*1024)
                    while(pos<spec.bytes) {
                        currentCoroutineContext().ensureActive()
                        val n=input.read(buf)
                        currentCoroutineContext().ensureActive()
                        if(n<0) break
                        check(pos+n<=spec.bytes) { "Wrong model size." }
                        out.write(buf,0,n)
                        pos+=n
                        val now=SystemClock.elapsedRealtime()
                        if(now-tick>=300 || pos==spec.bytes) {
                            tick=now
                            val p=(pos*100/spec.bytes).toInt()
                            progress(String.format(Locale.US,"%d%%  •  %.1f / %.1f MB",p,pos/1e6,spec.bytes/1e6),p)
                        }
                    }
                }
            }
            if(pos==start || (expected>=0 && pos-start!=expected)) throw EOFException("Download paused. Tap Retry.")
        } finally { c.disconnect() }
    }
    override fun onTimeout(startId:Int,fgsType:Int) {
        work?.cancel()
        ark.fail(IOException("Android paused the download. Tap Retry."))
        stopSelf()
    }
    override fun onDestroy() {
        scope.cancel()
        if(::lock.isInitialized && lock.isHeld) lock.release()
        super.onDestroy()
    }
}
