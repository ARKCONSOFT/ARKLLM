package dev.arkcon.llm

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.File
import kotlinx.coroutines.*

object PdfRenderer {
    private const val WIDTH=595
    private const val HEIGHT=842
    private const val MARGIN=42
    private const val INNER=WIDTH-MARGIN*2
    private fun layout(text:String,size:Float,bold:Boolean=false):StaticLayout {
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color=Color.BLACK;textSize=size
            typeface=Typeface.create("sans-serif",if(bold) Typeface.BOLD else Typeface.NORMAL)
        }
        return StaticLayout.Builder.obtain(text,0,text.length,paint,INNER)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(true)
            .setLineSpacing(2f,1.12f).build()
    }
    fun write(draft:PdfCore.Draft,file:File) {
        val title=layout(draft.title,19f,true)
        val body=layout(draft.body,12f)
        val bodyTop=MARGIN+title.height+20
        val available=HEIGHT-MARGIN-24-bodyTop
        val ranges=PdfCore.pageRanges((0..body.lineCount).map { body.getLineTop(it) },available)
        val footer=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=Color.DKGRAY;textSize=9f;typeface=Typeface.create("sans-serif",Typeface.NORMAL)
        }
        val pdf=PdfDocument()
        try {
            ranges.forEachIndexed { index,lines ->
                val page=pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH,HEIGHT,index+1).create())
                val canvas=page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.save();canvas.translate(MARGIN.toFloat(),MARGIN.toFloat());title.draw(canvas);canvas.restore()
                canvas.save()
                val start=body.getLineTop(lines.first)
                val end=body.getLineBottom(lines.last)
                canvas.clipRect(MARGIN.toFloat(),bodyTop.toFloat(),(WIDTH-MARGIN).toFloat(),
                    (bodyTop+end-start).toFloat())
                canvas.translate(MARGIN.toFloat(),(bodyTop-start).toFloat());body.draw(canvas);canvas.restore()
                val pageLabel="${index+1} / ${ranges.size}"
                canvas.drawText(pageLabel,WIDTH-MARGIN-footer.measureText(pageLabel),(HEIGHT-MARGIN).toFloat(),footer)
                pdf.finishPage(page)
            }
            file.outputStream().use { pdf.writeTo(it) }
        } finally {pdf.close()}
        check(file.length()>5) {"PDF could not be generated."}
    }
}

