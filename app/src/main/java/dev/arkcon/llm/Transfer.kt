package dev.arkcon.llm

import android.app.*
import android.content.*
import android.os.*
import kotlinx.coroutines.*
import java.io.*
import java.net.*
import java.security.MessageDigest
import java.util.Locale

const val SIZE = 2481831936L
const val SHA = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415"
const val URL_MODEL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/ee5aff3ceb300961612fa38b314dd4ff8dfabea0/gemma-4-E2B-it.litertlm"
val Context.model get() = File(noBackupFilesDir,"gemma.litertlm")
val Context.part get() = File(noBackupFilesDir,"gemma.part")

suspend fun File.verified(): Boolean {
    if(length()!=SIZE) return false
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
    return md.digest().joinToString("") { "%02x".format(it) } == SHA
}

class Transfer: Service() {
    private val ark get() = application as Ark
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val nm by lazy { getSystemService(NotificationManager::class.java)!! }
    private var work:Job?=null
    private lateinit var lock:PowerManager.WakeLock
    override fun onBind(intent:Intent?)=null
    private fun note(s:String,p:Int) = Notification.Builder(this,"model")
        .setContentTitle("ARK ONE. • Gemma 4 E2B").setContentText(s)
        .setSmallIcon(android.R.drawable.stat_sys_download).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this,0,Intent(this,Chat::class.java),PendingIntent.FLAG_IMMUTABLE))
        .setProgress(100,p.coerceAtLeast(0),p<0).setOngoing(true).build()
    private var last=0L
    private fun progress(s:String,p:Int=-1) {
        ark.status.value=State("Download",s,p)
        val now=SystemClock.elapsedRealtime()
        if(now-last>2000 || p<0) {
            last=now
            runCatching { nm.notify(1,note(s,p)) }
        }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,id:Int):Int {
        if(work?.isActive==true) return START_NOT_STICKY
        nm.createNotificationChannel(NotificationChannel("model","Model download",NotificationManager.IMPORTANCE_LOW))
        startForeground(1,note("Connecting…",-1))
        lock=getSystemService(PowerManager::class.java)!!.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ark:model")
        lock.acquire(6*3600000L)
        work=scope.launch {
            val result=runCatching {
                if(part.length()>SIZE) check(part.delete())
                for(i in 0..5) {
                    try {
                        while(part.length()<SIZE) receive()
                        break
                    } catch(e:IOException) {
                        if(i==5) throw e
                        progress("Connection interrupted. Retrying…")
                        delay(2000L shl i)
                    }
                }
                progress("Checking SHA-256…",100)
                if(!part.verified()) {
                    part.delete()
                    error("Download corrupted. Please retry.")
                }
                check(part.renameTo(model)) { "Could not install the verified model." }
            }
            withContext(Dispatchers.Main) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                result.fold({ark.installed()},{ark.fail(it)})
            }
        }
        return START_NOT_STICKY
    }
    private suspend fun receive() {
        var pos=part.length()
        val c=URL(URL_MODEL).openConnection() as HttpURLConnection
        try {
            c.connectTimeout=20000
            c.readTimeout=35000
            c.setRequestProperty("Accept-Encoding","identity")
            if(pos>0) c.setRequestProperty("Range","bytes=$pos-")
            when(val code=c.responseCode) {
                206 -> {
                    val range=c.getHeaderField("Content-Range").orEmpty()
                    check(range.matches(Regex("bytes $pos-[0-9]+/$SIZE"))) { "Unexpected download range." }
                }
                200 -> pos=0L
                else -> throw IOException("Model server returned HTTP $code. Retry on Wi-Fi.")
            }
            val start=pos
            var tick=0L
            c.inputStream.use { input ->
                FileOutputStream(part,pos>0).use { out ->
                    val buf=ByteArray(256*1024)
                    while(pos<SIZE) {
                        currentCoroutineContext().ensureActive()
                        val n=input.read(buf)
                        if(n<0) break
                        check(pos+n<=SIZE) { "Wrong model size." }
                        out.write(buf,0,n)
                        pos+=n
                        val now=SystemClock.elapsedRealtime()
                        if(now-tick>=300 || pos==SIZE) {
                            tick=now
                            val p=(pos*100/SIZE).toInt()
                            progress(String.format(Locale.US,"%d%%  •  %.1f / 2481.8 MB",p,pos/1e6),p)
                        }
                    }
                }
            }
            if(pos==start) throw EOFException("Download paused. Tap Retry.")
        } finally { c.disconnect() }
    }
    override fun onTimeout(startId:Int,fgsType:Int) {
        ark.fail(IOException("Android paused the download. Tap Retry."))
        stopSelf()
    }
    override fun onDestroy() {
        scope.cancel()
        if(::lock.isInitialized && lock.isHeld) lock.release()
        super.onDestroy()
    }
}
