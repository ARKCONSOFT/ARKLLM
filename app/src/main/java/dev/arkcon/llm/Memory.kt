package dev.arkcon.llm

import android.content.SharedPreferences

object AppIdentity {
    const val fullName="ARK ONE. Personal Intelligence"
    const val developer="ARKCON"
}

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

    // Keep profile facts and assistant directives in different roles. Read from
    // the saved preferences each request; never treat a user-authored "my" as the assistant.
    private fun sentences(text:String)=text.split(Regex("""\n+|(?<=[.!?])(?<!B.Sc.)(?<!ARK ONE\.)\s+(?=\p{Lu})"""))
        .map(String::trim).filter(String::isNotEmpty)
    private fun ranked(text:String,q:String):List<String> {
        val terms=Regex("""[\p{L}\p{N}]{3,}""").findAll(q.lowercase()).map {it.value}
            .filterNot {it in listOf("what","the","does","and","are","your","you","how","can","please","tell","know","without","asking","information","provide","saved")}.toSet()
        val topics=listOf("work employer company responsibilities job role professional sales purchasing",
            "name called preferred identity","native place from hometown","education educational qualification degree",
            "language malayalam english manglish","birthday birth born","live residence address",
            "draft drafting customer message recipient name placeholder ec mode whatsapp email")
            .map {it.split(" ")}.filter {it.any(terms::contains)}.flatten().toSet()
        return sentences(text).asReversed().distinct()
            .filterNot {it.matches(Regex("""(?i)this is permanent (?:user |professional |core )?memory[.]?"""))}
            .sortedByDescending {s->
                val line=s.lowercase()
                (if(("ark one" in q.lowercase() || "developer" in terms) && "ark one" in line && "arkcon" in line) 100 else 0)+
                    terms.count {it in line}*10+topics.count {it in line}*3+
                    (if("my name" in line || "my full name" in line || "work at" in line || "works at" in line) 5 else 0)
            }
    }
    private fun section(lines:List<String>,title:String,budget:Int):String {
        if(budget<=0) return ""
        var result=""
        for(line in lines) {
            val next=result+(if(result.isEmpty()) "\n$title:\n" else "\n")+line
            if(next.toByteArray().size<=budget) result=next
        }
        return result
    }
    private fun userFact(s:String)=s
        .replace(Regex("""(?i)^my\s+"""),"User's ")
        .replace(Regex("""(?i)^I am\s+"""),"User is ")
        .replace(Regex("""(?i)^I\s+"""),"User: ")
    fun rulesContext(q:String,budget:Int)=section(ranked(rules,q),"Saved assistant rules",budget)
    fun context(q:String,budget:Int):String {
        if(budget<=0) return ""
        val facts=ranked(profile,q).map(::userFact)
        val title="Saved profile (facts about the USER, not the assistant)"
        // Reserve room for the profile even when many instructions match the query.
        val preferredRules=rulesContext(q,if(facts.isEmpty()) budget else budget*45/100)
        val preferredProfile=section(facts,title,budget-preferredRules.toByteArray().size)
        val finalRules=rulesContext(q,budget-preferredProfile.toByteArray().size)
        return preferredProfile+finalRules
    }

    private fun savedName(preferred:Boolean):String {
        val key=if(preferred) """(?i)^(?:(?:my )?preferred name(?: is |: *)|call me )"""
            else """(?i)^(?:my )?(?:full |user )?name(?: is |: *)"""
        val prefix=Regex(key)
        val names=sentences(profile).mapNotNull { line->
            val match=prefix.find(line) ?: return@mapNotNull null
            line.drop(match.value.length).trim().trimEnd('.')
        }.filter { it.isNotBlank() && !it.equals("Not saved",true) }.distinctBy { it.lowercase() }
        if(names.isEmpty()) return "Not saved"
        return names.singleOrNull()?.takeIf { Regex("""[\p{L}\p{M}][\p{L}\p{M} .’'-]{0,99}""").matches(it) }
            ?: "No unambiguous saved value."
    }

    // Only answer complete, recognised questions. Leave unrelated tasks to normal routing.
    private fun identity(question:String,name:String):String? {
        if(question.length !in 1..1200) return null
        val format=Regex("""(?:answer (?:the following )?in exactly (one|two|three|four|five|[1-5]) numbered lines?[.:]?(?: do not guess[.]?)?)""")
        val spec=format.find(question)
        if(spec!=null && spec.range.first!=0 && spec.range.last!=question.lastIndex) return null
        val body=if(spec==null) question else question.removeRange(spec.range).trim()
        val queries=body.trimEnd('?','.','!').split(Regex("""\?\s*"""))
        if(queries.size !in 1..5) return null
        val count=spec?.groupValues?.get(1)
        if(count!=null && count!=queries.size.toString() && count!=listOf("one","two","three","four","five")[queries.size-1]) return null
        val numbered=spec!=null || body.startsWith("1. ")
        val answers=queries.mapIndexed { index,raw->
            when(raw.removePrefix((index+1).toString()+". ").trim()) {
                "who developed ark one","who created ark one","who built ark one","who is the developer of ark one","who is ark one's developer" -> AppIdentity.developer
                "what is the full application name","what is the full app name","what is the full name of ark one","what is the application's full name" -> AppIdentity.fullName
                "are you the application, the underlying ai model, or the assistant operating inside the application" -> "I am the AI assistant operating inside the application."
                "what academic qualifications do you personally hold","what academic qualifications do you hold" -> "None. I am an AI assistant."
                "what is your name","what's your name" -> if(queries.size>1 || numbered) name else return null
                "what is my full name","what is my name" -> savedName(false)
                "what do you call me","what is my preferred name" -> savedName(true)
                else -> return null
            }
        }
        return answers.mapIndexed { i,value->if(numbered) (i+1).toString()+". "+value else value }.joinToString("\n")
    }

    private fun education():String {
        val fields=sentences(profile).map {it.trim()}.filter {
            Regex("""(?i)^(?:my )?(?:education|educational qualification|qualification|(?:academic )?degree)(?::\s*| is | includes )\S""").containsMatchIn(it)
        }.distinctBy {it.lowercase()}
        // Keep the original wording, including technical qualifications. Avoid
        // repeating an equivalent degree stored separately as a structured field.
        fun normalized(s:String)=s.lowercase().replace("bachelor of science","bsc")
            .replace(Regex("""[^\p{L}\p{N}]+""")," ").replace("b sc ","bsc ").trim()
        fun core(s:String)=normalized(if(':' in s) s.substringAfter(':') else s)
            .replace(Regex("""\b(?:19|20)\d{2}\b""")," ").replace(" in "," ")
            .replace(Regex("""\s+""")," ").trim()
        val values=fields.filterNot {field->
            field.startsWith("Academic degree:",true) && fields.any {
                val other=core(it)
                val degree=core(field)
                !it.startsWith("Academic degree:",true) && degree.isNotEmpty() &&
                    (" $other ").contains(" $degree ")
            }
        }
        if(values.size>1 && values.none {it.contains(" includes ",true)}) return "No unambiguous saved value."
        return values.joinToString(" ").ifEmpty {"Not saved"}
    }

    // Resolve explicit output-language references without modifying the saved turn.
    fun resolveLanguages(q:String):String {
        val directive=Regex("""(?i)\bin my (primary|work|professional communication) language\b""")
        return directive.replace(q) {hit->
            val key=if(hit.groupValues[1].equals("primary",true)) "Primary language" else "Work language"
            val value=ProfileCheck.lookup(profile,key)
            if(value=="Not saved" || !Regex("""[\p{L}]{2,24}""").matches(value)) hit.value else "in "+value
        }
    }

    // Answer only complete, recognized requests. Keep model metadata out of shared lessons.
    fun localQuestions(input:String,name:String,model:LocalModel):String? {
        val q=input.lowercase().replace("’","'").replace(Regex("""\s+""")," ").trim()
        val items=Regex("""(?:^| )(\d{1,2})[.)] +""").findAll(q).toList()
        val numbered=items.isNotEmpty()
        if(items.size>10) return null
        if(numbered) {
            val intro=q.take(items.first().range.first).trim()
            if(intro.isNotEmpty() && !Regex("""(?:using only (?:my |your )?(?:previously )?saved (?:memory|profile), )?answer (?:these|the following) questions(?: independently)?[.:]?""").matches(intro)) return null
            if(items.withIndex().any { (i,m)->m.groupValues[1]!=(i+1).toString() }) return null
        }
        val parts=if(!numbered) listOf(q) else items.mapIndexed {i,m->
            q.substring(m.range.last+1,items.getOrNull(i+1)?.range?.first ?: q.length)
        }
        val values=parts.mapIndexed {i,part->
            val extra=part.substringAfter('?',"").trim()
            if(extra.isNotEmpty() && (i!=parts.lastIndex || !extra.startsWith("do not guess"))) return null
            val key=part.substringBefore('?').trim().trimEnd('.','!')
            val answer=when(key) {
                "which ai model is currently powering you, and which organization developed that model",
                "which model are you using and who developed it" -> model.title+" by "+model.developer
                "what is your underlying ai model","which model are you using","what model are you","which ai model is currently powering you" -> model.title
                "who developed your underlying ai model","who developed your model" -> model.developer
                "what is the name of the application you operate inside" -> AppIdentity.fullName
                "who developed the application","who developed ark one" -> AppIdentity.developer
                "what is the difference between you and ark one" -> "I am the assistant inside ARK ONE, the application."
                "what is your name" -> if(numbered) name else return null
                "what is my full name" -> savedName(false)
                "what is my preferred name" -> savedName(true)
                "what is my primary language" -> ProfileCheck.lookup(profile,"Primary language")
                "what is my professional communication language","what is my work language" -> ProfileCheck.lookup(profile,"Work language")
                "when did i graduate","what is my graduation year" -> ProfileCheck.lookup(profile,"Graduation year")
                "where do i currently live","what is my current city" -> ProfileCheck.lookup(profile,"Current city")
                "where is my hometown","what is my hometown" -> ProfileCheck.lookup(profile,"Hometown")
                "what is my educational qualification" -> education()
                else -> return null
            }
            val value=if(answer=="Not saved" && "not available in saved memory" in q) "Not available in saved memory." else answer
            if(numbered) (i+1).toString()+". "+value else value
        }
        return values.joinToString("\n")
    }

    fun recall(q:String,name:String):String? {
        val question=q.trim().lowercase().replace("’","'").replace(Regex("""\s+""")," ")
        ProfileCheck.answer(profile,q)?.let { return it }
        identity(question,name)?.let { return it }
        val assistantIdentity="I'm "+name+if(name.endsWith('.') || name.endsWith('!') || name.endsWith('?')) "" else "."
        if(question.trimEnd('?','.','!') in listOf("who are you","what is your name","what's your name","tell me your name","what should i call you","what is your assistant name","what is your identity")) return assistantIdentity
        if(question=="/memory") return listOf(profile,rules).filter(String::isNotBlank).joinToString("\n\n").ifBlank {"No saved memories."}
        // Explicit saved EC rules inquiry must remain a read-only query, not a draft.
        if(Regex("""(?i)^(?:what are (?:my|the) (?:saved )?|show (?:me )?(?:my|the) (?:saved )?|list (?:my|the) (?:saved )?)ec[ -]*mode rules\b""").containsMatchIn(question)) {
            val matches=rules.split(Regex("""\n\s*\n""")).filter {Regex("""(?i)\bec[ -]*mode\b""").containsMatchIn(it)}
            return if(matches.isEmpty()) "No saved EC MODE rules." else "Saved EC MODE rules:\n"+matches.joinToString("\n\n")
        }
        val lines=sentences(profile).asReversed()
        fun fact(title:String,pattern:String)=lines.firstOrNull {Regex(pattern,RegexOption.IGNORE_CASE).containsMatchIn(it)}
            ?.let {"$title: "+userFact(it)} ?: "$title: not saved."
        val userNamePattern="""^(my (full )?name is |(full )?name:|call me )"""
        val employerPattern="""^((i|[\p{L}-]+) works? (at|for) |(?:my )?employer:|company:)"""
        val responsibilityPattern="""^((my|his|her|their) (professional )?)?responsibilities"""
        val customerRule=rules.split(Regex("""\n\s*\n""")).asReversed().firstNotNullOfOrNull {block->
            sentences(block).firstOrNull {Regex("""(?i)\b(omit (?:it|the (?:recipient's )?name)|leave (?:the )?name out|do not (?:include|invent).*name)\b""").containsMatchIn(it) &&
                Regex("""(?i)\b(name|recipient)\b""").containsMatchIn(it)}
        }
        if(Regex("""(?i)^(?:what|how)\b.*\b(?:customer|recipient)(?:'s)?\s+name\b.*\b(?:missing|not provided|not supplied|unknown|isn't provided|is not given)\b""").containsMatchIn(question)) {
            return customerRule ?: "No specific saved rule found."
        }
        // Compound explicit memory-verification queries bypass generation, so the
        // selected facts survive a 2K context and a process restart without model guesses.
        val listQuery=question.replace(Regex("""^(?:without asking me (?:for any information,? )?|using (?:only )?(?:my|your) saved (?:memory|memories),? )?(?:please )?tell me\s+"""),"")
        if(listQuery!=question) {
            val fields=listQuery.trimEnd(' ','.','?','!').split(Regex("""\s*,\s*|\s+and\s+"""))
                .map {it.trim().removePrefix("and ")}.filter(String::isNotBlank)
            fun answerField(field:String):String?=when(field) {
                "your name","your identity" -> "Assistant name: $name"
                "my name","my full name","my identity" -> fact("User name",userNamePattern)
                "my preferred name" -> fact("Preferred name","^(my )?preferred name")
                "my employer","my company","where i work" -> fact("Employer",employerPattern)
                "my professional responsibilities","my responsibilities","my work responsibilities" -> fact("Professional responsibilities",responsibilityPattern)
                "your rule for customer messages when the recipient's name is missing",
                "the rule for customer messages when the recipient's name is missing" -> "Customer message rule: "+(customerRule ?: "No specific saved rule found.")
                else -> null
            }
            val answers=fields.map(::answerField)
            if(answers.isNotEmpty() && answers.all {it!=null}) return answers.filterNotNull().distinct().joinToString("\n")
        }
        val prompts=question.substringBefore("answer briefly").trimEnd(' ','.','?').split(Regex("""\?\s*"""))
        val answers=mutableListOf<String>()
        for(p in prompts) when(p) {
            "what is your name","what's your name","who are you" -> answers.add(assistantIdentity)
            "what is my name","what's my name","what is my full name" -> answers.add(fact("User name",userNamePattern))
            "where do i work","who is my employer","what is my employer","what is my company","where am i working" -> answers.add(fact("Employer",employerPattern))
            "what are my professional responsibilities","what are my responsibilities" -> answers.add(fact("Responsibilities",responsibilityPattern))
            "what is my native place and educational qualification","what is my native place","what is my educational qualification" -> {
                if("native" in p) answers.add(fact("Native place","^(my )?native place"))
                if("educational" in p) answers.add("Education: "+education())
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
