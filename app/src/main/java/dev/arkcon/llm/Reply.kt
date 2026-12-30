package dev.arkcon.llm

fun replyLimit(context:Int,input:Int,voice:Boolean):Int =
    minOf(if(voice) 512 else context/2,context-input-96).also {require(it>0)}

fun continuation(question:String,previous:String,retry:Boolean=false):String {
    fun clip(value:String,bytes:Int,tail:Boolean):String {
        val arr=value.toByteArray()
        if(arr.size<=bytes) return value
        var i=if(tail) arr.size-bytes else bytes
        while(i in arr.indices && (arr[i].toInt() and 192)==128) i+=if(tail) 1 else -1
        return if(tail) String(arr,i,arr.size-i,Charsets.UTF_8) else String(arr,0,i,Charsets.UTF_8)
    }
    val task=if(retry) "Complete the unfinished sentence only." else "Continue from the final words. Finish the remaining requested points."
    val prefix="Request:\n"+clip(question,if(question.toByteArray().size<=1320) 1320 else 520,false)+"\n"
    val suffix="\n$task Same voice. Only new text. No restart."
    val maxBytes=if(prefix.toByteArray().size>1050) 1600 else 1320
    val room=maxBytes-(prefix+suffix+"Answer ends:\n").toByteArray().size
    return prefix+"Answer ends:\n"+clip(previous,room.coerceIn(0,if(retry) 420 else 900),true)+suffix
}

fun probablyCut(text:String,events:Int,limit:Int):Boolean {
    val s=text.trimEnd()
    if(s.length<24 || s.endsWith("**") || s.endsWith('`')) return false
    // LiteRT emits fragments rather than an exact token count.
    val nearLimit=events>=limit*0.85 || (events>=limit*0.2 && s.toByteArray().size>=limit*3)
    val dangling=Regex("""(?i)\b(?:we|the|from|as|to|an|and|of|into|within|with|by|for|a)\s*["“]?$""").containsMatchIn(s)
    if(dangling && (nearLimit || s.length>300)) return true
    if(!nearLimit) return false
    if(s.endsWith('“') || (s.endsWith('"') && s.count {it=='"'}%2==1)) return true
    return s.last().isLetter() || s.last() in ",:;-" || s.last().category==CharCategory.NON_SPACING_MARK
}

