package dev.arkcon.llm

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Toast
import java.util.Locale

const val HEAR2READ="org.hear2read.h2rng"

fun installedSpeechEngines(host:Activity):Map<String,String> {
    val pm=host.packageManager
    return pm.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),0)
        .filter {it.serviceInfo.enabled && it.serviceInfo.exported}
        .associate {it.serviceInfo.packageName to it.loadLabel(pm).toString()}
}

fun isOfflineVoice(v:android.speech.tts.Voice?,target:Locale)=v!=null &&
    v.locale.language==target.language && !v.isNetworkConnectionRequired &&
    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()

class SpeechSettings(private val host:Activity,private val sample:(String)->Unit) {
    private val prefs=host.getSharedPreferences("voice",Context.MODE_PRIVATE)
    private val ui=Handler(Looper.getMainLooper())
    private var current:AlertDialog?=null
    private var probe:TextToSpeech?=null
    private fun engine(tag:String)=prefs.getString("engine."+tag,"").orEmpty()
    private fun name(tag:String)=if(tag=="ml-IN") "Malayalam" else "English"
    private fun toast(s:String)=Toast.makeText(host,s,Toast.LENGTH_LONG).show()
    fun close() {
        current?.dismiss()
        current=null
        release()
    }
    private fun release() {
        ui.removeCallbacksAndMessages(null)
        val t=probe
        probe=null
        runCatching {t?.shutdown()}
    }
    fun show() {
        close()
        val engines=installedSpeechEngines(host)
        fun selection(tag:String):String {
            val id=engine(tag)
            val title=if(id.isEmpty()) "Automatic" else engines[id] ?: "Unavailable"
            return name(tag)+"  •  "+title
        }
        val speed=prefs.getInt("speed",100)
        val items=arrayOf(selection("ml-IN"),selection("en-US"),"Speech speed  •  "+speed+"%",
            "Test Malayalam","Test English",if(HEAR2READ in engines) "Open Hear2Read NG" else "Get Hear2Read NG",
            "Android voice settings")
        current=AlertDialog.Builder(host).setTitle("Offline voices").setItems(items) { _,i->
            when(i) {
                0,1->chooseEngine(if(i==0) "ml-IN" else "en-US",engines)
                2->{
                    val speeds=listOf(70,80,90,100,110,120,130,150)
                    current=AlertDialog.Builder(host).setTitle("Speech speed")
                        .setSingleChoiceItems(speeds.map {it.toString()+"%"}.toTypedArray(),speeds.indexOf(speed)) { _,index->
                            prefs.edit().putInt("speed",speeds[index]).apply()
                            show()
                        }.setNegativeButton("Back") {_,_->show()}.show()
                }
                3->sample("നമസ്കാരം. മലയാളം വ്യക്തമായി കേൾക്കുന്നുണ്ടോ?")
                4->sample("Hello. Can you hear this English voice clearly?")
                5->{
                    val intent=host.packageManager.getLaunchIntentForPackage(HEAR2READ) ?:
                        Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+HEAR2READ))
                    runCatching {host.startActivity(intent)}.onFailure {toast("Open Hear2Read NG from Google Play.")}
                }
                else->runCatching {host.startActivity(Intent("com.android.settings.TTS_SETTINGS"))}
                    .onFailure {toast("Search Android settings for Text-to-speech.")}
            }
        }.setNegativeButton("Close",null).show()
    }
    private fun save(tag:String,id:String,voice:String) {
        prefs.edit().putString("engine."+tag,id).putString("voice."+tag,voice).apply()
        show()
    }
    private fun chooseEngine(tag:String,engines:Map<String,String>) {
        val ids=listOf("")+engines.keys.sortedBy {engines[it]}
        val labels=ids.map {if(it.isEmpty()) "Automatic" else engines[it]+"\n"+it}
        current=AlertDialog.Builder(host).setTitle(name(tag)+" engine")
            .setSingleChoiceItems(labels.toTypedArray(),ids.indexOf(engine(tag))) {d,i->
                d.dismiss()
                if(i==0) save(tag,"","") else chooseVoice(tag,ids[i])
            }.setNegativeButton("Back") {_,_->show()}.show()
    }
    private fun chooseVoice(tag:String,id:String) {
        val wait=AlertDialog.Builder(host).setTitle(name(tag)).setMessage("Checking installed offline voices…")
            .setNegativeButton("Cancel",null).show()
        current=wait
        wait.setOnDismissListener {release()}
        fun unavailable() {
            wait.dismiss()
            current=AlertDialog.Builder(host).setTitle("No offline voice found")
                .setMessage("Download a "+name(tag)+" voice in the selected engine, then try again. Your selection has not changed.")
                .setPositiveButton("Back") {_,_->show()}.show()
        }
        ui.postDelayed({if(wait.isShowing) unavailable()},12000)
        try {
            probe=TextToSpeech(host.applicationContext,{result->
                ui.post {
                    if(!wait.isShowing) return@post
                    val t=probe ?: return@post
                    val locale=Locale.forLanguageTag(tag)
                    val names=runCatching {
                        check(result==TextToSpeech.SUCCESS)
                        t.setLanguage(locale)
                        (t.voices.orEmpty().toList()+listOfNotNull(t.voice))
                            .filter {isOfflineVoice(it,locale)}.map {it.name}.distinct().sorted()
                    }.getOrDefault(emptyList())
                    if(names.isEmpty()) {unavailable();return@post}
                    wait.dismiss()
                    val choices=listOf("")+names
                    val selected=if(engine(tag)==id) prefs.getString("voice."+tag,"").orEmpty() else ""
                    current=AlertDialog.Builder(host).setTitle(name(tag)+" offline voice")
                        .setSingleChoiceItems(choices.map {it.ifEmpty {"Engine default"}}.toTypedArray(),choices.indexOf(selected)) {_,i->
                            save(tag,id,choices[i])
                        }.setNegativeButton("Back") {_,_->show()}.show()
                }
            },id)
        } catch(e:Exception) {unavailable()}
    }
}