/** Built-in, user-controlled PDF generation. All rendering happens on the device. */
class PdfPlugin(private val chat:Chat,private val ui:CoroutineScope) {
    companion object { const val SAVE_REQUEST=304 }
    private val prefs=chat.getSharedPreferences("ark_plugins",Context.MODE_PRIVATE)
    var enabled:Boolean
        get()=prefs.getBoolean("pdf_enabled",true)
        private set(value) { prefs.edit().putBoolean("pdf_enabled",value).apply() }
    private var pending:File?=null
    private var activeDialog:AlertDialog?=null
    var busy=false
        private set
    private fun dp(n:Int)=(n*chat.resources.displayMetrics.density).toInt()
    private fun toast(s:String) = Toast.makeText(chat,s,Toast.LENGTH_LONG).show()
    private fun dismissDialog() { activeDialog?.dismiss();activeDialog=null }
    private val work by lazy { WorkTools(chat,this) }
    fun closeDialogs() { work.close();dismissDialog() }
    fun save(state:Bundle) { pending?.let { state.putString("ark_pdf_pending",it.name) } }
    fun restore(state:Bundle?) {
        val name=state?.getString("ark_pdf_pending") ?: return
        if(name.matches(Regex("ark-pdf-[0-9]+[.]pdf"))) {
            val found=File(chat.cacheDir,name)
            if(found.isFile) {pending=found;busy=true}
        }
    }
    fun destroy(recreating:Boolean) {
        work.close()
        closeDialogs()
        if(!recreating) pending?.delete()
        pending=null
    }
    fun show() {
        if(busy) {toast("Please finish the current PDF export.");return}
        dismissDialog()
        val root=LinearLayout(chat).apply {orientation=LinearLayout.VERTICAL;setPadding(dp(22),dp(8),dp(22),dp(4))}
        fun toolButton()=Button(chat).apply {
            setBackgroundResource(android.R.drawable.list_selector_background)
            gravity=Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(10),0,dp(10),0)
            minimumHeight=dp(48)
        }
        root.addView(toolButton().apply {
            isAllCaps=false;text="Work tools & memory"
            setOnClickListener {dismissDialog();work.menu()}
        },-1,-2)
        val descriptor=builtInPlugins.first { it.id=="pdf" }
        val toggle=CheckBox(chat).apply { text=descriptor.name;isChecked=enabled;textSize=18f }
        root.addView(toggle)
        root.addView(TextView(chat).apply {
            text="Save text or a reply as an A4 PDF on this device."
            setPadding(0,dp(6),0,dp(12))
        })
        val export=toolButton().apply {
            isAllCaps=false;text="Create PDF";isEnabled=enabled
            setOnClickListener {
                dismissDialog()
                edit("")
            }
        }
        val ai=toolButton().apply {
            isAllCaps=false;text="Draft with Gemma";isEnabled=enabled
            setOnClickListener {dismissDialog();prompt()}
        }
        val last=toolButton().apply {
            isAllCaps=false;text="Use last reply";isEnabled=enabled
            setOnClickListener {dismissDialog();edit(chat.latestPdfAnswer().orEmpty())}
        }
        root.addView(export,-1,-2);root.addView(ai,-1,-2);root.addView(last,-1,-2)
        toggle.setOnCheckedChangeListener { _,checked ->
            enabled=checked;export.isEnabled=checked;ai.isEnabled=checked;last.isEnabled=checked
        }
        activeDialog=AlertDialog.Builder(chat).setTitle("Tools").setView(ScrollView(chat).apply {addView(root)})
            .setNegativeButton("Close",null).showSecure()
    }
    private fun prompt() {
        if(!enabled) return
        val field=EditText(chat).apply {
            hint="Describe the document to create"
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines=3;gravity=Gravity.TOP
            filters=arrayOf(InputFilter.LengthFilter(1320))
        }
        val content=LinearLayout(chat).apply {setPadding(dp(20),0,dp(20),0);addView(field,-1,-2)}
        val dialog=AlertDialog.Builder(chat).setTitle("Draft PDF with Gemma").setView(content)
            .setNegativeButton("Cancel",null).setPositiveButton("Generate",null).create()
        activeDialog=dialog
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value=field.text.toString().trim()
                if(value.isBlank()) {field.error="Enter a document request";return@setOnClickListener}
                if(chat.requestPdfDraft(value)) dialog.dismiss()
                else field.error="Wait for the local AI to be ready and keep the request short. You can create a PDF manually without the model."
            }
        }
        dialog.showSecure()
    }
    fun edit(initial:String,title:String="ARK ONE. Document") {
        if(!enabled || busy || chat.isFinishing || chat.isDestroyed) return
        dismissDialog()
        val documentTitle=EditText(chat).apply {
            hint="Document title";setText(title);setSingleLine(true)
            filters=arrayOf(InputFilter.LengthFilter(PdfCore.MAX_TITLE))
        }
        val body=EditText(chat).apply {
            hint="Document content";setText(initial)
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines=7;maxLines=12;gravity=Gravity.TOP
            filters=arrayOf(InputFilter.LengthFilter(PdfCore.MAX_TEXT))
        }
        val column=LinearLayout(chat).apply {
            orientation=LinearLayout.VERTICAL;setPadding(dp(20),0,dp(20),dp(6))
            addView(documentTitle,-1,-2)
            addView(body,-1,-2)
            addView(TextView(chat).apply {
                text="A4 • automatic page breaks • editable plain text"
                setPadding(0,dp(8),0,0);textSize=12f
            })
        }
        val scroller=ScrollView(chat).apply {addView(column)}
        val dialog=AlertDialog.Builder(chat).setTitle("Create PDF").setView(scroller)
            .setNegativeButton("Cancel",null).setPositiveButton("Save PDF",null).create()
        activeDialog=dialog
        dialog.setOnShowListener {
            dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val draft=try {PdfCore.validate(documentTitle.text.toString(),body.text.toString())}
                    catch(e:IllegalArgumentException) {body.error=e.message;return@setOnClickListener}
                dialog.dismiss();prepare(draft)
            }
        }
        dialog.showSecure()
    }
    private fun prepare(draft:PdfCore.Draft) {
        if(busy) return
        busy=true
        pending?.delete();pending=null
        ui.launch {
            var file:File?=null
            try {
                file=withContext(Dispatchers.IO) {
                    File.createTempFile("ark-pdf-", ".pdf",chat.cacheDir).also {
                        try { PdfRenderer.write(draft,it) } catch(t:Throwable) { it.delete();throw t }
                    }
                }
                if(!chat.canPresentPdf()) {file?.delete();busy=false;return@launch}
                pending=file
                val picker=Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type="application/pdf"
                    putExtra(Intent.EXTRA_TITLE,PdfCore.fileName(draft.title))
                }
                chat.startActivityForResult(picker,SAVE_REQUEST)
            } catch(e:CancellationException) {file?.delete();pending=null;busy=false;throw e}
            catch(e:Exception) {file?.delete();pending=null;busy=false;toast("Could not create PDF: ${e.message ?: "Unknown error"}")}
        }
    }
    fun result(saved:Boolean,uri:Uri?) {
        val file=pending
        pending=null
        if(!saved || uri==null) {file?.delete();busy=false;return}
        if(file==null) {busy=false;toast("The PDF draft expired. Create it again.");return}
        ui.launch {
            try {
                withContext(Dispatchers.IO) {
                    chat.contentResolver.openOutputStream(uri,"w")?.use { out -> file.inputStream().use { it.copyTo(out) } }
                        ?: error("Unable to open the selected destination.")
                }
                toast("PDF saved successfully.")
            } catch(e:CancellationException) {throw e}
            catch(e:Exception) {toast("Could not save the PDF. Try a different destination.")}
            finally {file.delete();busy=false}
        }
    }
}
