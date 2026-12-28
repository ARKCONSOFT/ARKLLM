package dev.arkcon.llm

/** Read-only comparisons. Neither the claim nor chat history supplies evidence. */
object ProfileCheck {
    private enum class Field(val label:String, val key:String, val claim:String) {
        CITY("Current city","(?:my )?(?:current residential city|current city|city of residence)(?: is |: *)|i (?:currently )?live in ","(?:i (?:currently )?live in |(?:my )?(?:current )?city(?: is |: *)|is my (?:current )?city |do i live in )"),
        LANGUAGE("Primary language","(?:my )?primary language(?: is |: *)","(?:my )?primary language(?: is |: *)"),
        YEAR("Graduation year","(?:my )?graduation year(?: is |: *)|i graduated in ","(?:i graduated in |did i graduate in |(?:my )?graduation year(?: is |: *)|is my graduation year )"),
        HOME("Hometown","(?:my )?(?:hometown|native place)(?: is |: *)","i am originally from |my hometown is "),
        PREFERRED("Preferred name","(?:my )?preferred name(?: is |: *)","my preferred name is "),
        WORK("Work language","(?:language used at work|professional communication language): *|i use ","my work language is ")
    }
    private val check=Regex("""^(.{1,900})[.?] (?:check|verify|compare) (?:each|these|my|the|all) claims? against (?:my |the )?saved (?:profile|memory|memories)[.]?(?: (?:give one line per claim in the same order[.]|confirm what is correct and correct any mistakes[.]))*$""")
    private val separator=Regex(""" *[,;.?!] *(?:and )?| and (?=i |my |graduation year|current city|primary language|hometown|preferred name|work language)""")
    private val plain=Regex("""[\p{L}][\p{L} '-]{0,64}""")
    private val year=Regex("""[0-9]{4}""")
    private fun valid(field:Field,value:String)=if(field==Field.YEAR) year.matches(value) else plain.matches(value)
    private fun read(profile:String,field:Field):String? {
        val prefix=Regex("^(?:"+field.key+")",RegexOption.IGNORE_CASE)
        val values=mutableListOf<String>()
        for(line in profile.split(Regex("""\n+|(?<!B\.Sc)[.!?]\s+"""))) {
            val s=line.trim().trimEnd('.')
            if(field==Field.YEAR && s.startsWith("Education:",true)) {
                Regex("""(?i)\b(?:completed|graduated) in (\d{4})$""").find(s)?.let { values.add(it.groupValues[1]) }
            }
            val hit=prefix.find(s) ?: continue
            var value=s.substring(hit.value.length).trim()
            if(field==Field.WORK && hit.value.equals("I use ",true)) {
                if(!value.endsWith(" for work",true)) continue
                value=value.dropLast(9)
            }
            if(field==Field.CITY || field==Field.HOME) value=value.substringBefore(',').trim()
            if(!valid(field,value)) return null
            values.add(value)
        }
        return values.distinctBy { it.lowercase() }.singleOrNull()
    }
    private val listing=Regex("""^using only my saved profile, give my (.+?), in that order[.] write exactly (three|four) lines, one value per line[.] no explanation[.]?$""")
    private val source=Regex("""\b(?:saved|stored|previously saved) (?:profile|memory|memories|data|facts)\b""")
    private val action=Regex("""\b(?:verify|check|compare|confirm|validate|fact-check)\b""")
    private val lead=Regex("""^(?:please )?(?:verify|check|compare|confirm|validate|fact-check)(?: (?:these|my|the) claims?)?(?: (?:against|using|with|from) (?:my |the )?(?:previously )?(?:saved|stored) (?:profile|memory|memories|data|facts))?[:, ]+""")
    private val instructions=Regex("""(?: correct any incorrect information[.])?(?: do not update(?: or overwrite)? my existing memory[.])?$""")
    private val tail=Regex("""[,.?; ]+(?:(?:please )?(?:verify|check|compare|confirm|validate|fact-check)(?: (?:each|these|my|the|all) (?:claims?|statements?)(?: independently)?)? )?(?:against|using|with|from|according to|based on|in) (?:my |the )?(?:previously )?(?:saved|stored) (?:profile|memory|memories|data|facts)[.?! ]*$""")
    fun answer(profile:String,input:String):String? {
        if(!input.contains("saved",true) && !input.contains("stored",true)) return null
        // Preserve line boundaries between labeled claims before whitespace folding.
        val q=input.lowercase().replace("’","'").replace('，',',').replace('،',',').replace('：',':')
            .replace(Regex("""[\u200B\u200E\u200F\uFEFF]"""),"")
            .replace(Regex("""(?<![.:,;?!\s])[ \t]*[\r\n]+\s*(?=(?:my )?(?:current city|primary language|graduation year|preferred name|hometown|work language) *:)"""),", ")
            .replace(Regex("""[\s\p{Z}]+""")," ").trim()
        if(!source.containsMatchIn(q)) return null
        val explicit=action.containsMatchIn(q) || q.startsWith("using only my saved profile, give my ") ||
            (q.startsWith("is my ") || q.startsWith("did i ") || q.startsWith("do i ")) && tail.containsMatchIn(q)
        if(!explicit) return null
        val request=q.replace(instructions,"")
        return compare(profile,request) ?: "Could not verify this request from saved memory. Try: Verify against my saved profile: current city: London."
    }
    private fun compare(profile:String,q:String):String? {
        if(q.length>1320) return null
        val list=listing.matchEntire(q)
        if(list!=null) {
            val fields=list.groupValues[1].split(separator).map { key->
                Field.entries.firstOrNull { it.label.equals(key.removePrefix("my "),true) } ?: return null
            }
            if(fields.size!=(if(list.groupValues[2]=="three") 3 else 4)) return null
            return fields.joinToString("\n") { read(profile,it) ?: "No unambiguous saved value." }
        }
        val body=check.matchEntire(q)?.groupValues?.get(1)
            ?: q.replace(lead,"").replace(tail,"").trimEnd('.','?','!',' ')
        val claims=body.split(separator).map { it.trim() }
        if(claims.size !in 1..8) return null
        val lines=mutableListOf<String>()
        for(claim in claims) {
            val field=Field.entries.firstOrNull { Regex("^(?:"+it.claim+")").containsMatchIn(claim) } ?: return null
            val supplied=claim.replaceFirst(Regex("^(?:"+field.claim+")"),"").trim()
            if(!valid(field,supplied)) return null
            val fact=read(profile,field)
            lines+=when {
                fact==null -> field.label+": No unambiguous saved value."
                fact.equals(supplied,true) -> field.label+": Correct. "+fact+"."
                else -> field.label+": Incorrect. "+fact+"."
            }
        }
        return lines.joinToString("\n")
    }
}