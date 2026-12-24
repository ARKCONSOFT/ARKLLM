package dev.arkcon.llm

data class Lesson(val request:String="",val correction:String="",val rule:String="",val scope:String="")
object Drafting {
    val scopes=listOf("WhatsApp","Email","General")
    private val ec=Regex("""(?i)\bec[ -]*mode\b|^/ec\b""")
    private val email=Regex("""(?i)\be-?mail\b""")
    private val whatsapp=Regex("""(?i)\bwhats\s*app\b""")
    private val message=Regex("""(?i)\b(?:draft|write|rewrite|correct)\s+(?:(?:a|an|this|my|the)\s+)?(?:reply|message)\b""")
    fun scope(q:String):String=when {
        email.containsMatchIn(q) && !whatsapp.containsMatchIn(q) -> "Email"
        whatsapp.containsMatchIn(q) || ec.containsMatchIn(q) || message.containsMatchIn(q) -> "WhatsApp"
        else -> "General"
    }
    fun exact(q:String,lessons:List<Lesson>)=lessons.lastOrNull {
        it.request==q.trim() && it.correction.isNotBlank()
    }?.correction
    // Only explicit, scoped rules may travel between requests. Keep example data out.
    fun instructions(q:String,lessons:List<Lesson>,memory:String,base:String,style:String,budget:Int):String {
        val channel=scope(q)
        val full=when(channel){
            "WhatsApp" -> "Rewrite my notes as a short, polite WhatsApp message in English unless asked otherwise. Output only the message. No subject, placeholders, commentary or sign-off. I sell building materials. Address the named person. Keep sender, recipient and meaning unchanged. Never invent details or ask for quotes unless requested. Preserve items, prices, quantities and units."
            "Email" -> "Write only the requested email with a short subject. Keep the original sender, recipient, items, prices, quantities and units. Never add unsupported facts or placeholders."
            else -> base
        }
        val compact=when(channel){
            "WhatsApp" -> "Only a polite WhatsApp rewrite from me to the named person. No subject. Preserve roles and all facts."
            "Email" -> "Only an email with a subject. Preserve roles and all facts."
            else -> base
        }
        var result=if(full.toByteArray().size<=budget) full else compact
        fun add(value:String) {
            if((result+value).toByteArray().size<=budget) result+=value
        }
        val rules=lessons.asReversed().filter {it.scope==channel && it.rule.isNotBlank()}
            .map {it.rule}.distinct().take(3)
        rules.firstOrNull()?.let {add("\nPreference: "+it)}
        add(memory)
        rules.drop(1).forEach {add("\nPreference: "+it)}
        add(style)
        return result
    }
    // A complete, narrowly matched sales template. Extra details always go to Gemma.
    private val price=Regex("""(?i)(Mr\.?|Ms\.?|Mrs\.?)\s+([a-z'-]{2,32})[,.]?\s+nuts? and washers? price increased[,.]? cannot match your price[. ]+you can purchase from another supplier and take bolts from (?:me|us)\.?""")
    fun template(q:String):String? {
        if(!ec.containsMatchIn(q)) return null
        val m=price.matchEntire(ec.replace(q,"").trim(' ','.',',',':','\n')) ?: return null
        val (title,name)=m.destructured
        return "Hi "+title.trimEnd('.').lowercase().replaceFirstChar {it.uppercase()}+" "+name+",\n\nWith the recent increase in the price of nuts and washers, we’re unable to match your price for those items. If you find a better price elsewhere, feel free to buy them there. We can still supply the bolts."
    }
    fun clean(text:String):String {
        val body=text.trim().removePrefix("```text").removePrefix("```").removeSuffix("```").trim()
        val result=body.lines().dropWhile {it.isBlank() || it.trim().startsWith("Subject:",true) ||
            it.trim().equals("WhatsApp message:",true)}.joinToString("\n").trim()
        return result.ifBlank {text}
    }
}
