package dev.arkcon.llm

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.widget.Button

/** Apply the flag before attaching the window, regardless of App Lock. */
fun <T:Dialog> T.showSecure():T {
    checkNotNull(window).addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    show()
    // AlertDialog uses a themed context; resolve the owning Chat to close it on relock.
    var owner:Context=context
    while(owner is ContextWrapper && owner !is Chat) {
        val next=owner.baseContext
        if(next===owner) break
        owner=next
    }
    (owner as? Chat)?.trackLockDialog(this)
    return this
}

fun AlertDialog.Builder.showSecure():AlertDialog=create().showSecure()

/** An explicit secure dialog rather than a framework-owned Spinner popup. */
class PrivateChoice(host:Chat,title:String,private val choices:List<String>,initial:Int):Button(host) {
    var selectedItemPosition=initial.coerceIn(0,choices.lastIndex)
        private set
    val selectedItem get()=choices[selectedItemPosition]
    init {
        isAllCaps=false
        text=selectedItem
        setOnClickListener {
            AlertDialog.Builder(host).setTitle(title)
                .setSingleChoiceItems(choices.toTypedArray(),selectedItemPosition) {d,i ->
                    selectedItemPosition=i
                    text=selectedItem
                    d.dismiss()
                }.setNegativeButton("Cancel",null).showSecure()
        }
    }
}
