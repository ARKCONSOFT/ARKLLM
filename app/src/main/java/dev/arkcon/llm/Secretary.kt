package dev.arkcon.llm

import android.app.*
import android.content.*
import android.graphics.Color
import android.service.notification.NotificationListenerService
import android.view.WindowManager
import android.widget.*

data class ReplyTarget(val id:String,val time:Long,val pkg:String,val name:String,val body:String,
                       val pending:PendingIntent,val input:RemoteInput)

class SecretaryAccess:NotificationListenerService() {
    companion object { var instance:SecretaryAccess?=null; private set }
    override fun onListenerConnected(){ instance=this }
    override fun onListenerDisconnected(){ if(instance===this) instance=null }
    override fun onDestroy(){ if(instance===this) instance=null; super.onDestroy() }

    // Query only during an unlocked, user-initiated review. No notification archive.
    fun targets():List<ReplyTarget> = runCatching {
        activeNotifications.orEmpty().mapNotNull { item ->
            val n=item.notification
            if(item.packageName !in setOf("com.whatsapp","com.whatsapp.w4b") ||
               n.category!=Notification.CATEGORY_MESSAGE) return@mapNotNull null
            val style=Notification.Builder.recoverBuilder(this,n).style as? Notification.MessagingStyle
                ?: return@mapNotNull null
            val last=style.messages.lastOrNull() ?: return@mapNotNull null
            if(last.senderPerson==null) return@mapNotNull null
            val body=last.text?.toString().orEmpty()
            val name=n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            if(name.isBlank() || !ReplyPolicy.allowed(item.packageName,style.isGroupConversation ||
                style.conversationTitle!=null,n.flags and Notification.FLAG_GROUP_SUMMARY != 0,body)) return@mapNotNull null
            val action=n.actions.orEmpty().firstOrNull { a ->
                a.semanticAction==Notification.Action.SEMANTIC_ACTION_REPLY &&
                    a.actionIntent?.creatorPackage==item.packageName &&
                    a.remoteInputs.orEmpty().any { it.allowFreeFormInput }
            } ?: return@mapNotNull null
            ReplyTarget(item.key,item.postTime,item.packageName,name,body,action.actionIntent,
                action.remoteInputs.first { it.allowFreeFormInput })
        }.sortedByDescending { it.time }
    }.getOrDefault(emptyList())

    fun deliver(selected:ReplyTarget,text:String):Boolean {
        if(instance!==this || !ReplyPolicy.valid(text)) return false
        val live=targets().singleOrNull { it.id==selected.id && it.time==selected.time &&
            it.pkg==selected.pkg && it.name==selected.name && it.body==selected.body &&
            it.pending==selected.pending && it.input.resultKey==selected.input.resultKey } ?: return false
        return runCatching {
            val intent=Intent()
            val data=android.os.Bundle().apply { putCharSequence(live.input.resultKey,text) }
            RemoteInput.addResultsToIntent(arrayOf(live.input),intent,data)
            live.pending.send(this,0,intent)
        }.isSuccess
    }
}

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
    fun review(target:ReplyTarget?,missed:Boolean=false){
        panel.removeAllViews();scroll.scrollTo(0,0)
        button("‹  Secretary"){home()}
        label(target?.name ?: if(missed) "Missed call" else "Manual draft",22f)
        label(when(target?.pkg){"com.whatsapp.w4b"->"WhatsApp Business";"com.whatsapp"->"WhatsApp";else->"Copy only • choose the recipient yourself"})
        val source=if(target==null && !missed) field("Paste an incoming message") else null
        if(target!=null) label(target.body)
        val status=label("Check the recipient and every detail before sending.")
        val reply=field("Your reply",if(missed) "Sorry I missed your call. Could you send me a message about what you need?" else "")
        if(!missed) {
            button("Draft with Gemma") {
                val message=target?.body ?: source?.text?.toString().orEmpty()
                if(message.isBlank()) note("Enter a message first.")
                else if(ReplyPolicy.guarded(message) || message.toByteArray().size>800) {
                    reply.setText(ReplyPolicy.fallback(false))
                    status.text="Review needed • used a neutral template."
                } else {
                    val original=reply.text.toString()
                    status.text="Drafting locally…"
                    ark.secretaryDraft(message) { result ->
                        if(dialog.isShowing && canPresentPdf() && reply.parent===panel &&
                           original==reply.text.toString() && (target!=null || source?.text.toString()==message)) {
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
        if(target!=null){
            var submitted=false
            val send=button("Approve and send to "+target.name) {
                val value=reply.text.toString().trim()
                if(!ReplyPolicy.valid(value)) note("Enter a reply of up to 40 words and 500 characters.")
                else if(!submitted) {
                    submitted=true
                    if(SecretaryAccess.instance?.deliver(target,value)==true){
                        note("Passed to WhatsApp. Check delivery in the chat.");dialog.dismiss()
                    } else { note("Message changed or unavailable. Review again in WhatsApp.");home() }
                }
            }
            send.setTextColor(Color.rgb(255,88,108))
        }
    }
    home={
        panel.removeAllViews();scroll.scrollTo(0,0)
        label("Personal Secretary",24f)
        label("Review only • Nothing sends automatically")
        button("Paste a message"){review(null)}
        button("Missed-call reply"){review(null,true)}
        label("WhatsApp",19f)
        label("Optional Android notification access can expose notifications from all apps. ARK ONE checks active WhatsApp direct messages here. No notification history is saved. Revoke access any time in Settings.")
        button("Notification access settings"){
            runCatching { startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                .onFailure { note("Open Notification access in Android Settings.") }
        }
        val listener=SecretaryAccess.instance
        if(listener==null) label("After granting access, reopen Secretary.")
        else {
            button("Refresh messages"){home()}
            val entries=listener.targets()
            if(entries.isEmpty()) label("No eligible messages. Paste text if the notification has no supported reply action.")
            entries.forEach { t ->
                button((if(t.pkg=="com.whatsapp") "WhatsApp" else "Business")+"  ·  "+t.name+"\n"+t.body.take(70)){review(t)}
            }
        }
        button("Close"){dialog.dismiss()}
    }
    home()
    dialog.show()
    return dialog
}
