package dev.arkcon.llm

import android.app.AlertDialog
import android.content.*
import android.widget.*

fun memoryPrompt(profile:String,rules:String):String {
    if(profile.isBlank() && rules.isBlank()) return ""
    return "\nSaved profile: "+profile+"\nUser preferences: "+rules
}

class WorkTools(private val chat:Chat,private val pdf:PdfPlugin) {
    private val prefs=chat.getSharedPreferences("work",Context.MODE_PRIVATE)
    private var dialog:AlertDialog?=null
    fun close() { dialog?.dismiss();dialog=null }
    fun menu() {
        close()
        dialog=AlertDialog.Builder(chat).setTitle("Offline work tools")
            .setItems(Business.forms.map {it.name}.toTypedArray()) { _,i->open(i) }
            .setNegativeButton("Close",null).show()
    }
    fun open(i:Int,previous:List<String>?=null) {
        close()
        val form=Business.forms[i]
        val memory=i==8
        val values=previous ?: if(memory) listOf("profile","rules").map {prefs.getString(it,"").orEmpty()} else form.defaults
        val pad=(20*chat.resources.displayMetrics.density).toInt()
        val box=LinearLayout(chat).apply {orientation=LinearLayout.VERTICAL;setPadding(pad,0,pad,pad)}
        fun note(s:String) { box.addView(TextView(chat).apply {text=s;setPadding(0,pad/2,0,0)}) }
        if(memory) note("Saved on this device. Up to 768 UTF-8 bytes including labels. Shorter prompts leave more room for memory. Clear both fields and save to forget.")
        if(i==7) note("Matching names and units are combined. Lines without a recognised quantity and unit stay intact for review.")
        val fields=form.labels.mapIndexed {j,label->
            note(label)
            EditText(chat).apply {
                setSingleLine(i !in listOf(5,7,8))
                if(i in listOf(5,7,8)) minLines=if(i==7) 6 else 2
                
                setText(values.getOrNull(j).orEmpty())
                box.addView(this,-1,-2)
            }
        }
        val d=AlertDialog.Builder(chat).setTitle(form.name).setView(ScrollView(chat).apply {addView(box)})
            .setNegativeButton("Cancel",null).setPositiveButton(if(memory) "Save" else "Run",null).show()
        dialog=d
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val input=fields.map {it.text.toString().trim()}
            if(input.any {it.length>12000}) {Toast.makeText(chat,"Limit each field to 12000 characters.",Toast.LENGTH_LONG).show();return@setOnClickListener}
            try {
                if(memory) {
                    require(memoryPrompt(input[0],input[1]).toByteArray().size<=768) {"Shorten the profile or rules."}
                    prefs.edit().putString("profile",input[0]).putString("rules",input[1]).apply()
                    close()
                    Toast.makeText(chat,"Memory saved",Toast.LENGTH_SHORT).show()
                } else {
                    val result=Business.run(i,input)
                    val share=result.substringBefore("\n\nInternal gross profit:")
                    close()
                    val builder=AlertDialog.Builder(chat).setTitle(form.name).setMessage(result+
                        if(i==4) "\nProfit is excluded from Copy and PDF." else "")
                        .setNegativeButton("Edit") {_,_->open(i,input)}
                        .setPositiveButton("Copy") {_,_->
                            chat.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(form.name,share))
                            Toast.makeText(chat,"Copied",Toast.LENGTH_SHORT).show()
                        }
                    if(pdf.enabled) builder.setNeutralButton("PDF") {_,_->pdf.edit(share,form.name)}
                    dialog=builder.show()
                }
            } catch(e:Exception) { Toast.makeText(chat,e.message?:"Check the input.",Toast.LENGTH_LONG).show() }
        }
    }
}
