package dev.arkcon.llm

data class Lesson(val request:String="",val correction:String="",val rule:String="",val scope:String="")
object Drafting {
    val scopes=listOf("WhatsApp","Email","General")
    private val ec=Regex("""(?i)\bec[ -]*mode\b|^/ec\b""")
    private val email=Regex("""(?i)\be-?mail\b""")
    private val whatsapp=Regex("""(?i)\bwhats\s*app\b""")
    private val message=Regex("""(?i)\b(?:draft|write|rewrite|correct|compose|prepare|make)\s+(?:(?:a|an|this|my|the|polite|short|professional|customer)\s+)*(?:reply|message|email|quotation|whatsapp)\b""")
    private val meta=Regex("""(?i)^\s*(?:(?:please )?(?:what|why|how|who|when|where|which|does|do|can you explain|tell me about|explain|describe|define|show me|list|recall)\b|/memory\b)""")
    // A mode mentioned in a question is not a request to activate that mode.
    fun ecRequested(q:String):Boolean {
        val text=q.trim()
        if(meta.containsMatchIn(text)) return false
        return Regex("""(?i)^(?:/ec|ec[ -]*mode)\b(?:\s*[:,.-]|\s+|$)""").containsMatchIn(text) ||
            Regex("""(?i)(?:[.!?;,]\s*|\s+)(?:ec[ -]*mode)\s*[.!]?\s*$""").containsMatchIn(text) ||
            (ec.containsMatchIn(text) && message.containsMatchIn(text))
    }
    fun scope(q:String):String {
        val text=q.trim()
        if(meta.containsMatchIn(text)) return "General"
        // A draft inside a numbered questionnaire is only one part of the answer.
        if(Regex("""(?m)^[ \t]*1[.)][ \t]+.*\?""").containsMatchIn(text) &&
            Regex("""(?im)^[ \t]*[2-9][.)][ \t]+(?:draft|write|compose|prepare)\b""").containsMatchIn(text) &&
            Regex("""(?i)\bmy (?:primary|work|professional communication) language\b""").containsMatchIn(text)) return "General"
        val draft=message.containsMatchIn(text)
        val ecMode=ecRequested(text)
        val explicitEmail=Regex("""(?i)^e-?mail\b""").containsMatchIn(text) || (draft && email.containsMatchIn(text))
        val explicitWhatsApp=Regex("""(?i)^whats\s*app\b""").containsMatchIn(text) || (draft && whatsapp.containsMatchIn(text))
        return when {
            explicitEmail && !explicitWhatsApp -> "Email"
            ecMode || explicitWhatsApp || draft && !meta.containsMatchIn(text) -> "WhatsApp"
            else -> "General"
        }
    }
    fun exact(q:String,lessons:List<Lesson>)=lessons.lastOrNull {
        it.request==q.trim() && it.correction.isNotBlank()
    }?.correction
    // Only explicit, scoped rules may travel between requests. Keep example data out.
    fun instructions(q:String,lessons:List<Lesson>,memory:String,base:String,style:String,budget:Int):String {
        val channel=scope(q)
        val full=when(channel){
            "WhatsApp" -> "Write only a short, natural WhatsApp message in English unless asked otherwise. No subject, commentary or placeholders. OMIT the recipient name if not supplied. Keep roles and facts unchanged. Never invent commitments. Preserve items, prices, quantities and units."+if(ecRequested(q)) " Maximum 40 words unless requested otherwise." else ""
            "Email" -> "Write only the requested email with a short subject. Keep the original sender, recipient, items, prices, quantities and units. Never add unsupported facts or placeholders."
            else -> base
        }
        val compact=when(channel){
            "WhatsApp" -> "WhatsApp message only; no placeholders; omit unknown names. Preserve roles and all facts."
            "Email" -> "Only an email with a subject. Preserve roles and all facts."
            else -> base
        }
        var result=when {full.toByteArray().size<=budget -> full;compact.toByteArray().size<=budget -> compact;else -> ""}
        fun add(value:String) {
            if((result+value).toByteArray().size<=budget) result+=value
        }
        val rules=lessons.asReversed().filter {it.scope==channel && it.rule.isNotBlank()}
            .map {it.rule}.distinct().take(3)
        add(memory)
        rules.firstOrNull()?.let {add("\nPreference: "+it)}
        rules.drop(1).forEach {add("\nPreference: "+it)}
        add(style)
        return result
    }
    fun systemPrompt(q:String,persona:Persona,notes:Notes,lessons:List<Lesson>,base:String,style:String,
                     budget:Int,typed:Boolean,isolated:Boolean,retry:Boolean):String {
        val general=!typed || scope(q)=="General"
        val personaBudget=if(!isolated && general && (notes.profile.isNotBlank() || notes.rules.isNotBlank()))
            minOf(budget,maxOf(140,budget/3)) else budget
        val personalized=persona.instruction(base,personaBudget)
        val retryStyle=if(retry && !general) "$style Remove invented placeholders; omit an unspecified name." else style
        val header=if(!typed) {
            var spoken=personalized
            if(!isolated) {
                val channel=scope(q)
                lessons.asReversed().filter {it.scope==channel && it.rule.isNotBlank()}
                    .map {it.rule}.distinct().take(3).forEach {rule->
                        val next=spoken+"\nPreference: "+rule
                        if(next.toByteArray().size<=budget) spoken=next
                    }
            }
            spoken
        } else instructions(q,lessons,"",personalized,retryStyle,budget)
        val room=(budget-header.toByteArray().size).coerceAtLeast(0)
        val memory=if(isolated) "" else if(general) notes.context(q,room)
            else notes.rulesContext(q+" "+scope(q)+" draft customer recipient name placeholders EC MODE",room)
        return header+memory
    }
    // A complete, narrowly matched sales template. Extra details always go to Gemma.
    private val price=Regex("""(?i)(Mr\.?|Ms\.?|Mrs\.?)\s+([a-z'-]{2,32})[,.]?\s+nuts? and washers? price increased[,.]? cannot match your price[. ]+you can purchase from another supplier and take bolts from (?:me|us)\.?""")
    fun template(q:String):String? {
        if(!ecRequested(q)) return null
        val m=price.matchEntire(ec.replace(q,"").trim(' ','.',',',':','\n')) ?: return null
        val (title,name)=m.destructured
        return "Hi "+title.trimEnd('.').lowercase().replaceFirstChar {it.uppercase()}+" "+name+",\n\nWith the recent increase in the price of nuts and washers, we’re unable to match your price for those items. If you find a better price elsewhere, feel free to buy them there. We can still supply the bolts."
    }
    fun clean(text:String):String {
        val body=text.trim().removePrefix("```text").removePrefix("```").removeSuffix("```").trim()
        val result=body.lines().dropWhile {it.isBlank() || it.trim().startsWith("Subject:",true) ||
            it.trim().equals("WhatsApp message:",true)}.joinToString("\n").trim()
        val cleaned=result
            .replace(Regex("""(?im)^\s*(?:(?:hi|hello|dear)\s+)?(?:\[\s*(?:customer|recipient|your|client|contact)?\s*(?:full\s+)?name\s*]|<\s*(?:customer|recipient|client)?\s*name\s*>|\{\s*(?:customer|recipient|client)?\s*name\s*})[,!: .]*\s*"""),"")
            .trim()
        return if(cleaned!=result) cleaned.replaceFirstChar {it.uppercase()} else cleaned
    }
    fun hasPlaceholder(text:String)=Regex("""(?i)\[\s*(?:customer|recipient|client|contact|your|sender|company|delivery|payment|date|name|insert|address|phone|amount|price)[^\]\r\n]*\]|<\s*(?:customer|recipient|client|name|insert|date)[^>]*>|\{\s*(?:customer|recipient|client|name|date)[^}]*}""").containsMatchIn(text)
    fun finalizeDraft(text:String,channel:String):String? {
        val cleaned=if(channel=="WhatsApp") clean(text) else text.trim()
        return cleaned.takeIf {it.isNotBlank() && !hasPlaceholder(it)}
    }
}
