package dev.arkcon.llm

import android.app.AlertDialog
import android.graphics.Color
import android.text.InputFilter
import android.widget.*

fun Chat.profileEditor(p:Persona,slot:Int=Persona.activeSlot(this),onSave:(Persona)->Unit):AlertDialog {
    val pad=(20*resources.displayMetrics.density).toInt()
    val panel=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;setPadding(pad,0,pad,pad)}
    fun label(s:String) {
        panel.addView(TextView(this).apply {text=s;textSize=14f;setTextColor(Color.LTGRAY);setPadding(0,pad,0,0)})
    }
    fun field(title:String,value:String,max:Int):EditText {
        label(title)
        return EditText(this).apply {
            hint=title;setSingleLine(max==24);if(max>24) maxLines=5;filters=arrayOf(InputFilter.LengthFilter(max));setText(value)
            panel.addView(this,-1,-2)
        }
    }
    val name=field("Name",p.name,24)
    val traits=field("Characteristics",p.traits,500)
    label("Intelligence level")
    val level=Spinner(this).apply {
        adapter=ArrayAdapter(this@profileEditor,android.R.layout.simple_spinner_dropdown_item,Persona.levels)
        setSelection(p.level);panel.addView(this,-1,pad*3)
    }
    label("Changes response depth on the same local model.")
    val tone=field("Personality",p.tone,1320)
    val dialog=AlertDialog.Builder(this).setTitle("Personality settings")
        .setView(ScrollView(this).apply {addView(panel)}).setNegativeButton("Cancel",null)
        .setPositiveButton("Save",null).create()
    dialog.setOnShowListener {
        dialog.getButton(-1).setOnClickListener {
            val n=name.text.toString().trim()
            if(n.isBlank() || n.any {it.isISOControl()}) {name.error="Enter a name";return@setOnClickListener}
            val next=Persona(n,traits.text.toString().trim(),level.selectedItemPosition,tone.text.toString().trim())
            next.save(this,slot);dialog.dismiss();onSave(next)
        }
    }
    dialog.show()
    return dialog
}

