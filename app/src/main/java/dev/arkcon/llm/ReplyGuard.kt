package dev.arkcon.llm

object ReplyGuard {
    private val languageRequest=Regex("""(?i)\b(translat\w*|language|malayalam|manglish|sinhala|sinhalese|arabic|hindi|urdu|tamil|telugu|french|spanish|chinese|japanese|german|korean|russian|nepali|bengali|bhojpuri|multilingual|bilingual|transliterat\w*)\b""")
    private val repeat=Regex("""([\p{L}\p{M}]{1,32})(?:\s+\1){5,}(?![\p{L}\p{M}])""")
    private val phrase=Regex("""([\p{L}\p{M}][^\r\n]{7,90}?[.!?।。])(?:\s*\1){2,}""")
    private val stuck=Regex("""(\p{L})\1{15,}""")
    fun english(q:String)=q.any { it in 'a'..'z' || it in 'A'..'Z' } &&
        q.none { it.isLetter() && it.code>127 } && !languageRequest.containsMatchIn(q)
    fun looping(text:String):Boolean {
        val tail=text.takeLast(512)
        return repeat.containsMatchIn(tail) || phrase.containsMatchIn(tail) || stuck.containsMatchIn(tail)
    }
    fun invalid(q:String,text:String,voice:String?=null):Boolean {
        if(text.isBlank() || text.trim().all { it=='.' || it=='…' } || looping(text)) return true
        if(if(voice==null) english(q) else voice=="English") {
            val letters=text.count { it.isLetter() }
            val stray=text.count { it in '\u0d00'..'\u0dff' && it.isLetter() }
            if(stray>=2 && stray*2>letters) return true
        }
        return false
    }
}
