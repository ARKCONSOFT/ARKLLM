package dev.arkcon.llm

fun replyLimit(context:Int,input:Int,voice:Boolean):Int =
    minOf(if(voice) 512 else context/2,context-input-96).also {require(it>0)}

fun continuation(question:String,previous:String):String {
    fun clip(value:String,bytes:Int,tail:Boolean):String {
        val arr=value.toByteArray()
        if(arr.size<=bytes) return value
        var i=if(tail) arr.size-bytes else bytes
        while(i in arr.indices && (arr[i].toInt() and 192)==128) i+=if(tail) 1 else -1
        return if(tail) String(arr,i,arr.size-i,Charsets.UTF_8) else String(arr,0,i,Charsets.UTF_8)
    }
    return "Original request: "+clip(question,280,false)+"\nEnd of your answer:\n"+clip(previous,820,true)+
        "\nContinue exactly where you stopped in the same language. Finish the answer. Only new text, no repetition."
}

fun probablyCut(text:String,events:Int,limit:Int):Boolean {
    val s=text.trimEnd()
    if(s.length<300 || events<limit*0.85 || s.endsWith("**") || s.endsWith('`')) return false
    return s.last() !in ".!?।。！？…)]}”\"|" && !s.last().isDigit()
}

fun appendReply(previous:String,extra:String):String {
    if(previous.isEmpty() || extra.isBlank()) return previous.ifEmpty {extra}
    val start=previous.trimEnd()
    var tail=extra.trimStart()
    if(start.endsWith(tail.trimEnd())) return previous
    for(n in minOf(start.length,tail.length,1000) downTo 12) {
        if(start.regionMatches(start.length-n,tail,0,n)) {
            tail=tail.drop(n).trimStart()
            break
        }
    }
    if(tail.isBlank()) return previous
    val separator=when {
        tail.first() in ".,!?;:)]" -> ""
        extra.startsWith("\n") || start.last() in ".!?।" -> "\n\n"
        else -> " "
    }
    return start+separator+tail
}

fun speechTag(text:String,fallback:String):String {
    val ml=text.count {it in 'ഀ'..'ൿ'}
    val en=text.count {it in 'a'..'z' || it in 'A'..'Z'}
    return when {
        ml>0 && ml*3>=en -> "ml-IN"
        en>0 -> "en-US"
        else -> fallback
    }
}
fun speechParts(text:String):List<String> {
    val clean=text.replace("**","").replace("`","").trim().ifBlank {text}
    val parts=mutableListOf<String>()
    var i=0
    while(i<clean.length) {
        var end=minOf(i+450,clean.length)
        if(end<clean.length) {
            val stop=clean.lastIndexOfAny(charArrayOf('.','!','?','\n',' '),end-1)
            if(stop>i+200) end=stop+1
            if(clean[end-1].isHighSurrogate()) end--
        }
        val part=clean.substring(i,end).trim()
        if(part.isNotEmpty()) parts.add(part)
        i=end
    }
    return parts
}

fun speechSpeed(percent:Int)=percent.coerceIn(70,150)/100f
fun speechEngineOrder(selected:String,installed:List<String>,default:String?):List<String?> {
    if(selected.isNotEmpty()) return if(selected in installed) listOf(selected) else emptyList()
    return listOf<String?>(null)+installed.distinct().filter {it!=default}
}
