package dev.arkcon.llm

import android.app.*
import android.content.*
import android.os.*
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.*
import android.speech.tts.*
import android.widget.Toast
import java.util.Locale

class Voice(private val host:Activity,private val ark:Ark,private val update:()->Unit) {
    private val prefs=host.getSharedPreferences("voice",Context.MODE_PRIVATE)
    private val ml get()=prefs.getBoolean("ml",false)
    private val loop get()=prefs.getBoolean("loop",false)
    private val language get()=if(ml) "Malayalam" else "English"
    private val locale get()=if(ml) "ml-IN" else "en-US"
    val badge get()=(if(ml) "ML" else "EN")+(if(loop) " ↻" else "")+" ▾"
    val active get()=phase.isNotEmpty()
    var phase=""
        private set
    private val handler=Handler(Looper.getMainLooper())
    private var generation=0
    private var recognizer:SpeechRecognizer?=null
    private var speaker:TextToSpeech?=null
    private var settings:AlertDialog?=null
    private val voices=SpeechSettings(host) {readOnce(it)}
    private var waiting=false
    private fun current(id:Int)=generation==id && active && !host.isFinishing && !host.isDestroyed
    private fun sayStatus(text:String) { phase=text;update() }
    private fun toast(s:String)=Toast.makeText(host,s,Toast.LENGTH_LONG).show()
    fun options(start:Boolean=false) {
        if(active) return
        val choices=arrayOf("English  •  One question","Malayalam  •  One question","English  •  Hands-free","Malayalam  •  Hands-free")
        settings=AlertDialog.Builder(host).setTitle("Voice chat")
            .setSingleChoiceItems(choices,(if(ml) 1 else 0)+(if(loop) 2 else 0)) { dialog,i->
                prefs.edit().putBoolean("ml",i%2==1).putBoolean("loop",i>=2).apply()
                dialog.dismiss()
                update()
                if(start) begin()
            }.setPositiveButton("Voices") {_,_->voices.show()}
            .setNeutralButton("Test speaker") {_,_->
                readOnce(if(ml) "നമസ്കാരം. ശബ്ദ പരിശോധന വിജയിച്ചു." else "Hello. This is a speaker test.")
            }.setNegativeButton("Cancel",null).showSecure()
    }
    fun begin() {
        if(active || ark.status.value.phase!="Ready") return
        if(!prefs.contains("ml")) { options(true);return }
        if(host.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0) {
            waiting=true
            host.requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO),73)
            return
        }
        if(!SpeechRecognizer.isOnDeviceRecognitionAvailable(host)) {
            toast("No on-device speech recognition. Check Android offline speech settings.");return
        }
        val id=++generation
        listen(id)
    }
    var readAloud:Boolean
        get()=prefs.getBoolean("readAloud",false)
        set(value) {
            prefs.edit().putBoolean("readAloud",value).apply()
            if(!value && (phase.startsWith("Speaking") || phase.startsWith("Preparing") || phase.startsWith("Hands-free"))) finish()
        }
    fun readTyped(answer:String?) {
        if(!readAloud || active || answer.isNullOrBlank()) return
        play(++generation,answer,false)
    }
    fun readOnce(answer:String) {
        if(!active && answer.isNotBlank() && ark.status.value.phase!="Generating")
            play(++generation,answer,false,true)
    }
    private fun speechError(message:String) {
        finish()
        if(host.isFinishing || host.isDestroyed) return
        settings=AlertDialog.Builder(host).setTitle("Speaker")
            .setMessage(message+" Check media volume, Bluetooth and installed offline voices.")
            .setPositiveButton("Voice settings") {_,_->
                runCatching {host.startActivity(Intent("com.android.settings.TTS_SETTINGS"))}
                    .onFailure {toast("Search Android Settings for Text-to-speech.")}
            }.setNegativeButton("Close",null).showSecure()
    }
    private fun play(id:Int,answer:String,fromMic:Boolean,once:Boolean=false,engine:String?=null) {
        if(!readAloud && !once) {finish();return}
        val audio=host.getSystemService(AudioManager::class.java)
        if(audio.getStreamVolume(AudioManager.STREAM_MUSIC)==0) {
            speechError("Media volume is zero.");return
        }
        val tag=speechTag(answer,locale)
        val selected=prefs.getString("engine."+tag,"").orEmpty()
        val requested=prefs.getString("voice."+tag,"").orEmpty()
        val engines=installedSpeechEngines(host)
        val order=speechEngineOrder(selected,engines.keys.toList(),null)
        if(order.isEmpty()) {speechError("Selected engine is missing. Choose another in EN / ML → Voices.");return}
        val chosen=engine ?: order.first()
        val target=Locale.forLanguageTag(tag)
        val name=if(tag=="ml-IN") "Malayalam" else "English"
        sayStatus("Preparing $name voice…")
        handler.postDelayed({if(current(id) && phase.startsWith("Preparing")) speechError("Voice service timed out.")},12000)
        try {
            speaker=TextToSpeech(host.applicationContext, { result ->
                handler.post {
                    if(!current(id)) return@post
                    val t=speaker ?: return@post
                    val ok=runCatching {
                        check(result==TextToSpeech.SUCCESS)
                        t.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        t.setSpeechRate(speechSpeed(prefs.getInt("speed",100)))
                        val loaded=t.setLanguage(target)>=0 && isOfflineVoice(t.voice,target)
                        (loaded && (requested.isEmpty() || t.voice?.name==requested)) ||
                            t.voices.orEmpty().filter {isOfflineVoice(it,target) && (requested.isEmpty() || it.name==requested)}
                                .sortedByDescending {it.locale.toLanguageTag()==tag}
                                .any {t.setVoice(it)==TextToSpeech.SUCCESS}
                    }.getOrDefault(false)
                    if(!ok) {
                        val alternative=if(chosen==null) runCatching {
                            speechEngineOrder(selected,engines.keys.toList(),t.defaultEngine).getOrNull(1)
                        }.getOrNull() else null
                        if(alternative!=null) {
                            releaseSpeech()
                            play(++generation,answer,fromMic,once,alternative)
                        } else speechError("No usable offline $name voice. Install the language in Text-to-speech settings.")
                        return@post
                    }
                    var started=false
                    handler.postDelayed({if(current(id) && !started) speechError("The voice engine did not start playback.")},15000)
                    t.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                        override fun onStart(s:String?){handler.post {started=true}}
                        override fun onError(s:String?) { handler.post {if(current(id)) speechError("Android could not play the reply.")} }
                        override fun onDone(s:String?) {
                            if(s!="last") return
                            handler.post {
                                if(!current(id)) return@post
                                if(!fromMic || !loop || !readAloud) finish()
                                else {
                                    releaseSpeech()
                                    sayStatus("Hands-free • Next question…")
                                    handler.postDelayed({if(current(id)) listen(++generation)},650)
                                }
                            }
                        }
                    })
                    speak(answer,name+(chosen?.let {engines[it]}?.let {" • "+it} ?: ""))
                }
            },chosen)
        } catch(e:Exception) { finish("Could not start speech output.") }
    }
    fun permission(granted:Boolean) {
        if(!waiting) return
        waiting=false
        if(granted) begin() else toast("Allow microphone access for voice chat. Typing still works.")
    }
    private fun listen(id:Int) {
        if(!current(id)) return
        if(ark.status.value.phase!="Ready") {finish();return}
        sayStatus("Starting microphone…")
        try {
            val r=SpeechRecognizer.createOnDeviceSpeechRecognizer(host)
            recognizer=r
            handler.postDelayed({if(current(id) && recognizer===r) finish("Listening timed out. Tap the mic again.")},60000)
            r.setRecognitionListener(object:RecognitionListener {
                private fun live()=current(id) && recognizer===r
                override fun onReadyForSpeech(p:Bundle?) { if(live()) sayStatus("Listening • $language") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v:Float) {}
                override fun onBufferReceived(b:ByteArray?) {}
                override fun onEndOfSpeech() { if(live()) sayStatus("Recognizing…") }
                override fun onEvent(k:Int,b:Bundle?) {}
                override fun onPartialResults(b:Bundle?) {}
                override fun onError(k:Int) {
                    if(!live()) return
                    finish(when(k) {
                        6,7 -> "I didn’t catch that. Tap the mic to try again."
                        12,13 -> "Install offline $language speech recognition data."
                        8 -> "Microphone busy. Close other voice apps and retry."
                        else -> "Offline speech input unavailable ($k). Check $language language data."
                    })
                }
                override fun onResults(b:Bundle?) {
                    if(!live()) return
                    recognizer=null
                    r.destroy()
                    val q=b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                    if(q.isEmpty()) { finish("No speech detected.");return }
                    if(q.toByteArray().size>1320) { finish("Please ask a shorter question.");return }
                    sayStatus("Thinking…")
                    ark.send(q,language) { answer ->
                        if(current(id)) {
                            if(answer.isNullOrBlank()) finish() else play(id,answer,true)
                        }
                    }
                }
            })
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1))
        } catch(e:Exception) { finish("Could not open the microphone.") }
    }
    private fun speak(answer:String,name:String) {
        val t=speaker ?: return finish()
        sayStatus("Speaking • $name")
        val parts=speechParts(answer)
        for((i,s) in parts.withIndex()) {
            val ok=runCatching {
                t.speak(s,if(i==0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,null,
                    if(i==parts.lastIndex) "last" else "part$i")
            }.getOrNull()
            if(ok!=TextToSpeech.SUCCESS) {speechError("Android could not play the reply.");return}
        }
    }
    fun finish(message:String?=null) {
        generation++
        waiting=false
        handler.removeCallbacksAndMessages(null)
        val r=recognizer;recognizer=null
        runCatching {r?.cancel();r?.destroy()}
        releaseSpeech()
        if(active && ark.status.value.phase=="Generating") ark.stop()
        if(active) sayStatus("")
        if(message!=null) toast(message)
    }
    private fun releaseSpeech() {
        val t=speaker;speaker=null
        runCatching {t?.stop();t?.shutdown()}
    }
    fun leave() {voices.close();settings?.dismiss();finish()}
}
