package dev.arkcon.llm

import android.app.AlertDialog
import android.content.*
import android.widget.*
import com.google.gson.Gson

class Learning(private val host:Chat) {
    private var dialog:AlertDialog?=null
    fun close(){dialog?.dismiss();dialog=null}
    companion object {
        fun decode(data:String):List<Lesson>? {
            // Gson can assign null even to non-null Kotlin fields.
            val rows=try { Gson().fromJson(data,Array<Lesson?>::class.java) }
                catch(_:com.google.gson.JsonParseException) { return null }
            return rows?.map { row ->
                if(row==null || listOf<String?>(row.request,row.correction,row.rule,row.scope).contains(null)) return null
                row
            }
        }
        private fun load(ctx:Context):List<Lesson>? {
            val data=try {ctx.getSharedPreferences("lessons",Context.MODE_PRIVATE).getString("items","[]")}
                catch(_:ClassCastException) {return null}
            return data?.let {decode(it)}
        }
        fun read(ctx:Context):List<Lesson> = load(ctx).orEmpty()
    }
    private fun editable():List<Lesson>? {
        val items=load(host)
        if(items==null) Toast.makeText(host,"Could not read saved corrections. Original data kept.",Toast.LENGTH_LONG).show()
        return items
    }
    private fun store(items:List<Lesson>) {
        host.getSharedPreferences("lessons",Context.MODE_PRIVATE).edit().putString("items",Gson().toJson(items)).apply()
    }
    fun list() {
        close()
        val items=editable()?.reversed() ?: return
        val d=AlertDialog.Builder(host).setTitle("Saved corrections").setNegativeButton("Close",null)
        if(items.isEmpty()) d.setMessage("After a reply, tap Teach to save a correction or a reusable rule on this device.")
        else d.setItems(items.map {it.scope+" • "+it.request.take(55)}.toTypedArray()) {_,i->
            val item=items[i];edit(Turn(item.request,item.correction))
        }
        dialog=d.showSecure()
    }
    fun edit(turn:Turn) {
        close()
        val old=(editable() ?: return).find {it.request==turn.question.trim()}
        val column=LinearLayout(host).apply {orientation=LinearLayout.VERTICAL;setPadding(36,16,36,16)}
        fun note(s:String){column.addView(TextView(host).apply {text=s;setPadding(0,16,0,8)})}
        fun field(value:String)=EditText(host).apply {
            setText(value);minLines=2;maxLines=7;column.addView(this,-1,-2)
        }
        note(turn.question)
        note("Corrected answer for this exact request only. Clear it to save just a rule.")
        val answer=field(old?.correction ?: turn.answer)
        note("Optional rule for similar requests. Leave out names, prices and private details.")
        val rule=field(old?.rule.orEmpty())
        val scope=PrivateChoice(host,"Correction scope",Drafting.scopes,
            Drafting.scopes.indexOf(old?.scope ?: Drafting.scope(turn.question)).coerceAtLeast(0))
        column.addView(scope)
        note("Saved on this device across chats. The original chat stays unchanged.")
        val builder=AlertDialog.Builder(host).setTitle("Teach ARK ONE.")
            .setView(ScrollView(host).apply {addView(column)})
            .setNegativeButton("Cancel",null).setPositiveButton("Save",null)
        if(old!=null) builder.setNeutralButton("Delete") {_,_->
            dialog=AlertDialog.Builder(host).setMessage("Delete this saved correction and its rule?")
                .setPositiveButton("Delete") {_,_->editable()?.let {store(it-old);list()}}
                .setNegativeButton("Cancel",null).showSecure()
        }
        val d=builder.showSecure()
        dialog=d
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val a=answer.text.toString().trim()
            val r=rule.text.toString().trim()
            when {
                a.isEmpty() && r.isEmpty() -> rule.error="Enter a correction or a rule."
                r.toByteArray().size>256 -> rule.error="Use at most 256 UTF-8 bytes."
                a.toByteArray().size>12000 -> answer.error="Use at most 12,000 UTF-8 bytes."
                else -> {
                    val key=turn.question.trim()
                    val items=editable() ?: return@setOnClickListener
                    store(items.filterNot {it.request==key}+Lesson(key,a,r,scope.selectedItem.toString()))
                    d.dismiss()
                    Toast.makeText(host,"Saved for future requests",Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
