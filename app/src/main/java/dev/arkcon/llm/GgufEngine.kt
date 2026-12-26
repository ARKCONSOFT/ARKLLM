package dev.arkcon.llm

fun interface TokenSink { fun onPiece(bytes:ByteArray):Boolean }
object GgufNative {
    init {System.loadLibrary("arkgguf")}
    external fun open(path:ByteArray,context:Int,threads:Int):Long
    external fun generate(handle:Long,turns:Array<ByteArray>,lfm:Boolean,limit:Int,temperature:Float,sink:TokenSink):Int
    external fun reset(handle:Long)
    external fun cancel(handle:Long)
    external fun close(handle:Long)
}
class GgufEngine(path:String,private val spec:LocalModel,context:Int,threads:Int):AutoCloseable {
    private var handle=GgufNative.open(path.toByteArray(),context,threads).also {check(it!=0L)}
    @Synchronized fun reset(){if(handle!=0L) GgufNative.reset(handle)}
    @Synchronized fun cancel(){if(handle!=0L) GgufNative.cancel(handle)}
    fun stream(system:String,prior:List<Turn>,question:String,limit:Int,temperature:Float,onPiece:(String)->Boolean):Int {
        val current=handle;check(current!=0L)
        val parts=mutableListOf("system",system)
        for(t in prior) {parts.add("user");parts.add(t.question);parts.add("assistant");parts.add(t.answer)}
        parts.add("user");parts.add(question)
        var pending=ByteArray(0)
        return GgufNative.generate(current,parts.map {it.toByteArray(Charsets.UTF_8)}.toTypedArray(),spec==LocalModel.LFM,limit,temperature) {piece->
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
