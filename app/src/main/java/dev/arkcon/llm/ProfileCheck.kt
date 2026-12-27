package dev.arkcon.llm

/** Read-only comparisons. Neither the claim nor chat history supplies evidence. */
object ProfileCheck {
    private enum class Field(val label:String, val key:String, val claim:String) {
        CITY("Current city","(?:current residential city|current city|city of residence): *|i live in ","i live in |my (?:current )?city is "),
        LANGUAGE("Primary language","(?:my )?primary language(?: is |: *)","my primary language is "),
        YEAR("Graduation year","(?:my )?graduation year(?: is |: *)","i graduated in |my graduation year is "),
        HOME("Hometown","(?:my )?(?:hometown|native place)(?: is |: *)","i am originally from |my hometown is "),
        PREFERRED("Preferred name","(?:my )?preferred name(?: is |: *)","my preferred name is "),
        WORK("Work language","(?:language used at work|professional communication language): *|i use ","my work language is ")
    }
    private val check=Regex("""^(.{1,900})[.?] (?:check|verify|compare) (?:each|these|my|the|all) claims? against (?:my |the )?saved (?:profile|memory|memories)[.]?(?: (?:give one line per claim in the same order[.]|confirm what is correct and correct any mistakes[.]))*$""")
    private val separator=Regex(""" *, *(?:and )?| and (?=i |my |graduation year|current city|primary language|hometown|preferred name|work language)""")
    private val plain=Regex("""[\p{L}][\p{L} '-]{0,64}""")
    private val year=Regex("""[0-9]{4}""")
    private fun valid(field:Field,value:String)=if(field==Field.YEAR) year.matches(value) else plain.matches(value)
    private fun read(profile:String,field:Field):String? {
        val prefix=Regex("^(?:"+field.key+")",RegexOption.IGNORE_CASE)
        val values=mutableListOf<String>()
        for(line in profile.split(Regex("""\n+|[.!?]\s+"""))) {
            val s=line.trim().trimEnd('.')
            val hit=prefix.find(s) ?: continue
            var value=s.substring(hit.value.length).trim()
            if(field==Field.WORK && hit.value.equals("I use ",true)) {
                if(!value.endsWith(" for work",true)) continue
                value=value.dropLast(9)
            }
            if(field==Field.CITY || field==Field.HOME) value=value.substringBefore(',').trim()
            if(valid(field,value)) values.add(value)
        }
        return values.distinctBy { it.lowercase() }.singleOrNull()
    }
    private val listing=Regex("""^using only my saved profile, give my (.+?), in that order[.] write exactly (three|four) lines, one value per line[.] no explanation[.]?$""")
    fun answer(profile:String,q:String):String? {
        if(q.length>1320) return null
        val list=listing.matchEntire(q)
        if(list!=null) {
            val fields=list.groupValues[1].split(separator).map { key->
                Field.entries.firstOrNull { it.label.equals(key.removePrefix("my "),true) } ?: return null
            }
            if(fields.size!=(if(list.groupValues[2]=="three") 3 else 4)) return null
            return fields.joinToString("\n") { read(profile,it) ?: "Not saved" }
        }
        if(!q.contains("saved")) return null
        val body=check.matchEntire(q)?.groupValues?.get(1) ?: return null
        val claims=body.split(separator)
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