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
    private val ui=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate+CoroutineExceptionHandler {_,e->
        android.util.Log.e("ArkStartup","Chat UI task failed",e)
    })
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    internal var palette:ArkPalette=ArkPalette.forLight(false)
        private set
    private val accent get()=palette.accent
    private val muted get()=palette.muted
    private fun box(c:Int)=GradientDrawable().apply { setColor(c);cornerRadius=dp(18).toFloat() }
    private fun label(s:String,size:Int,c:Int=palette.text)=TextView(this).apply {
        text=s; textSize=size.toFloat();setTextColor(c);setLineSpacing(dp(2).toFloat(),1f)
    }
    private fun column()=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
    private lateinit var messages:LinearLayout
    private lateinit var scroll:ScrollView
    private lateinit var welcome:LinearLayout
    private lateinit var title:TextView
    private lateinit var caption:TextView
    private lateinit var status:TextView
    private lateinit var modelInfo:TextView
    private lateinit var globe:ImageButton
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
    private var uiReady=false
    private lateinit var voice:Voice
    private lateinit var content:LinearLayout
    private lateinit var screen:FrameLayout
    private lateinit var pdf:PdfPlugin
    private lateinit var topic:TextView
    private lateinit var activityDivider:ActivityDivider
    private var historyDialog:android.app.AlertDialog?=null

    private val gatePrefs by lazy { getSharedPreferences("gate",MODE_PRIVATE) }
    private val gate by lazy { AppLockGate(gatePrefs.getBoolean("lock",false)) }
    private lateinit var lockScreen:LinearLayout
    private lateinit var lockMessage:TextView
    private var auth:CancellationSignal?=null
    private val auxiliaryDialogs=mutableListOf<android.app.Dialog>()

    // Nested dialogs are independent windows: do not leave one above the lock screen.
    fun trackLockDialog(dialog:android.app.Dialog) {
        auxiliaryDialogs.removeAll {!it.isShowing}
        auxiliaryDialogs.add(dialog)
    }

    private val learning by lazy { Learning(this) }
    private lateinit var replyActions:LinearLayout
    private var lastState:State?=null
    private var previous=listOf<Turn>()
    private var last:TextView?=null
    private var secretaryDialog:android.app.Dialog?=null
    private var navigation:android.app.Dialog?=null
    private var navigationPage:MenuPage?=null
    private var pendingNavigation:MenuPage?=null
    private var navigationRefresh:(()->Unit)?=null
    private fun busyReason(requireReady:Boolean):String? = menuBusyReason(
        ark.status.value.phase,voice.active,pdf.busy,requireReady)
    private fun restoreNavigationIfAllowed() {
        if(!canPresentPdf() || !::input.isInitialized) return
        val target=pendingNavigation ?: return
        pendingNavigation=null
        input.post {
            if(canPresentPdf() && navigation==null) {
                // A stale saved drawer must not prevent the chat from opening.
                try { showNavigation(target) }
                catch(e:RuntimeException) {
                    navigation?.dismiss();navigation=null;navigationPage=null;navigationRefresh=null
                    android.util.Log.w("ArkStartup","Saved drawer could not be restored: "+e.javaClass.simpleName)
                }
            }
        }
    }
    private val settingsWork by lazy {WorkTools(this,pdf)}
    private var searchDialog:android.app.AlertDialog?=null
    private val networkPrefs by lazy {getSharedPreferences("web",MODE_PRIVATE)}
    private var webEnabled:Boolean
        get()=networkPrefs.getBoolean("enabled",false)
        set(value){networkPrefs.edit().putBoolean("enabled",value).apply();globe.visibility=if(value) View.VISIBLE else View.GONE}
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

    // Navigation is an overlay, not another activity. All offline chat state stays in place.
    private inner class SideDialog:android.app.Dialog(this@Chat) {
        var navigateBack:()->Unit={dismiss()}
        @Deprecated("Legacy back on Android 12")
        override fun onBackPressed()=navigateBack()
        private var startX=0f
        private var startY=0f
        override fun dispatchTouchEvent(event:MotionEvent):Boolean {
            if(event.actionMasked==MotionEvent.ACTION_DOWN) {
                startX=event.rawX;startY=event.rawY
            }
            if(event.actionMasked==MotionEvent.ACTION_UP &&
                event.rawX-startX>dp(85) && kotlin.math.abs(event.rawY-startY)<dp(50)) {
                dismiss();return true
            }
            return super.dispatchTouchEvent(event)
        }
    }

    private fun openWebSearch() {
        if(!webEnabled || !canPresentPdf()) return
        searchDialog?.dismiss()
        val query=EditText(this).apply {
            hint="Search the web"
            setSingleLine()
            setPadding(dp(18),dp(14),dp(18),dp(14))
        }
        val dialog=android.app.AlertDialog.Builder(this).setTitle("Online web search")
            .setMessage("Only the search query you enter here will be sent to your browser and search provider. Your chats, memory and model remain on this device.")
            .setView(query).setNegativeButton("Cancel",null).setPositiveButton("Search",null).create()
        searchDialog=dialog
        dialog.setOnDismissListener {if(searchDialog===dialog) searchDialog=null}
        dialog.showSecure()
        fun search() {
            val q=query.text.toString().trim()
            if(q.isEmpty()) {query.error="Enter a search query";return}
            if(!webEnabled) {dialog.dismiss();return}
            if(q.length>500) {query.error="Use at most 500 characters";return}
            val uri=android.net.Uri.Builder().scheme("https").authority("www.google.com")
                .path("/search").appendQueryParameter("q",q).build()
            try {
                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,uri))
                dialog.dismiss()
            } catch(e:android.content.ActivityNotFoundException) {
                query.error="No browser is installed"
            } catch(e:SecurityException) {
                query.error="Unable to open the browser"
            }
        }
        dialog.getButton(-1).setOnClickListener {search()}
        query.imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        query.setOnEditorActionListener {_,id,_ ->
            if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {search();true} else false
        }
    }

    private fun styledName(name:String,prefix:String=""):CharSequence {
        val styled=android.text.SpannableString(prefix+name)
        if(name=="ONE.") for(i in listOf(1,3)) styled.setSpan(android.text.style.ForegroundColorSpan(accent),prefix.length+i,prefix.length+i+1,33)
        return styled
    }
    private fun wordmark()=styledName("ONE.","ARK ")
    private fun cfd()=View(this).apply {
        background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.TRANSPARENT,palette.divider,Color.TRANSPARENT))
    }
    private fun openLink(url:String) {
        runCatching {startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)))}
            .onFailure {Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show()}
    }
    private fun showNavigation(initial:MenuPage=MenuPage.MAIN) {
        if(!canPresentPdf()) return
        navigation?.dismiss()
        val dialog=SideDialog()
        val holder=FrameLayout(this)
        dialog.setContentView(holder)
        dialog.setCanceledOnTouchOutside(true)
        navigation=dialog
        var backCallback:android.window.OnBackInvokedCallback?=null
        dialog.setOnDismissListener {if(navigation===dialog) {
            if(Build.VERSION.SDK_INT>=33) backCallback?.let {
                runCatching {dialog.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)}
            }
            navigation=null;navigationPage=null;navigationRefresh=null
        }}
        var renderId=0
        var main:View?=null
        val nav=MenuNav(initial)
        fun canSwitch()=busyReason(true)==null
        fun canConfigure()=busyReason(false)==null
        fun signature()=listOf(ark.status.value.phase,voice.active,pdf.busy,ark.selected,ark.performance).joinToString("|")
        var renderedSignature=signature()
        fun toast(message:String)=Toast.makeText(this,message,Toast.LENGTH_LONG).show()
        fun renderPage(page:String) {
            val stamp=++renderId
            navigationPage=nav.page
            renderedSignature=signature()
            val root=column().apply {
                setBackgroundColor(palette.drawer)
                setPadding(dp(12),dp(8),dp(12),dp(5))
            }
            if(page=="menu") main=root
            val head=LinearLayout(this).apply {gravity=Gravity.CENTER_VERTICAL}
            if(page!="menu") head.addView(iconButton("back","Back") {dialog.navigateBack()},dp(40),dp(48))
            head.addView(label("",21).apply {
                text=when(page) {"menu"->wordmark();"model"->"Model Settings";"app"->"App Settings";"plugins"->"Plugins & Integrations";else->"About"}
                setTypeface(null,Typeface.BOLD);gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(6),0,0,0);maxLines=2
            },LinearLayout.LayoutParams(0,-2,1f))
            head.addView(iconButton("close","Close") {dialog.dismiss()},dp(40),dp(48))
            root.addView(head,-1,dp(58))
            val list=column().apply {setPadding(dp(4),dp(4),dp(4),dp(6))}
            val scroll=ScrollView(this).apply {isFillViewport=page=="about";addView(list,-1,-2)}
            root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            fun divider()=list.addView(cfd(),LinearLayout.LayoutParams(-1,dp(1)).apply {topMargin=dp(7);bottomMargin=dp(7)})
            fun heading(name:String) {
                list.addView(label(name,12,muted).apply {setPadding(dp(6),dp(12),dp(6),dp(4))},-1,-2)
            }
            fun row(name:CharSequence,icon:String?=null,enabled:Boolean=true,close:Boolean=true,size:Int=16,arrow:Boolean=true,action:()->Unit) {
                val line=LinearLayout(this).apply {
                    gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(48)
                    setPadding(dp(2),dp(4),dp(2),dp(4))
                    isEnabled=enabled;alpha=if(enabled) 1f else .48f;isFocusable=enabled
                    setBackgroundResource(android.R.drawable.list_selector_background)
                    if(enabled) setOnClickListener {
                        if(!canPresentPdf()) {dialog.dismiss();return@setOnClickListener}
                        if(close) dialog.dismiss()
                        action()
                    }
                }
                if(icon!=null) line.addView(ImageView(this).apply {
                    setImageResource(resources.getIdentifier("ic_"+icon,"drawable",packageName))
                    setColorFilter(muted);scaleType=ImageView.ScaleType.CENTER
                },dp(34),dp(36))
                line.addView(label("",size).apply {
                    text=name;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(5),0,dp(3),0)
                    if(size==19) setTypeface(null,Typeface.BOLD)
                },LinearLayout.LayoutParams(0,-2,1f))
                if(arrow) line.addView(label("›",21,muted),dp(15),-2)
                list.addView(line,-1,-2)
            }
            fun textLine(value:String)=list.addView(label(value,13,muted).apply {setPadding(dp(8),dp(6),dp(8),dp(9))},-1,-2)
            fun menuTitle(name:String,icon:String) {
                val line=LinearLayout(this).apply {gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(48);setPadding(dp(2),dp(4),dp(2),dp(4))}
                line.addView(ImageView(this).apply {
                    setImageResource(resources.getIdentifier("ic_"+icon,"drawable",packageName));setColorFilter(muted);scaleType=ImageView.ScaleType.CENTER
                },dp(34),dp(36))
                line.addView(label(name,19).apply {setTypeface(null,Typeface.BOLD);setPadding(dp(5),0,dp(3),0)},LinearLayout.LayoutParams(0,-2,1f))
                list.addView(line,-1,-2)
            }
            fun modelPicker() {
                if(voice.active || pdf.busy || !LocalModel.selectable(ark.status.value.phase)) {toast("Finish the current task before switching models.");return}
                val options=LocalModel.entries
                val labels=options.map {it.title+" • "+if(java.io.File(noBackupFilesDir,it.filename).length()==it.bytes) "On device" else it.storage}.toTypedArray()
                android.app.AlertDialog.Builder(this).setTitle("Local models")
                    .setSingleChoiceItems(labels,options.indexOf(ark.selected)) {d,i->
                        d.dismiss()
                        if(canPresentPdf() && canConfigure()) ark.selectModel(options[i])
                        else toast("Finish the current task before switching models.")
                    }
                    .setNegativeButton("Cancel",null).showSecure()
            }
            fun selectPersonality() {
                val names=(0..1).map {Persona.read(this,it).name}.toTypedArray()
                val active=Persona.activeSlot(this)
                android.app.AlertDialog.Builder(this).setTitle("Personality")
                    .setItems(arrayOf("Use personality 1 • "+names[0]+if(active==0) " (active)" else "",
                        "Use personality 2 • "+names[1]+if(active==1) " (active)" else "",
                        "Edit personality 1 • "+names[0],"Edit personality 2 • "+names[1])) {_,i->
                        if(!canPresentPdf() || !canConfigure()) {toast("Finish the current task first.");return@setItems}
                        if(i<2) {
                            Persona.select(this,i)
                            person=Persona.read(this);render(ark.status.value,ark.turns.value)
                        } else {
                            val slot=i-2
                            editor=profileEditor(Persona.read(this,slot),slot) {person=Persona.read(this);render(ark.status.value,ark.turns.value)}
                        }
                    }.setNegativeButton("Cancel",null).showSecure()
            }
            fun systemIntent(action:String,uri:android.net.Uri?=null) {
                runCatching {startActivity(android.content.Intent(action,uri))}.onFailure {toast("Not available on this device")}
            }
            when(page) {
                "menu" -> {
                    row("New chat","new",canSwitch(),size=19,arrow=false) {if(canSwitch()) chooseChat(java.util.UUID.randomUUID().toString(),true) else toast(busyReason(true).orEmpty())}
                    divider()
                    menuTitle("Chat history","history")
                    val feedback=label("Loading chats…",14,muted).apply {setPadding(dp(8),dp(12),dp(8),dp(12))}
                    list.addView(feedback)
                    ui.launch {
                        val chats=try {ark.chatSummaries()} catch(e:Exception) {feedback.text="Unable to read chats.";return@launch}
                        if(navigation!==dialog || main!==root || !canPresentPdf() || stamp!=renderId) return@launch
                        list.removeView(feedback)
                        if(chats.isEmpty()) {feedback.text="No saved chats yet.";list.addView(feedback)}
                        var group=""
                        for(chat in chats) {
                            val date=historyGroup(chat.time)
                            if(date!=group) {heading(date);group=date}
                            row(chat.title.ifBlank { "Untitled chat" },enabled=canSwitch(),arrow=false,size=15){if(canSwitch()) chooseChat(chat.id) else toast(busyReason(true).orEmpty())}
                        }
                    }
                }
                "model" -> {
                    row(ark.selected.title,"assistant",enabled=canConfigure(),close=true) {modelPicker()}
                    textLine(ark.status.value.line)
                    divider()
                    row("Model Manager","assistant",enabled=canConfigure()) {modelPicker()}
                    row("Performance","speed",enabled=canConfigure()) {
                        if(!canConfigure()) {toast(busyReason(false).orEmpty());return@row}
                        val modes=PerformanceMode.entries
                        android.app.AlertDialog.Builder(this).setTitle("Performance mode")
                            .setSingleChoiceItems(modes.map {it.title}.toTypedArray(),modes.indexOf(ark.performance)) {d,i->d.dismiss();if(canPresentPdf() && canConfigure()) ark.setPerformance(modes[i]) else toast("Finish the current task first.")}
                            .setNegativeButton("Cancel",null).showSecure()
                    }
                    divider()
                    row("Personality","person",enabled=canConfigure()) {selectPersonality()}
                    row("Memory","memory") {settingsWork.open(8)}
                    row("Rules & Instructions","rules") {settingsWork.open(8)}
                    row("Saved corrections","teach") {learning.list()}
                    divider()
                    row("Generation Settings","sliders") {
                        val prefs=getSharedPreferences("performance",MODE_PRIVATE)
                        val modes=arrayOf("Automatic","128 tokens","256 tokens","512 tokens")
                        android.app.AlertDialog.Builder(this).setTitle("Maximum response length")
                            .setSingleChoiceItems(modes,prefs.getInt("limitChoice",0).coerceIn(0,3)) {d,i->prefs.edit().putInt("limitChoice",i).apply();d.dismiss()}
                            .setNegativeButton("Cancel",null).showSecure()
                    }
                    row("Model Diagnostics","activity") {
                        android.app.AlertDialog.Builder(this).setTitle("Model diagnostics")
                            .setMessage(ark.diagnostics()).setPositiveButton("OK",null).showSecure()
                    }
                }
                "app" -> {
                    row("Appearance","sliders") {
                        val prefs=getSharedPreferences("appearance",MODE_PRIVATE)
                        val sizes=arrayOf("Compact","Standard","Large")
                        android.app.AlertDialog.Builder(this).setTitle("Message text size")
                            .setSingleChoiceItems(sizes,prefs.getInt("font",1).coerceIn(0,2)) {d,i->
                                prefs.edit().putInt("font",i).apply();d.dismiss();recreate()
                            }.setNegativeButton("Cancel",null).showSecure()
                    }
                    row("Theme · "+(if(palette.light) "Light" else "Dark"),"sliders",enabled=canConfigure()) {
                        if(!canConfigure()) {toast(busyReason(false).orEmpty());return@row}
                        if(gate.enabled && input.text.isNotBlank()) {
                            toast("Send or clear your draft before changing the theme.");return@row
                        }
                        val prefs=getSharedPreferences("appearance",MODE_PRIVATE)
                        android.app.AlertDialog.Builder(this).setTitle("Theme")
                            .setSingleChoiceItems(arrayOf("Dark","Light"),if(palette.light) 1 else 0) {d,i->
                                d.dismiss()
                                if(!canPresentPdf() || !canConfigure()) {toast("Finish the current task first.");return@setSingleChoiceItems}
                                if((i==1)!=palette.light) {
                                    prefs.edit().putBoolean("lightTheme",i==1).apply()
                                    pendingNavigation=MenuPage.SETTINGS
                                    recreate()
                                }
                            }.setNegativeButton("Cancel",null).showSecure()
                    }
                    row("Voice & Audio","speaker",!voice.active) {voice.options()}
                    val speaker=Switch(this).apply {
                        text="Speaker";textSize=16f;setTextColor(palette.text);minHeight=dp(48)
                        setPadding(dp(8),0,dp(6),0);isChecked=voice.readAloud
                        setOnCheckedChangeListener {_,checked->voice.readAloud=checked}
                    }
                    list.addView(speaker,-1,-2)
                    divider()
                    row("Plugins & Integrations","settings",close=false) {nav.open(MenuRoute.PLUGINS);renderPage(nav.current.key)}
                    row("Notifications","bell") {
                        runCatching {startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,packageName))}.onFailure {toast("Not available on this device")}
                    }
                    row("App Lock: "+(if(gate.enabled) "On" else "Off"),"rules") {
                        authenticate(if(gate.enabled) AppLockGate.Purpose.DISABLE else AppLockGate.Purpose.ENABLE)
                    }
                    textLine("Requires your fingerprint or device PIN, pattern or password to change.")
                    row("Privacy & Permissions","rules") {systemIntent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+packageName))}
                    row("Storage & Data","memory") {
                        val used=LocalModel.entries.sumOf {java.io.File(noBackupFilesDir,it.filename).length()}
                        android.app.AlertDialog.Builder(this).setTitle("Local storage")
                            .setMessage("Model files: %.2f GB\nFree storage: %.2f GB\nChats and memory are kept on this device. Existing model files are not removed during upgrades.".format(used/1e9,noBackupFilesDir.usableSpace/1e9))
                            .setPositiveButton("OK",null).showSecure()
                    }
                    divider()
                    val web=Switch(this).apply {text="Web Search";textSize=16f;setTextColor(palette.text);minHeight=dp(48);isChecked=webEnabled
                        setPadding(dp(8),0,dp(6),0);setOnCheckedChangeListener {_,checked->webEnabled=checked}}
                    list.addView(web,-1,-2)
                    textLine("Offline by default. Online search opens the browser only after confirmation.")
                    row("System","settings") {systemIntent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+packageName))}
                }
                "plugins" -> {
                    row("Personal Secretary","person",!voice.active && !pdf.busy) {secretaryDialog=secretary(ark)}
                    row("Sales drafts","new") {salesExamples()}
                    row("Tools, memory & PDFs","rules") {pdf.show()}
                }
                "about" -> {
                    list.gravity=Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    list.addView(View(this),LinearLayout.LayoutParams(-1,0,1f))
                    for((value,size) in listOf(wordmark() to 26,"Personal Intelligence" to 17,"Version 5.4.1" to 14,
                        "Formerly ARK LLM." to 13,"Developed by ARKCON & ChatGPT" to 13)) {
                        list.addView(label("",size).apply {text=value;gravity=Gravity.CENTER;setPadding(0,dp(5),0,dp(5))},-1,-2)
                    }
                    list.addView(View(this),-1,dp(22))
                    list.addView(label("DXB, UNITED ARAB EMIRATES",14).apply {gravity=Gravity.CENTER;setTypeface(null,Typeface.BOLD)},-1,-2)
                    list.addView(label("(Originally from IND)",13,muted).apply {gravity=Gravity.CENTER;setPadding(0,dp(5),0,dp(6))},-1,-2)
                    divider()
                    val links=LinearLayout(this).apply {gravity=Gravity.CENTER}
                    links.addView(iconButton("github","GitHub") {openLink("https://github.com/ARKCONSOFT")},dp(48),dp(48))
                    for(i in listOf("globe","link")) links.addView(iconButton(i,"Future link") {}.apply {isEnabled=false;alpha=.45f},dp(48),dp(48))
                    list.addView(links,-1,dp(52))
                }
            }
            val footer=LinearLayout(this).apply {gravity=Gravity.CENTER_VERTICAL}
            if(page=="menu") {
                footer.addView(iconButton("assistant","Model Settings") {nav.open(MenuRoute.MODEL);renderPage(nav.current.key)},dp(45),dp(48))
                footer.addView(iconButton("settings","App Settings") {nav.open(MenuRoute.APP);renderPage(nav.current.key)},dp(45),dp(48))
                footer.addView(iconButton("info","About") {nav.open(MenuRoute.ABOUT);renderPage(nav.current.key)},dp(45),dp(48))
            }
            footer.addView(View(this),LinearLayout.LayoutParams(0,1,1f))
            footer.addView(label("",14,muted).apply {
                text=android.text.SpannableString("arkcon").apply {setSpan(android.text.style.ForegroundColorSpan(accent),3,4,33)}
                setTypeface(null,Typeface.BOLD);setPadding(0,0,dp(7),0)
            },-2,-2)
            root.addView(cfd(),-1,dp(1))
            root.addView(footer,-1,dp(54))
            dialog.navigateBack={
                val parent=nav.back()
                if(parent==null) dialog.dismiss() else renderPage(parent.key)
            }
            holder.removeAllViews()
            if(page=="menu") {main=root;holder.addView(root,-1,-1)}
            else {
                main?.let {holder.addView(it,-1,-1)}
                holder.addView(View(this).apply {setBackgroundColor(0x88000000.toInt());setOnClickListener {dialog.navigateBack()}},-1,-1)
                val width=(resources.displayMetrics.widthPixels*.8f*.8f).toInt()
                holder.addView(root,FrameLayout.LayoutParams(width,-1,Gravity.RIGHT))
            }
        }
        navigationRefresh={
            val active=navigationPage
            if(navigation===dialog && active!=null && renderedSignature!=signature() && canPresentPdf()) {
                renderPage(nav.current.key)
            }
        }
        renderPage("menu")
        if(nav.current!=MenuRoute.MENU) renderPage(nav.current.key)
        dialog.showSecure()
        // Register after show so this callback wins over Dialog's default dismiss-on-back.
        if(Build.VERSION.SDK_INT>=33) {
            val callback=android.window.OnBackInvokedCallback {dialog.navigateBack()}
            backCallback=callback
            dialog.onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY,callback)
        }
        dialog.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);setDimAmount(.62f)
            setGravity(Gravity.RIGHT or Gravity.TOP)
            setLayout((resources.displayMetrics.widthPixels*.8f).toInt(),-1)
        }
    }
    private fun historyGroup(time:Long):String {
        if(time<=0) return "Earlier chats"
        val date=java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val today=java.time.LocalDate.now()
        return when(date) {today->"Today";today.minusDays(1)->"Yesterday";else->date.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy"))}
    }
    private lateinit var details:LinearLayout
    private inner class Processing:android.graphics.drawable.Drawable() {
        private val ink=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.rgb(255,211,0);strokeCap=Paint.Cap.ROUND}
        override fun draw(canvas:Canvas) {
            val x=bounds.exactCenterX();val y=bounds.exactCenterY()
            val r=minOf(x,y)-dp(2)
            ink.style=Paint.Style.FILL;ink.color=palette.control
            canvas.drawCircle(x,y,r-dp(4),ink)
            ink.style=Paint.Style.STROKE;ink.color=Color.rgb(255,211,0);ink.strokeWidth=dp(2).toFloat()
            val angle=if(android.animation.ValueAnimator.areAnimatorsEnabled()) (SystemClock.uptimeMillis()%960L)*.375f else 0f
            canvas.drawArc(x-r,y-r,x+r,y+r,angle,112f,false,ink)
            if(android.animation.ValueAnimator.areAnimatorsEnabled()) scheduleSelf(tick,SystemClock.uptimeMillis()+16)
        }
        private val tick=Runnable { invalidateSelf() }
        override fun setAlpha(alpha:Int) { ink.alpha=alpha }
        override fun setColorFilter(filter:ColorFilter?) {ink.colorFilter=filter}
        override fun getOpacity()=PixelFormat.TRANSLUCENT
    }
    private val composerInk get()=palette.composerText
    private val composerIcon get()=palette.controlIcon
    private fun roundedControl():android.graphics.drawable.Drawable {
        val circle=GradientDrawable().apply {shape=GradientDrawable.OVAL;setColor(palette.control)}
        val ripple=android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x40FFFFFF),circle,null)
        return android.graphics.drawable.InsetDrawable(ripple,dp(3),dp(3),dp(3),dp(3))
    }
    private fun pulse(target:View,on:Boolean,rounded:Boolean=true) {
        if(on && target.background !is Processing) target.background=Processing()
        if(!on && rounded && target.background !is android.graphics.drawable.InsetDrawable) target.background=roundedControl()
        if(!on && !rounded) target.background=null
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the normal dark Activity startup path. Never open the window decor
        // early just to configure appearance. Apply an optional theme before views.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val light=runCatching {
            getSharedPreferences("appearance",MODE_PRIVATE).all["lightTheme"] == true
        }.getOrDefault(false)
        val lightStyle=if(light) resources.getIdentifier("ArkLightTheme","style",packageName) else 0
        if(lightStyle!=0) {
            try {
                setTheme(lightStyle)
                palette=ArkPalette.forLight(true)
            } catch(e:RuntimeException) {
                // A theme failure must not stop the app from opening.
                val darkStyle=resources.getIdentifier("ArkTheme","style",packageName)
                if(darkStyle!=0) setTheme(darkStyle)
                android.util.Log.w("ArkStartup","Light theme unavailable: "+e.javaClass.simpleName)
            }
        }
        person=Persona.read(this)
        greetingIndex=greetingPrefs.getInt("last",-1)
        if(greetingIndex<0) rotateGreeting()
        openingHour=savedInstanceState?.getInt("hour") ?: java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        opening=savedInstanceState?.getBoolean("opening") ?: true
        pdf=PdfPlugin(this,ui)
        pdf.restore(savedInstanceState)
        pendingNavigation=MenuPage.restore(savedInstanceState?.getString("ark_menu_page"))
        window.setDecorFitsSystemWindows(false)
        voice=Voice(this,ark) { if(uiReady) render(ark.status.value,ark.turns.value) }
        val wide=resources.configuration.screenWidthDp>=640
        val root=column().apply {
            setBackgroundColor(palette.surface)
            setOnApplyWindowInsetsListener { v,i ->
                val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                val side=maxOf(dp(if(wide) 24 else 12),(v.width-b.left-b.right-dp(900))/2)
                v.setPadding(b.left+side,b.top+dp(6),b.right+side,b.bottom+dp(8));i
            }
        }
        val header=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        details=column().apply {visibility=View.GONE}
        brand=label("",22).apply {
            setTypeface(null,Typeface.BOLD);setSingleLine()
            setAutoSizeTextTypeUniformWithConfiguration(13,22,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        brand.gravity=Gravity.CENTER_VERTICAL
        brand.setOnClickListener {details.visibility=if(details.visibility==View.VISIBLE) View.GONE else View.VISIBLE}
        val identity=column().apply {gravity=Gravity.CENTER_VERTICAL}
        identity.addView(brand,-1,dp(29))
        status=label("",12,muted).apply {
            setSingleLine();ellipsize=android.text.TextUtils.TruncateAt.END
            gravity=Gravity.CENTER_VERTICAL
        }
        identity.addView(status,-1,dp(19))
        header.addView(identity,LinearLayout.LayoutParams(0,dp(54),1f))
        modelInfo=label("",11,muted).apply {maxLines=2;setPadding(0,dp(3),0,dp(6))}
        details.addView(modelInfo)
        progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList=android.content.res.ColorStateList.valueOf(accent)
            indeterminateTintList=progressTintList
        }

        globe=iconButton("globe","Online web search") {openWebSearch()}
        globe.visibility=if(webEnabled) View.VISIBLE else View.GONE
        header.addView(globe,dp(42),dp(48))
        header.addView(iconButton("more","Menu") {showNavigation()},dp(44),dp(48))
        root.addView(header)
        root.addView(details)
        root.addView(progress,-1,dp(6))
        val divider=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        fun rule()=divider.addView(View(this).apply {background=GradientDrawable(
            if(divider.childCount==0) GradientDrawable.Orientation.LEFT_RIGHT else GradientDrawable.Orientation.RIGHT_LEFT,
            intArrayOf(Color.TRANSPARENT,palette.divider))},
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
        bar=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            elevation=dp(5).toFloat()
            background=box(palette.composer).apply {cornerRadius=dp(27).toFloat();setStroke(maxOf(1,dp(1)),palette.composerBorder)}
            setPadding(0,dp(2),dp(4),dp(2))
        }
        mic=ImageButton(this).apply {
            val micIcon=resources.getIdentifier("i_mic","drawable",packageName)
            setImageResource(if(micIcon!=0) micIcon else android.R.drawable.ic_btn_speak_now)
            setColorFilter(composerIcon)
            background=roundedControl()
            scaleType=ImageView.ScaleType.CENTER
            setPadding(0,0,0,0)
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
            id=12345;isSaveEnabled=!gate.enabled
            textSize=16f
            setSingleLine(false);maxLines=5
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setTextColor(composerInk);setHintTextColor(palette.composerHint)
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
        bar.addView(mic,dp(48),dp(48))
        action=Button(this).apply {
            isAllCaps=false;setTextColor(composerIcon);background=roundedControl()
            minimumWidth=0;minimumHeight=0;minWidth=0;minHeight=0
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
                                else input.error="Please shorten the PDF request or wait for the model."
                            } else { input.text.clear();ark.send(q) {answer->if(canPresentPdf()) voice.readTyped(answer)}; bottom() }
                        }
                    }
                }
            }
        }
        bar.addView(action,LinearLayout.LayoutParams(-2,dp(48)))
        activityDivider=ActivityDivider(this).apply {
            addView(bar,LinearLayout.LayoutParams(-1,-2))
        }
        root.addView(activityDivider,-1,-2)
        content=root
        screen=FrameLayout(this).apply {setBackgroundColor(palette.surface)}
        content.visibility=View.INVISIBLE
        lockScreen=column().apply {
            setBackgroundColor(palette.surface);gravity=Gravity.CENTER
            setPadding(dp(24),dp(24),dp(24),dp(24))
            addView(label("ARK ONE.",25).apply {gravity=Gravity.CENTER;setTypeface(null,Typeface.BOLD)},-1,-2)
            lockMessage=label("Authentication required",15,muted).apply {gravity=Gravity.CENTER;setPadding(0,dp(12),0,dp(16))}
            addView(lockMessage,-1,-2)
            addView(Button(this@Chat).apply {
                text="Unlock ARK ONE."
                setOnClickListener {
                    // If Android interrupted a previous prompt, retry explicitly.
                    gate.pending?.let {cancelAuthentication(it)}
                    updateGateView()
                    if(gate.enabled && !gate.canAccess) authenticate(AppLockGate.Purpose.UNLOCK)
                }
            },-2,-2)
        }
        screen.addView(content,-1,-1)
        screen.addView(lockScreen,-1,-1)
        setContentView(screen)
        uiReady=true
        // The content is attached before interacting with the insets controller.
        screen.post {
            if(!isFinishing && !isDestroyed) runCatching {
                val bars=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                screen.windowInsetsController?.setSystemBarsAppearance(if(palette.light) bars else 0,bars)
            }
        }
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
                    .setNegativeButton("Cancel",null).showSecure()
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
                    preview.showSecure()
                }
            }.setNegativeButton("Close",null).showSecure()
    }
    private var salesPreview:android.app.AlertDialog?=null
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("opening",opening)
        outState.putInt("hour",openingHour)
        pdf.save(outState)
        (navigationPage ?: pendingNavigation)?.let {outState.putString("ark_menu_page",it.name)}
        super.onSaveInstanceState(outState)
    }
    fun canPresentPdf()=gate.canAccess && !isFinishing && !isDestroyed
    fun latestPdfAnswer():String? {
        val turns=ark.turns.value
        val complete=if(ark.status.value.phase=="Generating") turns.dropLast(1) else turns
        return complete.lastOrNull {it.answer.isNotBlank()}?.answer
    }
    fun requestPdfDraft(request:String):Boolean {
        if(!canPresentPdf() || !pdf.enabled || pdf.busy || voice.active || ark.status.value.phase!="Ready" || request.isBlank()) return false
        val prompt="Write a complete plain-text document in the requested language. Use readable headings and paragraphs. Request: "+request.trim()
        if(prompt.toByteArray().size>1320) return false
        ark.send(prompt,isolated=true,complete={answer ->
            if(answer!=null && canPresentPdf() && pdf.enabled)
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
    private fun replyText(turn:Turn):CharSequence = android.text.SpannableStringBuilder().append(styledName(turn.personality.orEmpty().ifBlank {person.name})).append("\n").append(((turn.answer as String?) ?: "").ifEmpty {"…"})
    private fun messageSize()=listOf(15,17,20)[getSharedPreferences("appearance",MODE_PRIVATE).getInt("font",1).coerceIn(0,2)]
    private var bottomQueued=false
    private fun bottom() {
        if(bottomQueued) return
        bottomQueued=true
        scroll.post {
            bottomQueued=false
            if(scroll.isAttachedToWindow) scroll.scrollTo(0,scroll.getChildAt(0).height)
        }
    }
    private fun render(s:State,t:List<Turn>) {
        activityDivider.update(s.phase, s.phase=="Generating" && t.lastOrNull()?.answer.isNullOrEmpty())
        navigationRefresh?.invoke()
        // Progress ticks change only the status line and progress bar.
        if(s.phase=="Download" && lastState?.phase=="Download" && lastState!=s && t===previous && !voice.active) {
            modelInfo.text=ark.selected.title+"  •  "+s.line
            progress.isIndeterminate=s.percent<0
            if(s.percent>=0) progress.progress=s.percent
            lastState=s
            return
        }
        if(s.phase=="Generating" && lastState==s && previous.size==t.size && t.isNotEmpty() &&
            previous.last().question==t.last().question && previous.last().answer!=t.last().answer &&
            (0 until t.lastIndex).all {previous[it]===t[it]}) {
            val follow=!scroll.canScrollVertically(1)
            last?.text=replyText(t.last())
            previous=t
            if(follow) bottom()
            return
        }
        lastState=s
        val loaded=s.phase in listOf("Ready","Generating","Switching")
        val lamp=when {
            loaded -> palette.loaded
            s.phase in listOf("Loading","Checking","Download","Closing") -> palette.loading
            else -> accent
        }
        brand.text=wordmark()
        input.hint=styledName(person.name,"Message ")
        val modelName=ark.selected.title
        val stateText=when {
            voice.active -> "$modelName is ${if(voice.phase.startsWith("Listening")) "listening" else "running"}"
            s.phase=="Generating" -> "$modelName is running"
            s.phase=="Switching" -> "$modelName is opening chat"
            s.phase=="Ready" -> "$modelName loaded"
            s.phase=="Loading" || s.phase=="Checking" -> "$modelName is loading"
            s.phase=="Download" -> "$modelName is downloading"
            s.phase=="Closing" -> "$modelName is pausing"
            s.phase=="Retry" -> "$modelName needs attention"
            else -> "$modelName is not loaded"
        }
        status.text=android.text.SpannableString("●  "+stateText).apply {
            setSpan(android.text.style.ForegroundColorSpan(lamp),0,1,33)
        }
        modelInfo.text=ark.selected.title+"  •  "+s.line
        topic.text=t.firstOrNull()?.question?.substringBefore('\n')?.take(48) ?: "New chat"
        mic.visibility=if(s.phase=="Ready" || s.phase=="Generating") View.VISIBLE else View.GONE
        mic.isEnabled=s.phase=="Ready" || voice.active
        mic.alpha=if(mic.isEnabled) 1f else .4f
        mic.contentDescription=if(voice.active) "End voice chat" else "Start voice chat"
        val listening=voice.active && listOf("Starting","Listening","Recognizing","Thinking").any {voice.phase.startsWith(it)}
        pulse(mic,listening)
        mic.setColorFilter(composerIcon)
        val chat=s.phase=="Ready" || s.phase=="Generating"
        pulse(action,s.phase=="Generating" && !voice.active,chat)
        action.setTextColor(if(chat) composerIcon else composerInk)
        val setup=s.phase in listOf("Install","Download")
        progress.visibility=if(s.phase in listOf("Checking","Loading","Download","Closing")) View.VISIBLE else View.GONE
        progress.isIndeterminate=s.percent<0
        if(s.percent>=0) progress.progress=s.percent
        field.visibility=if(chat || s.phase in listOf("Loading","Checking","Closing","Download")) View.VISIBLE else View.GONE
        input.isEnabled=s.phase=="Ready" && !voice.active
        val stopping=voice.active || s.phase=="Generating"
        action.text=when {
            stopping -> "■"
            s.phase=="Ready" -> "↑"
            s.phase=="Install" -> "Download  •  ${ark.selected.storage}"
            s.phase=="Idle" -> "Reload"
            else -> "Retry"
        }
        action.textSize=if(chat && !stopping) 30f else 16f
        action.contentDescription=if(stopping) "Stop" else if(chat) "Send" else action.text
        action.visibility=if(chat || s.phase in listOf("Retry","Install","Idle")) View.VISIBLE else View.GONE
        bar.visibility=if(s.phase in listOf("Loading","Checking","Closing","Download")) View.VISIBLE else action.visibility
        val actionWidth=if(chat) dp(48) else -1
        if(action.layoutParams.width!=actionWidth) action.layoutParams=LinearLayout.LayoutParams(actionWidth,dp(48))
        if(previous.isEmpty() && t.isNotEmpty() && !chat) opening=false
        val greeting=chat && (t.isEmpty() || opening)
        welcome.visibility=if(greeting || setup || s.phase=="Retry") View.VISIBLE else View.GONE
        title.text=when {
            setup -> "Set up ${ark.selected.title}"
            greeting -> styledName(person.name)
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
                        intArrayOf(Color.TRANSPARENT,palette.divider,Color.TRANSPARENT))
                },LinearLayout.LayoutParams(-1,maxOf(1,dp(1))).apply {bottomMargin=dp(6)})
                messages.addView(label(turn.question,messageSize()-1).apply {
                    setTextIsSelectable(true);background=box(palette.bubble);setPadding(dp(15),dp(12),dp(15),dp(12))
                },LinearLayout.LayoutParams(-2,-2).apply { gravity=Gravity.END;leftMargin=dp(if(resources.configuration.screenWidthDp>=640) 110 else 30);topMargin=dp(12) })
                last=label("",messageSize()).apply {
                    text=replyText(turn)
                    setTextIsSelectable(true);setPadding(dp(2),dp(16),dp(2),dp(18))
                    setLineSpacing(dp(4).toFloat(),1f)
                }
                messages.addView(last)
        }
        last?.text=t.lastOrNull()?.let {replyText(it)}
        previous=t
        if(follow) bottom()
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==73 && canPresentPdf()) voice.permission(results.firstOrNull()==0)
    }
    private fun updateGateView() {
        if(!uiReady || !::content.isInitialized || !::lockScreen.isInitialized) return
        val access=canPresentPdf()
        content.visibility=if(access) View.VISIBLE else View.INVISIBLE
        content.importantForAccessibility=if(access) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        lockScreen.visibility=if(access) View.GONE else View.VISIBLE
        if(access) {ark.enter();restoreNavigationIfAllowed()}
    }

    private fun finishAuthentication() {
        val result=gate.finish(SystemClock.elapsedRealtime()) { enabled ->
            // commit() also updates the in-memory preferences on disk failure.
            // Restore the old value before reporting failure.
            val saved=runCatching {gatePrefs.edit().putBoolean("lock",enabled).commit()}.getOrDefault(false)
            if(!saved) runCatching {gatePrefs.edit().putBoolean("lock",gate.enabled).commit()}
            saved
        }
        when(result) {
            AppLockGate.Result.APPLIED -> {
                input.isSaveEnabled=!gate.enabled
                lockMessage.text="Authentication required"
            }
            AppLockGate.Result.SAVE_FAILED -> lockMessage.text="Could not save App Lock. Try again."
            AppLockGate.Result.EXPIRED -> lockMessage.text="Authentication expired. Try again."
            AppLockGate.Result.NONE -> return
        }
        updateGateView()
        if(result==AppLockGate.Result.SAVE_FAILED)
            Toast.makeText(this,"Could not save App Lock; setting unchanged.",Toast.LENGTH_LONG).show()
    }

    private fun cancelAuthentication(request:AppLockGate.Request) {
        if(gate.cancel(request)) {
            val signal=auth;auth=null;signal?.cancel()
        }
    }

    private fun authenticate(purpose:AppLockGate.Purpose) {
        if(!uiReady || isFinishing || isDestroyed) return
        val request=gate.begin(purpose) ?: return
        val methods=android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        fun error(message:String) {
            if(!gate.cancel(request)) return
            auth=null
            lockMessage.text=message
            updateGateView()
            if(gate.foreground && gate.canAccess) Toast.makeText(this,message,Toast.LENGTH_LONG).show()
        }
        val manager=getSystemService(android.hardware.biometrics.BiometricManager::class.java)
        if(runCatching {manager?.canAuthenticate(methods)}.getOrNull()!=android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS) {
            error("Authentication unavailable. Set up a screen lock or strong biometric in Android Settings, then retry.")
            return
        }
        lockMessage.text="Authenticate using your device"
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(input.windowToken,0)
        updateGateView()
        voice.leave()
        val signal=CancellationSignal()
        auth=signal
        val title=when(purpose) {
            AppLockGate.Purpose.UNLOCK -> "Unlock ARK ONE."
            AppLockGate.Purpose.ENABLE -> "Enable App Lock"
            AppLockGate.Purpose.DISABLE -> "Disable App Lock"
        }
        try {
            android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle(title)
                .setAllowedAuthenticators(methods).build()
                .authenticate(signal,mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                    override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                        if(auth!==signal || !gate.authenticated(request,SystemClock.elapsedRealtime())) return
                        auth=null
                        finishAuthentication()
                    }
                    override fun onAuthenticationError(code:Int,msg:CharSequence?) {
                        if(auth===signal) error(msg?.toString()?.ifBlank {"Authentication canceled"} ?: "Authentication canceled")
                    }
                })
        } catch(e:Throwable) {
            signal.cancel()
            error("Unable to start authentication. Try again.")
        }
    }

    override fun onResume() {
        super.onResume()
        if(!uiReady) return
        gate.resume()
        finishAuthentication()
        updateGateView()
    }

    override fun onPostResume() {
        super.onPostResume()
        // Prompt after the activity is fully resumed so cancel/back cannot tear down Chat.
        if(uiReady && gate.enabled && !gate.canAccess && gate.pending==null && !isFinishing && !isDestroyed)
            authenticate(AppLockGate.Purpose.UNLOCK)
    }

    private fun dismissPrivateDialogs() {
        secretaryDialog?.dismiss();secretaryDialog=null
        navigation?.dismiss();navigation=null
        searchDialog?.dismiss();searchDialog=null
        editor?.dismiss();editor=null
        auxiliaryDialogs.toList().forEach {it.dismiss()};auxiliaryDialogs.clear()
        if(gate.enabled) pdf.closeDialogs()
        salesPreview?.dismiss();salesPreview=null
        learning.close();settingsWork.close()
        historyDialog?.dismiss();historyDialog=null
        voice.leave()
    }

    override fun onPause() {
        if(isChangingConfigurations) pendingNavigation=navigationPage ?: pendingNavigation
        gate.pause()
        if(uiReady && (gate.enabled || gate.pending!=null)) {
            updateGateView()
            dismissPrivateDialogs()
            if(::input.isInitialized)
                getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(input.windowToken,0)
        }
        super.onPause()
    }

    override fun onStop() {
        gate.pause()
        if(uiReady) {
            dismissPrivateDialogs()
            if(gate.enabled) updateGateView()
        }
        ark.leave()
        super.onStop()
    }
    override fun onDestroy() {
        uiReady=false
        gate.pending?.let {cancelAuthentication(it)}
        if(::pdf.isInitialized) pdf.destroy(isChangingConfigurations)
        ui.cancel();super.onDestroy()
    }
}
