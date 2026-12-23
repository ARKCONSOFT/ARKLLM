package dev.arkcon.llm

import android.app.Activity
import android.os.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class Chat:Activity() {
    private val ark get()=application as Ark
    private val ui=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private val accent=Color.rgb(220,20,60)
    private val muted=Color.rgb(177,179,193)
    private fun box(c:Int)=GradientDrawable().apply { setColor(c);cornerRadius=dp(18).toFloat() }
    private fun label(s:String,size:Int,c:Int=Color.WHITE)=TextView(this).apply {
        text=s; textSize=size.toFloat();setTextColor(c);setLineSpacing(dp(2).toFloat(),1f)
    }
    private fun column()=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
    private lateinit var messages:LinearLayout
    private lateinit var scroll:ScrollView
    private lateinit var welcome:LinearLayout
    private lateinit var title:TextView
    private lateinit var caption:TextView
    private lateinit var status:TextView
    private lateinit var progress:ProgressBar
    private lateinit var field:FrameLayout
    private lateinit var input:EditText
    private lateinit var action:Button
    private lateinit var mic:ImageButton
    private lateinit var options:TextView
    private lateinit var voice:Voice
    private lateinit var content:LinearLayout
    private lateinit var screen:FrameLayout
    private lateinit var pdf:PdfPlugin
    private var splashDone=false
    private var splashView:FrameLayout?=null
    private var splashPlayer:VideoView?=null
    private val splashHandler=Handler(Looper.getMainLooper())
    private val splashTimeout=Runnable { finishSplash() }
    private val locked by lazy { getSharedPreferences("gate",MODE_PRIVATE).getBoolean("lock",false) }
    private var auth:CancellationSignal?=null
    private var foreground=false
    private var authorized=false
    private lateinit var replyActions:LinearLayout
    private var previous=listOf<Turn>()
    private var last:TextView?=null
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        splashDone=savedInstanceState?.getBoolean("splash_done") ?: false
        pdf=PdfPlugin(this,ui)
        pdf.restore(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        voice=Voice(this,ark) { render(ark.status.value,ark.turns.value) }
        if(locked) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val root=column().apply {
            setBackgroundColor(Color.BLACK)
            setOnApplyWindowInsetsListener { v,i ->
                val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left+dp(18),b.top+dp(14),b.right+dp(18),b.bottom+dp(12));i
            }
        }
        val header=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        val model=column()
        model.addView(label("Gemma 4 E2B",19).apply {
            setTypeface(null,Typeface.BOLD);maxLines=1
            setAutoSizeTextTypeUniformWithConfiguration(13,19,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        })
        status=label("",13,muted).apply { setPadding(0,dp(3),0,0) }
        model.addView(status)
        header.addView(model,LinearLayout.LayoutParams(0,-2,1f))
        options=label("",14,muted).apply {
            gravity=Gravity.CENTER
            setOnClickListener {voice.options()}
            contentDescription="Voice language and hands-free settings"
        }
        header.addView(options,dp(52),dp(48))
        header.addView(ImageView(this).apply {
            val id=resources.getIdentifier("ark_wordmark","drawable",packageName)
            setImageResource(id);scaleType=ImageView.ScaleType.FIT_CENTER
            contentDescription="ARK LLM. by arkcon"
        },dp(106),dp(46))
        root.addView(header)
        val pluginRow=LinearLayout(this).apply {gravity=Gravity.END or Gravity.CENTER_VERTICAL}
        pluginRow.addView(Switch(this).apply {
            text="Speaker";setTextColor(Color.WHITE);textSize=15f
            switchPadding=dp(8);gravity=Gravity.CENTER_VERTICAL
            isChecked=voice.readAloud
            contentDescription="Read Gemma replies aloud in the selected voice language"
            setOnCheckedChangeListener { _,enabled -> voice.readAloud=enabled }
        },LinearLayout.LayoutParams(0,dp(48),1f).apply {rightMargin=dp(12)})
        pluginRow.addView(Button(this).apply {
            text="Plugins";isAllCaps=false;setTextColor(Color.WHITE)
            setPadding(dp(14),0,dp(14),0);background=box(Color.rgb(34,34,38))
            setOnClickListener { pdf.show() }
            contentDescription="Manage built-in plugins"
        },LinearLayout.LayoutParams(-2,dp(44)))
        root.addView(pluginRow)
        root.addView(View(this).apply { setBackgroundColor(Color.rgb(40,40,44)) },
            LinearLayout.LayoutParams(-1,dp(1)).apply { topMargin=dp(12) })
        progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList=android.content.res.ColorStateList.valueOf(accent)
        }
        root.addView(progress,-1,dp(8))
        scroll=ScrollView(this)
        val inside=column()
        welcome=column().apply { setPadding(dp(8),dp(72),dp(8),dp(20)) }
        welcome.addView(label("ON DEVICE",12,accent).apply { letterSpacing=.16f })
        title=label("",28).apply { setPadding(0,dp(12),0,dp(10));setTypeface(null,Typeface.BOLD) }
        caption=label("",16,muted)
        welcome.addView(title);welcome.addView(caption)
        inside.addView(welcome)
        messages=column();inside.addView(messages)
        replyActions=LinearLayout(this).apply {
            gravity=Gravity.END
            visibility=View.GONE
        }
        fun replyButton(title:String,block:(Turn)->Unit) {
            replyActions.addView(Button(this).apply {
                text=title;isAllCaps=false
                setOnClickListener {
                    if(!voice.active && ark.status.value.phase=="Ready") ark.turns.value.lastOrNull()?.let(block)
                }
            })
        }
        replyButton("Read aloud") {voice.readOnce(it.answer)}
        replyButton("Continue") {
            ark.send(it.question,resume=true) {answer->if(canPresentPdf()) voice.readTyped(answer)}
            bottom()
        }
        inside.addView(replyActions)
        scroll.addView(inside)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val bar=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        mic=ImageButton(this).apply {
            setImageDrawable(getDrawable(resources.getIdentifier("i_mic","drawable",packageName)))
            setColorFilter(accent)
            background=box(Color.rgb(31,31,35))
            contentDescription="Start voice chat"
            setOnClickListener {
                if(voice.active) voice.finish()
                else {
                    getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken,0)
                    voice.begin()
                }
            }
        }
        bar.addView(mic,LinearLayout.LayoutParams(dp(48),dp(50)).apply {rightMargin=dp(8)})
        field=FrameLayout(this)
        val brand=label("",12,Color.WHITE).apply {
            text=android.text.SpannableString("arkcon").apply {
                setSpan(android.text.style.ForegroundColorSpan(accent),3,4,33)
            }
            setTypeface(null,Typeface.BOLD)
            letterSpacing=.09f
            setBackgroundColor(Color.BLACK)
            setPadding(dp(5),0,dp(5),0)
        }
        val inset=(brand.lineHeight+1)/2+dp(2)
        input=EditText(this).apply {
            id=12345;isSaveEnabled=!locked
            hint="Message Gemma"
            textSize=16f
            setSingleLine(true)
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(16),dp(12),dp(12),dp(12))
            minimumHeight=dp(56)
            fun outline(focus:Boolean) {
                background=GradientDrawable().apply {
                    cornerRadius=dp(5).toFloat()
                    setColor(Color.BLACK)
                    setStroke(dp(if(focus) 2 else 1),if(focus) accent else muted)
                }
            }
            outline(false)
            setOnFocusChangeListener { _,focused -> outline(focused) }
            setOnEditorActionListener { _,key,_ ->
                if(key==android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    if(ark.status.value.phase=="Ready") action.performClick()
                    true
                } else false
            }
        }
        field.addView(input,FrameLayout.LayoutParams(-1,-2).apply { topMargin=inset;bottomMargin=inset })
        field.addView(brand,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START).apply {
            marginStart=dp(11);topMargin=dp(2)
        })
        bar.addView(field,LinearLayout.LayoutParams(0,-2,1f).apply { rightMargin=dp(8) })
        action=Button(this).apply {
            isAllCaps=false;setTextColor(Color.BLACK);background=box(accent)
            setOnClickListener {
                if(voice.active) { voice.finish();return@setOnClickListener }
                when(ark.status.value.phase) {
                    "Install" -> {
                        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0)
                            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),1)
                        ark.download()
                    }
                    "Idle","Retry" -> ark.start()
                    "Generating" -> ark.stop()
                    "Ready" -> {
                        val q=input.text.toString().trim()
                        if(q.toByteArray().size>1320) input.error="Please shorten this message to 1,320 UTF-8 bytes."
                        else if(q.isNotEmpty()) {
                            if(q.equals("/pdf",true) || q.startsWith("/pdf ",true)) {
                                if(!pdf.enabled) { input.error="Enable the PDF plugin first.";return@setOnClickListener }
                                val ask=q.drop(4).trim()
                                if(ask.isEmpty()) { input.text.clear();pdf.edit(latestPdfAnswer().orEmpty()) }
                                else if(requestPdfDraft(ask)) input.text.clear()
                                else input.error="Please shorten the PDF request or wait for Gemma."
                            } else { input.text.clear();ark.send(q) {answer->if(canPresentPdf()) voice.readTyped(answer)}; bottom() }
                        }
                    }
                }
            }
        }
        bar.addView(action,LinearLayout.LayoutParams(-2,dp(50)))
        root.addView(bar)
        content=root
        screen=FrameLayout(this).apply {setBackgroundColor(Color.BLACK)}
        if(locked) {
            content.visibility=View.INVISIBLE
            content.isClickable=true
            screen.addView(Button(this).apply { text="Unlock ARK LLM";setOnClickListener {unlock()} },
                FrameLayout.LayoutParams(-2,-2,Gravity.CENTER))
        }
        screen.addView(content,-1,-1)
        setContentView(screen)
        ui.launch { combine(ark.status,ark.turns) { s,t -> s to t }.collect { (s,t) -> render(s,t) } }
    }
    private fun beginSplash() {
        if(splashDone || splashView!=null) return
        val overlay=FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK);isClickable=true;isFocusable=true
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val player=VideoView(this)
        splashView=overlay;splashPlayer=player
        // The chat stays behind an opaque overlay until playback finishes.
        overlay.addView(player,FrameLayout.LayoutParams(-1,-1,Gravity.CENTER))
        screen.addView(overlay,FrameLayout.LayoutParams(-1,-1))
        try {
            val id=resources.getIdentifier("ark_splash","raw",packageName)
            check(id!=0)
            player.setOnPreparedListener { media ->
                media.isLooping=false;media.setVolume(0f,0f)
                if(foreground && !splashDone) player.start()
            }
            player.setOnCompletionListener { finishSplash() }
            player.setOnErrorListener { _,_,_ -> finishSplash();true }
            player.setVideoURI(android.net.Uri.parse("android.resource://$packageName/$id"))
            splashHandler.postDelayed(splashTimeout,1500)
        } catch(e:Exception) {finishSplash()}
    }
    private fun finishSplash() {
        if(splashDone) return
        splashDone=true
        splashHandler.removeCallbacks(splashTimeout)
        runCatching { splashPlayer?.stopPlayback() }
        splashPlayer=null
        splashView?.let {screen.removeView(it)}
        splashView=null
        if(foreground) activateChat()
    }
    private fun activateChat() {
        if(locked && !authorized) unlock() else showChat()
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("splash_done",splashDone)
        pdf.save(outState)
        super.onSaveInstanceState(outState)
    }
    fun canPresentPdf()=foreground && (!locked || authorized) && !isFinishing && !isDestroyed
    fun latestPdfAnswer():String? {
        val turns=ark.turns.value
        val complete=if(ark.status.value.phase=="Generating") turns.dropLast(1) else turns
        return complete.lastOrNull {it.answer.isNotBlank()}?.answer
    }
    fun requestPdfDraft(request:String):Boolean {
        if(!pdf.enabled || pdf.busy || voice.active || ark.status.value.phase!="Ready" || request.isBlank()) return false
        val prompt="Write a complete plain-text document in the requested language. Use readable headings and paragraphs. Request: "+request.trim()
        if(prompt.toByteArray().size>1320) return false
        ark.send(prompt,isolated=true,complete={answer ->
            if(answer!=null && foreground && (!locked || authorized) && !isFinishing && !isDestroyed && pdf.enabled)
                pdf.edit(answer)
        })
        bottom()
        return true
    }
    @Deprecated("Handled by the Android Storage Access Framework.")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:android.content.Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==PdfPlugin.SAVE_REQUEST) pdf.result(resultCode==RESULT_OK,data?.data)
    }
    private fun bottom() { scroll.post { scroll.scrollTo(0,scroll.getChildAt(0).height) } }
    private fun render(s:State,t:List<Turn>) {
        status.text=if(voice.active) voice.phase else s.line
        options.text=voice.badge
        options.isEnabled=!voice.active
        mic.visibility=if(s.phase=="Ready" || s.phase=="Generating") View.VISIBLE else View.GONE
        mic.isEnabled=s.phase=="Ready" || voice.active
        mic.alpha=if(mic.isEnabled) 1f else .4f
        mic.contentDescription=if(voice.active) "End voice chat" else "Start voice chat"
        mic.setColorFilter(if(voice.active) Color.BLACK else accent)
        mic.background=box(if(voice.active) accent else Color.rgb(31,31,35))
        val chat=s.phase=="Ready" || s.phase=="Generating"
        val setup=s.phase in listOf("Install","Download")
        progress.visibility=if(s.phase in listOf("Checking","Loading","Download","Closing")) View.VISIBLE else View.GONE
        progress.isIndeterminate=s.percent<0
        if(s.percent>=0) progress.progress=s.percent
        field.visibility=if(chat) View.VISIBLE else View.GONE
        input.isEnabled=s.phase=="Ready" && !voice.active
        action.text=if(voice.active) "Stop" else when(s.phase) {
            "Ready" -> "Send"
            "Generating" -> "Stop"
            "Install" -> "Download  •  2.48 GB"
            "Idle" -> "Reload"
            else -> "Retry"
        }
        action.visibility=if(chat || s.phase in listOf("Retry","Install","Idle")) View.VISIBLE else View.GONE
        val actionWidth=if(chat) dp(74) else -1
        if(action.layoutParams.width!=actionWidth) action.layoutParams=LinearLayout.LayoutParams(actionWidth,dp(50))
        welcome.visibility=if(t.isEmpty() || setup) View.VISIBLE else View.GONE
        title.text=when {
            setup -> "Set up offline chat"
            chat -> "What’s on your mind?"
            s.phase=="Retry" -> "Setup needs attention"
            else -> "Getting ready…"
        }
        caption.text=if(setup) "Use Wi-Fi for the one-time download from Hugging Face. You can turn off the screen. Interrupted downloads resume on retry."
            else "Turn on Speaker to hear replies. Select EN or ML for voice. Hands-free needs Speaker on."
        replyActions.visibility=if(s.phase=="Ready" && !voice.active && !t.lastOrNull()?.answer.isNullOrBlank()) View.VISIBLE else View.GONE
        if(t==previous) return
        val follow=!scroll.canScrollVertically(1) || previous.isEmpty() || t.size>previous.size
        if(t.size!=previous.size || t.dropLast(1)!=previous.dropLast(1) || t.lastOrNull()?.question!=previous.lastOrNull()?.question) {
            messages.removeAllViews()
            t.forEach { turn ->
                messages.addView(label(turn.question,16).apply {
                    setTextIsSelectable(true);background=box(Color.rgb(55,40,50));setPadding(dp(15),dp(12),dp(15),dp(12))
                },LinearLayout.LayoutParams(-2,-2).apply { gravity=Gravity.END;leftMargin=dp(30);topMargin=dp(12) })
                messages.addView(label("GEMMA",11,accent).apply { letterSpacing=.14f;setPadding(0,dp(20),0,dp(6)) })
                last=label(turn.answer.ifEmpty { "…" },17).apply { setTextIsSelectable(true);setPadding(0,0,0,dp(18)) }
                messages.addView(last)
            }
        }
        last?.text=t.lastOrNull()?.answer?.ifEmpty { if(s.phase=="Generating") "…" else "No reply" }
        previous=t
        if(follow) bottom()
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==73) voice.permission(results.firstOrNull()==0)
    }
    private fun showChat() {
        if(!foreground) return
        content.visibility=View.VISIBLE
        ark.enter()
    }
    private fun unlock() {
        if(auth!=null) return
        val signal=CancellationSignal()
        auth=signal
        val methods=android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Unlock ARK LLM")
            .setAllowedAuthenticators(methods).build()
            .authenticate(signal,mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                    if(auth===signal) {auth=null;authorized=true;showChat()}
                }
                override fun onAuthenticationError(code:Int,msg:CharSequence?) { if(auth===signal) auth=null }
            })
    }
    override fun onStart() {
        super.onStart()
        foreground=true
        if(splashDone) activateChat() else beginSplash()
    }
    override fun onStop() {
        foreground=false;authorized=false
        if(!splashDone) finishSplash()
        if(locked) {content.visibility=View.INVISIBLE;pdf.closeDialogs()}
        voice.leave()
        ark.leave()
        super.onStop()
    }
    override fun onDestroy() {
        splashHandler.removeCallbacks(splashTimeout)
        runCatching {splashPlayer?.stopPlayback()}
        pdf.destroy(isChangingConfigurations)
        auth?.cancel();auth=null;ui.cancel();super.onDestroy()
    }
}
