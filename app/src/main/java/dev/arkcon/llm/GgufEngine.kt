package dev.arkcon.llm

fun interface TokenSink { fun onPiece(bytes:ByteArray):Boolean }
object GgufNative {
    init {System.loadLibrary("arkgguf")}
    external fun open(path:ByteArray,context:Int,threads:Int):Long
    external fun generate(handle:Long,turns:Array<ByteArray>,templateMode:Int,limit:Int,temperature:Float,sink:TokenSink):Int
    external fun reset(handle:Long)
    external fun cancel(handle:Long)
    external fun close(handle:Long)
}
/** SmolLM3's documented non-thinking ChatML format. Keep personality and
 * memory in the custom system instructions, and include empty thought blocks
 * before prior assistant turns; the native formatter adds the last prefix.
 */
fun ggufMessages(spec:LocalModel,system:String,prior:List<Turn>,question:String,today:String):List<String> {
    val smol=spec==LocalModel.SMOL
    val header=if(smol) "## Metadata\n\nKnowledge Cutoff Date: June 2025\nToday Date: $today\nReasoning Mode: /no_think\n\n## Custom Instructions\n\n$system\n\n" else system
    val parts=mutableListOf("system",header)
    for(t in prior) {
        parts.add("user");parts.add(t.question)
        parts.add("assistant");parts.add(if(smol) "<think>\n\n</think>\n"+t.answer.trimStart('\n') else t.answer)
    }
    parts.add("user");parts.add(question)
    return parts
}

class GgufEngine(path:String,private val spec:LocalModel,context:Int,threads:Int):AutoCloseable {
    private var handle=GgufNative.open(path.toByteArray(),context,threads).also {check(it!=0L)}
    @Synchronized fun reset(){if(handle!=0L) GgufNative.reset(handle)}
    @Synchronized fun cancel(){if(handle!=0L) GgufNative.cancel(handle)}
    fun stream(system:String,prior:List<Turn>,question:String,limit:Int,temperature:Float,onPiece:(String)->Boolean):Int {
        val current=handle;check(current!=0L)
        val today=java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd MMMM uuuu",java.util.Locale.ENGLISH))
        val parts=ggufMessages(spec,system,prior,question,today)
        var pending=ByteArray(0)
        return GgufNative.generate(current,parts.map {it.toByteArray(Charsets.UTF_8)}.toTypedArray(),spec.templateMode,limit,temperature) {piece->
            // Keep incomplete multibyte UTF-8 tokens until their continuation arrives.
            val buf=pending+piece
            var end=buf.size
            var start=end-1
            while(start>=0 && (buf[start].toInt() and 0xc0)==0x80) start--
            if(start>=0) {
                val leading=buf[start].toInt() and 0xff
                val needed=when {leading<0x80->1;leading in 0xc2..0xdf->2;leading in 0xe0..0xef->3;leading in 0xf0..0xf4->4;else->1}
                if(end-start<needed) end=start
            } else if(buf.size<4) end=0
            pending=buf.copyOfRange(end,buf.size)
            end==0 || onPiece(String(buf,0,end,Charsets.UTF_8))
        }
    }
    @Synchronized override fun close(){if(handle!=0L){GgufNative.close(handle);handle=0L}}
}
