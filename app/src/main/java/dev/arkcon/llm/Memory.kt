package dev.arkcon.llm

import android.content.SharedPreferences

data class Notes(val profile:String="",val rules:String="") {
    fun append(q:String):Notes {
        val body=Memory.payload(q) ?: return this
        if(body.isBlank() || (profile+"\n\n"+rules).split("\n\n").contains(body) ||
            ("\n\n$profile\n\n$rules\n\n").contains("\n\n$body\n\n")) return this
        fun add(old:String)=listOf(old,body).filter(String::isNotBlank).joinToString("\n\n")
        return if(q.startsWith("/rule",true) || (q.startsWith("This is a permanent memory",true) &&
            !Regex("(?i)my (full )?name is|works? at|my employer").containsMatchIn(body)))
            copy(rules=add(rules)) else copy(profile=add(profile))
    }
    fun fits()=profile.length<=12000 && rules.length<=12000

    // Prefer complete relevant sentences, with newer facts winning ties.
    fun context(q:String,budget:Int):String {
        if(budget<=0) return ""
        val query=q.lowercase()
        val terms=Regex("""[\p{L}\p{N}]{3,}""").findAll(query).map {it.value}
            .filterNot {it in listOf("what","the","does","and","are","your","you","how","can","please")}.toSet()
        val topics=listOf("work employer company responsibilities job role professional sales purchasing",
            "name called preferred identity","native place from hometown","education educational qualification degree",
            "language malayalam english manglish","birthday birth born","live residence address")
            .map {it.split(" ")}.filter {it.any(terms::contains)}.flatten().toSet()
        val parts=(rules+"\n"+profile).split(Regex("""\n+|(?<=[.!?])(?<!B.Sc.)\s+(?=\p{Lu})"""))
            .asReversed().map(String::trim).filter(String::isNotEmpty).distinct()
            .sortedByDescending {s->
                val line=s.lowercase()
                terms.count {it in line}*10+topics.count {it in line}*3+
                    if("my name" in line || "my full name" in line || "work at" in line) 2 else 0
            }
        var result=""
        for(line in parts) {
            val prefix=if(result.isEmpty()) "\nSaved user facts and preferences:\n" else "\n"
            val next=result+prefix+line
            if(next.toByteArray().size<=budget) result=next
        }
        return result
    }

    fun recall(q:String,name:String):String? {
        val question=q.trim().lowercase().replace("’","'").replace(Regex("""\s+""")," ")
        if(question.trimEnd('?','.','!') in listOf("who are you","what is your name","what's your name","tell me your name")) return "I'm $name."
        if(question=="/memory") return listOf(profile,rules).filter(String::isNotBlank).joinToString("\n\n").ifBlank {"No saved memories."}
        val prompts=question.substringBefore("answer briefly").trimEnd(' ','.','?').split(Regex("""\?\s*"""))
        val answers=mutableListOf<String>()
        val lines=profile.split(Regex("""\n+|(?<=[.!?])(?<!B.Sc.)\s+(?=\p{Lu})""")).map(String::trim).asReversed()
        fun fact(title:String,pattern:String) {
            val value=lines.firstOrNull {Regex(pattern,RegexOption.IGNORE_CASE).containsMatchIn(it)}
            answers.add(value ?: "$title: not saved.")
        }
        for(p in prompts) when(p) {
            "what is your name","what's your name","who are you" -> answers.add("I'm $name.")
            "what is my name","what's my name","what is my full name" ->
                fact("Name","^(my (full )?name is |(full )?name:|call me )")
            "where do i work","who is my employer" -> fact("Employer","^((i|[\\p{L}-]+) works? (at|for) |employer:|company:)")
            "what are my professional responsibilities","what are my responsibilities" ->
                fact("Responsibilities","^((my|his|her) (professional )?)?responsibilities")
            "what is my native place and educational qualification","what is my native place","what is my educational qualification" -> {
                if("native" in p) fact("Native place","^(my )?native place")
                if("educational" in p) fact("Education","^(my )?(education|qualification|degree)")
            }
            else -> return null
        }
        return answers.distinct().joinToString("\n")
    }
}

object Memory {
    private val command=Regex("""(?is)^(?:/(?:remember|rule)\b|remember (?:this|the following)\b(?: as my permanent professional profile)?|this is a permanent memory to keep and follow in all future conversations\.|save (?:this )?(?:as )?(?:a )?memory\b|remember that\b)[.: \n\r-]*""")
    fun payload(q:String):String? {
        val hit=command.find(q) ?: return null
        return q.drop(hit.value.length).trim()
            .removePrefix("Store this information for future conversations. No business action is requested.")
            .removeSuffix("This is a memory update only. Acknowledge the memory request briefly.").trim()
    }
    @Synchronized fun read(p:SharedPreferences)=Notes(p.getString("profile","").orEmpty(),p.getString("rules","").orEmpty())
    @Synchronized fun write(p:SharedPreferences,old:Notes,next:Notes):Boolean {
        if(!next.fits() || read(p)!=old) return false
        fun commit(n:Notes)=p.edit().putString("profile",n.profile).putString("rules",n.rules).commit()
        if(commit(next) && read(p)==next) return true
        commit(old)
        return false
    }
    @Synchronized fun handle(p:SharedPreferences,q:String,name:String):String? {
        val old=read(p)
        val body=payload(q) ?: return old.recall(q,name)
        if(body.isBlank()) return "Use /remember followed by a fact, or /rule followed by an instruction."
        val next=old.append(q)
        if(next==old) return "Already saved."
        return if(write(p,old,next)) "Memory saved on this device." else "Memory not saved. Check available space and Memory & rules."
    }
}
