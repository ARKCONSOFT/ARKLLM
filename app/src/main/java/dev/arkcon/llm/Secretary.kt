package dev.arkcon.llm

import android.app.*
import android.content.*
import android.graphics.Color
import android.view.WindowManager
import android.widget.*

fun Chat.secretary(ark:Ark):Dialog {
    val host=this
    val dialog=Dialog(host,android.R.style.Theme_Material_NoActionBar)
    dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    fun px(i:Int)=(resources.displayMetrics.density*i).toInt()
    val panel=LinearLayout(host).apply {
        orientation=LinearLayout.VERTICAL
        setPadding(px(20),px(38),px(20),px(48))
        setBackgroundColor(Color.BLACK)
    }
    val scroll=ScrollView(host).apply { addView(panel) }
    dialog.setContentView(scroll)
    fun label(s:String,size:Float=15f)=TextView(host).apply {
        text=s;textSize=size;setTextColor(if(size>=18) Color.WHITE else Color.LTGRAY)
        setPadding(0,px(9),0,px(9));panel.addView(this,-1,-2)
    }
    fun button(s:String,action:()->Unit)=Button(host).apply {
        text=s;isAllCaps=false;setOnClickListener { if(canPresentPdf()) action() };panel.addView(this,-1,-2)
    }
    fun field(h:String,s:String="")=EditText(host).apply {
        hint=h;setText(s);minLines=2;isSaveEnabled=false
        imeOptions=imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        panel.addView(this,-1,-2)
    }
    fun note(s:String)=Toast.makeText(host,s,Toast.LENGTH_LONG).show()
    lateinit var home:()->Unit
    fun review(missed:Boolean=false){
        panel.removeAllViews();scroll.scrollTo(0,0)
        button("‹  Secretary"){home()}
        label(if(missed) "Missed call" else "Manual draft",22f)
        label("Review the reply, then choose your recipient in the sharing app.")
        val source=if(!missed) field("Paste an incoming message") else null
        val status=label("Check the recipient and every detail before sending.")
        val reply=field("Your reply",if(missed) "Sorry I missed your call. Could you send me a message about what you need?" else "")
        if(!missed) {
            button("Draft with Gemma") {
                val message=source?.text?.toString().orEmpty()
                if(message.isBlank()) note("Enter a message first.")
                else if(ReplyPolicy.guarded(message) || message.toByteArray().size>800) {
                    reply.setText(ReplyPolicy.fallback(false))
                    status.text="Review needed • used a neutral template."
                } else {
                    val original=reply.text.toString()
                    status.text="Drafting locally…"
                    ark.secretaryDraft(message) { result ->
                        if(dialog.isShowing && canPresentPdf() && reply.parent===panel &&
                           original==reply.text.toString() && source?.text?.toString()==message) {
                            reply.setText(result ?: ReplyPolicy.fallback(false))
                            status.text=if(result==null) "Gemma unavailable or draft filtered. Neutral template used." else "Gemma draft • verify before sending."
                        }
                    }
                }
            }
            button("Busy reply"){ reply.setText(ReplyPolicy.fallback(true));status.text="Busy template" }
        }
        button("Copy reply"){
            val value=reply.text.toString().trim()
            if(value.isNotBlank()){
                val clip=ClipData.newPlainText("Reply",value)
                clip.description.extras=android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE",true) }
                getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                note("Copied to clipboard")
            }
        }
        button("Share reply…") {
            val value=reply.text.toString().trim()
            if(!ReplyPolicy.valid(value)) note("Use up to 40 words and 500 characters.")
            else {
                val share=Intent(Intent.ACTION_SEND).apply {
                    type="text/plain"
                    putExtra(Intent.EXTRA_TEXT,value)
                }
                runCatching { host.startActivity(Intent.createChooser(share,"Share reply")) }
                    .onFailure { note("Unable to share. Copy the reply instead.") }
            }
        }
    }
    home={
        panel.removeAllViews();scroll.scrollTo(0,0)
        label("Personal Secretary",24f)
        label("Review only • Nothing sends automatically")
        button("Paste a message"){review()}
        button("Missed-call reply"){review(true)}
        label("Paste only the message you want to use. ARK ONE cannot read incoming notifications. Choose WhatsApp in the share menu and confirm the recipient before sending.")
        button("Close"){dialog.dismiss()}
    }
    home()
    dialog.show()
    return dialog
}
