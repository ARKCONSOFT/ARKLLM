package dev.arkcon.llm

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Local plugin registry. No downloaded plugins or executable external code. */
data class PluginDescriptor(val id:String,val name:String,val description:String)
val builtInPlugins=listOf(PluginDescriptor("pdf","PDF generation","Create A4 PDFs from local text or a Gemma reply."))

object PdfCore {
    const val MAX_TEXT=50000
    const val MAX_TITLE=120
    data class Draft(val title:String,val body:String)
    fun validate(title:String,body:String):Draft {
        val name=title.trim().ifEmpty {"ARK ONE. Document"}
        require(name.length<=MAX_TITLE) {"Title must contain no more than $MAX_TITLE characters."}
        require(body.isNotBlank()) {"Add document content first."}
        require(body.length<=MAX_TEXT) {"Document exceeds $MAX_TEXT characters. Split it into smaller documents."}
        return Draft(name,body.replace("\r\n","\n").replace('\r','\n'))
    }
    fun fileName(title:String):String {
        val safe=title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"),"_")
            .trim().trim('.').take(72).ifBlank {"ARK-LLM-Document"}
        val time=SimpleDateFormat("yyyyMMdd-HHmm",Locale.ROOT).format(Date())
        return "$safe-$time.pdf"
    }
    /** Group complete layout lines into pages without dropping or duplicating a line. */
    fun pageRanges(lineTops:List<Int>,available:Int):List<IntRange> {
        require(available>0 && lineTops.size>=2 && lineTops.zipWithNext().all { (a,b)->b>=a })
        val result=mutableListOf<IntRange>()
        var first=0
        val count=lineTops.size-1
        while(first<count) {
            var end=first+1
            while(end<count && lineTops[end+1]-lineTops[first]<=available) end++
            require(lineTops[end]-lineTops[first]<=available) {"A text line is too tall to fit the PDF page."}
            result+=first until end
            first=end
        }
        return result
    }
}