private val heading=Regex("""(?m)^(?:#{1,6}\s+|\*\*)([^\n*:]{2,80})(?:[:*]|$)""")
private fun restarted(start:String,tail:String):Boolean {
    val first=tail.lineSequence().first().trim()
    if(start.length>=32 && tail.startsWith(start.take(32),ignoreCase=true)) return true
    if(start.last().isLetter() && (heading.containsMatchIn(first) ||
        Regex("""^(?:1[.)]\s+|(?:I am|I'm|My name is)\s+)""",RegexOption.IGNORE_CASE).containsMatchIn(first))) return true
    val titles=heading.findAll(start).map {it.groupValues[1].trim().lowercase()}.toSet()
    return heading.findAll(tail).any {it.groupValues[1].trim().lowercase() in titles}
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
    if(tail.isBlank() || restarted(start,tail) || repeatsPassage(start,tail)) return previous
    val separator=when {
        tail.first() in ".,!?;:)]" -> ""
        start.last() in ".!?।" -> "\n\n"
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


// Compare runs of words, including passages that recur in the middle of a continuation.
fun repeatsPassage(previous:String,extra:String):Boolean {
    if(previous.length<60 || extra.length<60) return false
    fun words(text:String)=text.lowercase().split(Regex("""[^\p{L}\p{M}\p{N}]+""")).filter {it.isNotEmpty()}
    val old=words(previous.takeLast(24000))
    val next=words(extra)
    if(old.size<12 || next.size<12) return false
    val haystack=" "+old.joinToString(" ")+" "
    return (0..next.size-12).any {i->
        val phrase=next.subList(i,i+12).joinToString(" ")
        phrase.length>=60 && haystack.contains(" $phrase ")
    }
}

// A numbered long-form request gets one bounded generation per section.
// Only opt in for explicit section outlines. Normal questions and lists stay unchanged.
class SectionPlan private constructor(val titles:List<String>,private val target:Int,private val requested:Int?) {
    companion object {
        private val numbered=Regex("""(?m)^[ \t]*(\d+)[.)][ \t]+([^\r\n]+)""")
        fun parse(q:String):SectionPlan? {
            if(q.toByteArray().size>1000 || !Regex("""(?i)\bsections\b""").containsMatchIn(q)) return null
            val items=numbered.findAll(q).toList()
            if(items.size !in 2..8 || items.withIndex().any { (i,m)->m.groupValues[1]!=(i+1).toString() }) return null
            val titles=items.map {it.value.trim()}.toMutableList()
            if(titles.any {it.toByteArray().size>128}) return null
            val total=Regex("""(?i)\b(\d{2,4})\s+words\b""").find(q)?.groupValues?.get(1)?.toInt()
            val conclusion=Regex("""(?i)\b(?:finish|end|conclude) with (?:a )?(?:short |brief )?conclusion\b""").containsMatchIn(q)
            if(conclusion && !titles.last().contains("conclusion",true)) titles.add("Conclusion")
            val words=if(total==null) 95 else ((total-if(conclusion) 45 else 0)/items.size).coerceIn(15,180)
            return SectionPlan(titles,words,total)
        }
    }
    private val space=Regex("""\s+""")
    private val terminal=Regex("""[.!?।。！？][”"’')*]*(?=\s|$)""")
    private fun count(text:String)=if(text.isBlank()) 0 else text.trim().split(space).size
    private fun goal(index:Int,previous:String):Int {
        if(titles[index]=="Conclusion") return minOf(target,45)
        val total=requested ?: return target
        val closing=titles.last()=="Conclusion"
        val remaining=titles.size-index-(if(closing) 1 else 0)
        val room=total-count(previous)-titles.drop(index).sumOf {count(it)}-(if(closing) minOf(45,target) else 0)
        return (room/remaining.coerceAtLeast(1)).coerceIn(15,180)
    }
    fun tokenCap(index:Int,previous:String,limit:Int):Int {
        if(requested==null && titles[index]!="Conclusion") return limit
        return minOf(limit,goal(index,previous)*3+56)
    }
    fun prompt(q:String,index:Int,retry:Boolean,previous:String=""):String {
        val title=titles[index]
        val words=goal(index,previous)
        val closing=title=="Conclusion"
        val task=if(closing) "Close the answer in your own words. Give one takeaway. No new topics."
            else "Stay on this topic. Do not preview later sections."
        val base=q+"\n\nWrite ONLY the body for \"$title\". "+task+
            " About "+(if(retry) maxOf(12,words*2/3) else words)+" words. No heading. Finish with a complete sentence."
        if(!closing || previous.isBlank()) return base
        // Use only content accepted in this answer, within the 2K prompt budget.
        val cue=previous.lineSequence().filter {it.isNotBlank() && it !in titles}
            .mapNotNull {line->terminal.find(line)?.let {line.take(it.range.last+1)}}
            .filter {it.toByteArray().size<=185}.toList()
        val context=if(retry) cue.takeLast(2) else cue.take(1)+cue.takeLast(1)
        var result=base
        for(sentence in context.distinct()) {
            val next=result+"\nEarlier point: "+sentence
            if(next.toByteArray().size<=1320) result=next
        }
        return result
    }
    fun rejection(q:String,previous:String,body:String,loop:Boolean):String?=when {
        loop || ReplyGuard.looping(body) -> "loop"
        body.isBlank() -> "no complete sentence"
        ReplyGuard.invalid(q,body) -> "invalid output"
        repeatsPassage(previous,body) -> "duplicate passage"
        else -> null
    }
    fun join(previous:String,index:Int,body:String)=
        (if(previous.isBlank()) "" else previous.trimEnd()+"\n\n")+titles[index]+"\n\n"+body
    fun body(index:Int,raw:String,previous:String=""):String {
        val title=titles[index]
        val lines=raw.trim().lines().toMutableList()
        if(title=="Conclusion") lines[0]=lines[0].replaceFirst(
            Regex("""(?i)^[#*\s]*(?:\d+[.)]\s*)?conclusion\**\s*[:：]\**\s*"""),"")
        val first=lines.first().trim(' ','#','*',':')
        if(first.equals(title.substringAfter(") "),true) || first.equals(title,true) || first.equals(title.substringAfter(". "),true)) lines.removeAt(0)
        val text=lines.takeWhile {line->
            val clean=line.trim(' ','#','*',':')
            titles.none {it.equals(clean,true) || it.substringAfter(". ").equals(clean,true)}
        }.joinToString("\n").trim()
        // Discard an incomplete tail instead of carrying it into the next section.
        val ends=terminal.findAll(text).map {it.range.last+1}.toList()
        val last=ends.lastOrNull() ?: return ""
        if(requested==null && title!="Conclusion") return text.take(last)
        val words=goal(index,previous)
        val allowance=words+maxOf(5,words/12)
        // Preserve complete sentences even when the first one exceeds its share.
        val boundary=space.findAll(text).drop(allowance-1).firstOrNull()?.range?.first ?: last
        val stop=ends.lastOrNull {it<=boundary} ?: ends.first()
        return text.take(stop)
    }
}
