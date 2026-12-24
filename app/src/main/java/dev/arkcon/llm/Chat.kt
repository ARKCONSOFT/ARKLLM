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
    private lateinit var brand:TextView
    private lateinit var bar:LinearLayout
    private lateinit var person:Persona
    private var editor:android.app.AlertDialog?=null
    private val greetingPrefs by lazy {getSharedPreferences("persona",MODE_PRIVATE)}
    private var greetingIndex=0
    private var opening=true
    private var openingHour=0
    private fun rotateGreeting() {
        greetingIndex=(greetingPrefs.getInt("last",-1)+1)%6
        greetingPrefs.edit().putInt("last",greetingIndex).apply()
        openingHour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    }
    private lateinit var voice:Voice
    private lateinit var content:LinearLayout
    private lateinit var screen:FrameLayout
    private lateinit var pdf:PdfPlugin
    private lateinit var topic:TextView
    private lateinit var compose:ImageButton
    private var historyDialog:android.app.AlertDialog?=null

    private val locked by lazy { getSharedPreferences("gate",MODE_PRIVATE).getBoolean("lock",false) }
    private var auth:CancellationSignal?=null
    private var foreground=false
    private var authorized=false
    private val learning by lazy { Learning(this) }
    private lateinit var replyActions:LinearLayout
    private var lastState:State?=null
    private var previous=listOf<Turn>()
    private var last:TextView?=null
    private var floating:PopupWindow?=null
    private fun iconButton(icon:String,name:String,click:()->Unit)=ImageButton(this).apply {
        setImageResource(resources.getIdentifier("ic_"+icon,"drawable",packageName))
        contentDescription=name
        tooltipText=name
        scaleType=ImageView.ScaleType.CENTER
        setPadding(0,0,0,0)
        imageTintList=android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_pressed),intArrayOf(android.R.attr.state_focused),intArrayOf()),
            intArrayOf(accent,accent,muted))
        background=android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x39dc143c),null,
            GradientDrawable().apply {shape=GradientDrawable.OVAL;setColor(Color.WHITE)})
        setOnClickListener {click()}
    }

    private fun showMenu(anchor:View) {
        floating?.dismiss()
        val items=column().apply {setPadding(dp(6),dp(6),dp(6),dp(6))}
        val page=ScrollView(this).apply {addView(items)}
        val frame=Rect()
        anchor.getWindowVisibleDisplayFrame(frame)
        val width=minOf(dp(280),maxOf(dp(160),frame.width()-dp(32)))
        val panel=PopupWindow(page,width,ViewGroup.LayoutParams.WRAP_CONTENT,true).apply {
            setBackgroundDrawable(box(Color.rgb(30,30,35)).apply {setStroke(dp(1),Color.rgb(54,54,62))})
            elevation=dp(12).toFloat()
            isOutsideTouchable=true
            setOnDismissListener {floating=null}
        }
        fun row(name:String,enabled:Boolean=true,action:()->Unit) {
            items.addView(label(name,16).apply {
                isEnabled=enabled
                alpha=if(enabled) 1f else .45f
                gravity=Gravity.CENTER_VERTICAL
                minimumHeight=dp(48)
                setPadding(dp(14),dp(8),dp(14),dp(8))
                isFocusable=enabled
                setBackgroundResource(android.R.drawable.list_selector_background)
                setOnClickListener {panel.dismiss();action()}
            },-1,-2)
        }
        row("Chat history") {history()}
        row("Sales drafts") {salesExamples()}
        row("Saved corrections") {learning.list()}
        row("Speaker   " + if(voice.readAloud) "On" else "Off") {voice.readAloud=!voice.readAloud}
        row("Tools, memory & PDFs") {pdf.show()}
        row("Voice chat settings",!voice.active) {voice.options()}
        row("Personality settings",!voice.active && ark.status.value.phase!="Generating") {
            editor=profileEditor(person) {
                person=it
                render(ark.status.value,ark.turns.value)
            }
        }
        page.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
        panel.height=minOf(page.measuredHeight,panel.getMaxAvailableHeight(anchor,dp(6)))
        floating=panel
        panel.showAsDropDown(anchor,0,dp(6),Gravity.END)
    }

    private var intro:FrameLayout?=null
    private var video:VideoView?=null
    private var firstLaunch=false
    private lateinit var details:LinearLayout
    private fun dismissIntro() {
        val layer=intro ?: return
        intro=null
        video?.stopPlayback()
        video=null
        screen.removeView(layer)
        if(foreground && !isFinishing && !isDestroyed) activateChat()
    }
    private fun startIntro() {
        val layer=FrameLayout(this).apply { setBackgroundColor(Color.BLACK);isClickable=true }
        intro=layer
        screen.addView(layer,-1,-1)
        layer.postDelayed({dismissIntro()},2800)
        layer.post {
            if(intro!==layer) return@post
            val w=minOf((layer.width*.82f).toInt(),dp(660),layer.height*2)
            val movie=VideoView(this)
            video=movie
            layer.addView(movie,FrameLayout.LayoutParams(w,w*320/1100,Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply {
                rightMargin=(layer.width*.05f).toInt()
            })
            movie.setOnCompletionListener {dismissIntro()}
            movie.setOnErrorListener {_,_,_->dismissIntro();true}
            movie.setVideoURI(android.net.Uri.parse("android.resource://$packageName/raw/ark_splash"))
            movie.start()
        }
    }
    private inner class Processing:android.graphics.drawable.Drawable() {
        private val ink=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.rgb(255,211,0);strokeCap=Paint.Cap.ROUND}
        override fun draw(canvas:Canvas) {
            val x=bounds.exactCenterX();val y=bounds.exactCenterY()
            val r=minOf(x,y)-dp(2)
            ink.style=Paint.Style.FILL
            canvas.drawCircle(x,y,r-dp(5),ink)
            ink.style=Paint.Style.STROKE;ink.strokeWidth=dp(2).toFloat()
            val angle=if(android.animation.ValueAnimator.areAnimatorsEnabled()) (SystemClock.uptimeMillis()%960L)*.375f else 0f
            canvas.drawArc(x-r,y-r,x+r,y+r,angle,112f,false,ink)
            if(android.animation.ValueAnimator.areAnimatorsEnabled()) scheduleSelf(tick,SystemClock.uptimeMillis()+16)
        }
        private val tick=Runnable { invalidateSelf() }
        override fun setAlpha(alpha:Int) { ink.alpha=alpha }
        override fun setColorFilter(filter:ColorFilter?) {ink.colorFilter=filter}
        override fun getOpacity()=PixelFormat.TRANSLUCENT
    }
    private fun pulse(target:View,on:Boolean) {
        if(on && target.background !is Processing) target.background=Processing()
        if(!on && target.background is Processing) target.background=null
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        firstLaunch=savedInstanceState==null
        person=Persona.read(this)
        greetingIndex=greetingPrefs.getInt("last",-1)
        if(greetingIndex<0) rotateGreeting()
        openingHour=savedInstanceState?.getInt("hour") ?: java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        opening=savedInstanceState?.getBoolean("opening") ?: true
        pdf=PdfPlugin(this,ui)
        pdf.restore(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        voice=Voice(this,ark) { render(ark.status.value,ark.turns.value) }
        if(locked) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val wide=resources.configuration.screenWidthDp>=640
        val root=column().apply {
            setBackgroundColor(Color.BLACK)
            setOnApplyWindowInsetsListener { v,i ->
                val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                val side=maxOf(dp(if(wide) 24 else 12),(v.width-b.left-b.right-dp(900))/2)
                v.setPadding(b.left+side,b.top+dp(6),b.right+side,b.bottom+dp(8));i
            }
        }
        val header=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        details=column().apply {visibility=View.GONE}
        val model=details
        brand=label("",22).apply {
            setTypeface(null,Typeface.BOLD);setSingleLine()
            setAutoSizeTextTypeUniformWithConfiguration(13,22,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        brand.gravity=Gravity.CENTER_VERTICAL
        brand.setOnClickListener {details.visibility=if(details.visibility==View.VISIBLE) View.GONE else View.VISIBLE}
        header.addView(brand,LinearLayout.LayoutParams(0,dp(48),1f))
        status=label("",12,muted).apply { maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END }
        model.addView(status)
        model.addView(label("Gemma 4 E2B",11,muted))
        progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList=android.content.res.ColorStateList.valueOf(accent)
            indeterminateTintList=progressTintList
        }

        compose=iconButton("new","New chat") {chooseChat(java.util.UUID.randomUUID().toString(),true)}
        header.addView(compose,dp(48),dp(48))
        header.addView(iconButton("more","Menu") {showMenu(header.getChildAt(header.childCount-1))},dp(48),dp(48))
        root.addView(header)
        root.addView(details)
        root.addView(progress,-1,dp(6))
        val divider=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        fun rule()=divider.addView(View(this).apply {background=GradientDrawable(
            if(divider.childCount==0) GradientDrawable.Orientation.LEFT_RIGHT else GradientDrawable.Orientation.RIGHT_LEFT,
            intArrayOf(Color.TRANSPARENT,Color.rgb(108,108,115)))},
            LinearLayout.LayoutParams(0,maxOf(1,dp(1)),1f))
        rule()
        topic=label("New chat",14).apply {
            setTypeface(null,Typeface.BOLD)
            setPadding(dp(10),dp(6),dp(10),dp(6));setSingleLine()
            maxWidth=(resources.displayMetrics.widthPixels*.62f).toInt()
            ellipsize=android.text.TextUtils.TruncateAt.END
        }
        divider.addView(topic);rule();root.addView(divider)
        scroll=ScrollView(this).apply {isFillViewport=true}
        val inside=column().apply {gravity=Gravity.BOTTOM}
        welcome=column().apply {setPadding(dp(4),dp(14),dp(4),dp(20))}
        title=label("",14,muted).apply {setPadding(0,0,0,dp(6));setTypeface(null,Typeface.BOLD)}
        caption=label("",17)
        welcome.addView(title);welcome.addView(caption)
        inside.addView(welcome)
        messages=column();inside.addView(messages)
        replyActions=LinearLayout(this).apply {
            gravity=Gravity.END
            visibility=View.GONE
        }
        fun replyButton(title:String,icon:String,block:(Turn)->Unit) {
            replyActions.addView(iconButton(icon,title) {
                if(!voice.active && ark.status.value.phase=="Ready") ark.turns.value.lastOrNull()?.let(block)
            },dp(48),dp(48))
        }
        replyButton("Teach","teach") { learning.edit(it) }
        replyButton("Copy","copy") {
            getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("ARK ONE.",it.answer))
            if(Build.VERSION.SDK_INT<33) Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show()
        }
        replyButton("Read aloud","speaker") {voice.readOnce(it.answer)}
        replyButton("Continue","continue") {
            if(Sales.draft(it.question)!=null) {
                Toast.makeText(this,"Send a new request with the updated figures.",Toast.LENGTH_SHORT).show()
                return@replyButton
            }
            ark.send(it.question,resume=true) {answer->if(canPresentPdf()) voice.readTyped(answer)}
            bottom()
        }
        inside.addView(HorizontalScrollView(this).apply {
            isFillViewport=true
            addView(replyActions)
        })
        scroll.addView(inside)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val lowerRule=View(this).apply {background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.TRANSPARENT,muted,Color.TRANSPARENT))}
        root.addView(lowerRule,LinearLayout.LayoutParams(-1,dp(1)).apply {topMargin=dp(5);bottomMargin=dp(8)})
        bar=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            elevation=dp(5).toFloat()
            background=box(Color.rgb(18,18,20)).apply {cornerRadius=dp(27).toFloat();setStroke(dp(1),Color.DKGRAY)}
            setPadding(0,dp(2),dp(4),dp(2))
        }
        mic=ImageButton(this).apply {
            setImageDrawable(getDrawable(resources.getIdentifier("i_mic","drawable",packageName)))
            setColorFilter(Color.BLACK)
            background=null
            contentDescription="Start voice chat"
            setOnClickListener {
                if(voice.active) voice.finish()
                else {
                    getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken,0)
                    voice.begin()
                }
            }
        }
        field=FrameLayout(this)
        input=EditText(this).apply {
            id=12345;isSaveEnabled=!locked
            textSize=16f
            setSingleLine(false);maxLines=5
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setTextColor(Color.WHITE);setHintTextColor(muted)
            background=null
            setPadding(dp(18),dp(12),0,dp(12))
            minimumHeight=dp(50)
            setOnEditorActionListener { _,key,_ ->
                if(key==android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    if(ark.status.value.phase=="Ready") action.performClick()
                    true
                } else false
            }
        }
        field.addView(input,FrameLayout.LayoutParams(-1,-2))
        bar.addView(field,LinearLayout.LayoutParams(0,-2,1f))
        bar.addView(mic,dp(48),dp(50))
        action=Button(this).apply {
            isAllCaps=false;setTextColor(Color.BLACK);background=null
            setPadding(0,0,0,0);gravity=Gravity.CENTER;stateListAnimator=null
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
            screen.addView(Button(this).apply { text="Unlock ARK ONE.";setOnClickListener {unlock()} },
                FrameLayout.LayoutParams(-2,-2,Gravity.CENTER))
        }
        screen.addView(content,-1,-1)
        setContentView(screen)
        ui.launch { combine(ark.status,ark.turns) { s,t -> s to t }.collect { (s,t) -> render(s,t) } }
    }
    private fun chooseChat(id:String,fresh:Boolean=false) {
        if(voice.active || pdf.busy || ark.status.value.phase!="Ready") return
        if(input.text.isNotBlank()) {input.error="Send or clear your draft before switching chats.";return}
        opening=fresh
        if(fresh) rotateGreeting()
        ark.switchChat(id)
    }
    private fun salesExamples() {
        val choices=Sales.examples.entries.toList()
        historyDialog=android.app.AlertDialog.Builder(this).setTitle("Sales drafts • AED")
            .setItems(choices.map {it.key}.toTypedArray()) {_,index ->
                val choice=choices[index]
                val editor=EditText(this).apply {
                    setText(choice.value)
                    minLines=4
                    maxLines=8
                    setPadding(dp(20),dp(12),dp(20),dp(12))
                }
                val dialog=android.app.AlertDialog.Builder(this)
                    .setTitle(choice.key)
                    .setMessage("Replace the sample details. Preview checks the figures locally without saving them to chat.")
                    .setView(editor)
                    .setPositiveButton("Preview",null)
                    .setNegativeButton("Cancel",null).show()
                historyDialog=dialog
                dialog.getButton(-1).setOnClickListener {
                    val note=editor.text.toString().trim()
                    if(note.toByteArray().size>1320) {
                        editor.error="Use at most 1,320 UTF-8 bytes."
                        return@setOnClickListener
                    }
                    val draft=Sales.draft(note)
                    if(draft==null || draft.startsWith("Please check")) {
                        editor.error=draft ?: "Keep the example wording and check the figures."
                        return@setOnClickListener
                    }
                    val preview=android.app.AlertDialog.Builder(this).setTitle("Customer preview")
                        .setMessage(draft)
                        .setNegativeButton("Edit",null)
                        .setPositiveButton("Copy") {_,_->
                            getSystemService(android.content.ClipboardManager::class.java)
                                .setPrimaryClip(android.content.ClipData.newPlainText("Customer draft",draft))
                            dialog.dismiss()
                            Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show()
                        }.create()
                    preview.setOnDismissListener { if(dialog.isShowing) historyDialog=dialog }
                    salesPreview=preview
                    preview.show()
                }
            }.setNegativeButton("Close",null).show()
    }
    private var salesPreview:android.app.AlertDialog?=null
    private fun history() {
        ui.launch {
            val items=try { ark.chats() } catch(e:Exception) {
                Toast.makeText(this@Chat,"Unable to read chats",Toast.LENGTH_SHORT).show();return@launch
            }
            if(!canPresentPdf()) return@launch
            val dialog=android.app.AlertDialog.Builder(this@Chat).setTitle("Chat history")
                .setNegativeButton("Close",null)
            if(items.isEmpty()) dialog.setMessage("No saved chats yet.")
            else dialog.setItems(items.map {it.second}.toTypedArray()) { _,i -> chooseChat(items[i].first) }
            historyDialog=dialog.show()
        }
    }
    private fun activateChat() {
        if(locked && !authorized) unlock() else showChat()
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("opening",opening)
        outState.putInt("hour",openingHour)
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
        if(s.phase=="Generating" && lastState==s && previous.size==t.size && t.isNotEmpty() &&
            previous.last().question==t.last().question && previous.last().answer!=t.last().answer &&
            (0 until t.lastIndex).all {previous[it]===t[it]}) {
            val follow=!scroll.canScrollVertically(1)
            last?.text=t.last().answer.ifEmpty { "…" }
            previous=t
            if(follow) bottom()
            return
        }
        lastState=s
        val loaded=s.phase in listOf("Ready","Generating","Switching")
        val lamp=when {
            loaded -> Color.rgb(52,211,124)
            s.phase in listOf("Loading","Checking") -> Color.rgb(255,178,64)
            else -> accent
        }
        brand.text=android.text.SpannableString("ARK ONE.").apply {
            for(i in listOf(5,7)) setSpan(android.text.style.ForegroundColorSpan(lamp),i,i+1,33)
        }
        input.hint="Message ${person.name}"
        status.text=when {
            voice.active -> "${person.name} · ${voice.phase}"
            loaded -> "${person.name} is loaded. · ${ark.capacity}"
            s.phase=="Loading" -> "Loading ${person.name}…"
            else -> "${person.name} · ${s.line}"
        }
        topic.text=t.firstOrNull()?.question?.substringBefore('\n')?.take(48) ?: "New chat"
        compose.isEnabled=s.phase=="Ready" && !voice.active
        compose.alpha=if(compose.isEnabled) 1f else .4f
        mic.visibility=if(s.phase=="Ready" || s.phase=="Generating") View.VISIBLE else View.GONE
        mic.isEnabled=s.phase=="Ready" || voice.active
        mic.alpha=if(mic.isEnabled) 1f else .4f
        mic.contentDescription=if(voice.active) "End voice chat" else "Start voice chat"
        val listening=voice.active && listOf("Starting","Listening","Recognizing","Thinking").any {voice.phase.startsWith(it)}
        pulse(mic,listening)
        mic.setColorFilter(if(listening) Color.BLACK else Color.WHITE)
        pulse(action,s.phase=="Generating" && !voice.active)
        action.setTextColor(if(action.background is Processing) Color.BLACK else Color.WHITE)
        val chat=s.phase=="Ready" || s.phase=="Generating"
        val setup=s.phase in listOf("Install","Download")
        progress.visibility=if(s.phase in listOf("Checking","Loading","Download","Closing")) View.VISIBLE else View.GONE
        progress.isIndeterminate=s.percent<0
        if(s.percent>=0) progress.progress=s.percent
        field.visibility=if(chat) View.VISIBLE else View.GONE
        input.isEnabled=s.phase=="Ready" && !voice.active
        val stopping=voice.active || s.phase=="Generating"
        action.text=when {
            stopping -> "■"
            s.phase=="Ready" -> "↑"
            s.phase=="Install" -> "Download  •  2.48 GB"
            s.phase=="Idle" -> "Reload"
            else -> "Retry"
        }
        action.textSize=if(chat && !stopping) 30f else 16f
        action.contentDescription=if(stopping) "Stop" else if(chat) "Send" else action.text
        action.visibility=if(chat || s.phase in listOf("Retry","Install","Idle")) View.VISIBLE else View.GONE
        bar.visibility=action.visibility
        val actionWidth=if(chat) dp(48) else -1
        if(action.layoutParams.width!=actionWidth) action.layoutParams=LinearLayout.LayoutParams(actionWidth,dp(50))
        if(previous.isEmpty() && t.isNotEmpty() && !chat) opening=false
        val greeting=chat && (t.isEmpty() || opening)
        welcome.visibility=if(greeting || setup || s.phase=="Retry") View.VISIBLE else View.GONE
        title.text=when {
            setup -> "Set up offline chat"
            greeting -> person.name
            else -> "Setup needs attention"
        }
        caption.text=if(setup) "Use Wi-Fi for the one-time download from Hugging Face. You can turn off the screen. Interrupted downloads resume on retry."
            else if(greeting) person.greeting(greetingIndex,openingHour) else s.line
        replyActions.visibility=if(s.phase=="Ready" && !voice.active && !t.lastOrNull()?.answer.isNullOrBlank()) View.VISIBLE else View.GONE
        if(t==previous) return
        val follow=!scroll.canScrollVertically(1) || previous.isEmpty() || t.size>previous.size
        // Each turn owns a leading divider, question and reply. Reuse the unchanged prefix, even at the history cap.
        val shifted=t.size==60 && previous.size==60 && t.first()===previous[1]
        val prior=if(shifted) previous.subList(1,previous.size) else previous
        if(shifted) {
            messages.removeViews(0,3)
            messages.getChildAt(0).visibility=View.GONE
        }
        var kept=0
        while(kept<minOf(prior.size,t.size) && (prior[kept]==t[kept] ||
            (kept==t.lastIndex && prior[kept].question==t[kept].question))) kept++
        if(messages.childCount>kept*3) messages.removeViews(kept*3,messages.childCount-kept*3)
        last=if(kept>0) messages.getChildAt(kept*3-1) as TextView else null
        for(index in kept until t.size) {
                val turn=t[index]
                messages.addView(View(this).apply {
                    visibility=if(index==0) View.GONE else View.VISIBLE
                    background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(Color.TRANSPARENT,Color.rgb(108,108,115),Color.TRANSPARENT))
                },LinearLayout.LayoutParams(-1,maxOf(1,dp(1))).apply {bottomMargin=dp(6)})
                messages.addView(label(turn.question,16).apply {
                    setTextIsSelectable(true);background=box(Color.rgb(38,36,43));setPadding(dp(15),dp(12),dp(15),dp(12))
                },LinearLayout.LayoutParams(-2,-2).apply { gravity=Gravity.END;leftMargin=dp(if(resources.configuration.screenWidthDp>=640) 110 else 30);topMargin=dp(12) })
                last=label(turn.answer.ifEmpty { "…" },17).apply {
                    setTextIsSelectable(true);setPadding(dp(2),dp(16),dp(2),dp(18))
                    setLineSpacing(dp(4).toFloat(),1f)
                }
                messages.addView(last)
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
        android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Unlock ARK ONE.")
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
        if(firstLaunch) {firstLaunch=false;startIntro()} else activateChat()
    }
    override fun onStop() {
        foreground=false;authorized=false
        dismissIntro()
        floating?.dismiss()
        editor?.dismiss();editor=null
        if(locked) {content.visibility=View.INVISIBLE;pdf.closeDialogs()}
        salesPreview?.dismiss();salesPreview=null
        learning.close()
        historyDialog?.dismiss();historyDialog=null
        voice.leave()
        ark.leave()
        super.onStop()
    }
    override fun onDestroy() {
        pdf.destroy(isChangingConfigurations)
        auth?.cancel();auth=null;ui.cancel();super.onDestroy()
    }
}
