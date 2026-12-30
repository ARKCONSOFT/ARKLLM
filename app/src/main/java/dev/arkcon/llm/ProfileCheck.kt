package dev.arkcon.llm

/** Read-only comparisons. Neither the claim nor chat history supplies evidence. */
object ProfileCheck {
    private enum class Field(val label:String, val key:String, val claim:String=key) {
        CITY("Current city","(?:my )?(?:current residential city|current city|city of residence)(?: is |: *)|i (?:currently )?live in ","(?:(?:i )?currently live in |i live in |(?:my )?(?:current )?city(?: is |: *)|is my (?:current )?city |do i live in )"),
        LANGUAGE("Primary language","(?:my )?primary language(?: is |: *)","(?:my )?primary language(?: is |: *)"),
        YEAR("Graduation year","(?:my )?graduation year(?: is |: *)|i graduated in ","(?:i graduated in |did i graduate in |(?:my )?graduation year(?: is |: *)|is my graduation year )"),
        HOME("Hometown","(?:my )?(?:hometown|native place)(?: is |: *)","i am originally from |(?:my )?(?:hometown|native place)(?: is |: *)"),
        PREFERRED("Preferred name","(?:my )?preferred name(?: is |: *)"),
        WORK("Work language","(?:my )?(?:work language|language used at work|professional communication language)(?: is |: *)|i use ","(?:my )?(?:work language|language used at work|professional communication language)(?: is |: *)"),
        UNIVERSITY("University name","(?:my )?university(?: name)?(?: is |: *)"),
        BLOOD("Blood group","(?:my )?blood (?:group|type)(?: is |: *)"),
        COLOUR("Favourite colour","(?:my )?favou?rite colou?r(?: is |: *)")
    }
    private val check=Regex("""^(.{1,900})[.?] (?:check|verify|compare) (?:each|these|my|the|all) claims? against (?:my |the )?saved (?:profile|memory|memories)[.]?(?: (?:give one line per claim in the same order[.]|confirm what is correct and correct any mistakes[.]))*$""")
    private val separator=Regex(""" *[,;.?!] *(?:and )?| and (?=i |my |graduation year|current city|primary language|hometown|preferred name|work language|[a-z][a-z -]{0,39} *:)""")
    private val labeled=Regex("""^(?:my )?([a-z][a-z -]{0,39}?)(?: *:| is )""")
    private val plain=Regex("""[\p{L}][\p{L} '-]{0,64}""")
    private fun claimLike(part:String)=Field.entries.any { Regex("^(?:"+it.claim+")").containsMatchIn(part) } ||
        labeled.containsMatchIn(part) || part.startsWith("i ") || part.startsWith("did i ") ||
        part.startsWith("do i ") || part.startsWith("is my ")
    private fun locationClaim(claim:String)=
        Regex("^(?:"+Field.CITY.claim+")").containsMatchIn(claim) ||
            Regex("^(?:"+Field.HOME.claim+")").containsMatchIn(claim)
    // Keep commas that belong to a city or hometown value inside one claim.
    // Other trailing fragments stay separate so extra instructions still fail closed.
    private fun splitClaims(body:String):List<String> {
        val merged=mutableListOf<String>()
        for(part in body.split(separator).map { it.trim() }.filter { it.isNotEmpty() }) {
            if(merged.isNotEmpty() && !claimLike(part) && locationClaim(merged.last()))
                merged[merged.lastIndex]=merged.last()+", "+part
            else merged+=part
        }
        return merged
    }
    private fun suppliedValue(field:Field,claim:String):String {
        val raw=claim.replaceFirst(Regex("^(?:"+field.claim+")"),"").trim()
        return if(field==Field.CITY || field==Field.HOME) raw.substringBefore(',').trim() else raw
    }
    private val year=Regex("""[0-9]{4}""")
    private val blood=Regex("""(?:ab|a|b|o)(?: ?(?:positive|negative|[+-]))?""")
    private fun canonical(field:Field,value:String):String? {
        val v=value.lowercase()
        return when(field) {
            Field.YEAR -> v.takeIf(year::matches)
            Field.BLOOD -> v.takeIf(blood::matches)?.replace(" ","")?.replace("positive","+")?.replace("negative","-")
            else -> v.takeIf(plain::matches)
        }
    }
    private sealed interface Evidence {
        object Missing:Evidence
        object Ambiguous:Evidence
        data class Known(val value:String):Evidence
    }
    private fun read(profile:String,field:Field):Evidence {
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
            if(value.lowercase() in listOf("not saved","unknown","not provided")) continue
            if(canonical(field,value)==null) return Evidence.Ambiguous
            values.add(value)
        }
        if(values.isEmpty()) return Evidence.Missing
        val unique=values.distinctBy { canonical(field,it) }.singleOrNull() ?: return Evidence.Ambiguous
        return Evidence.Known(unique)
    }
    fun lookup(profile:String,label:String):String {
        val field=Field.entries.first {it.label==label}
        return when(val fact=read(profile,field)) {
            Evidence.Missing -> "Not saved"
            Evidence.Ambiguous -> "No unambiguous saved value."
            is Evidence.Known -> fact.value
        }
    }
    private val listing=Regex("""^using only my saved profile, give my (.+?), in that order[.] write exactly (three|four) lines, one value per line[.] no explanation[.]?$""")
    private val source=Regex("""\b(?:saved|stored|previously saved) (?:profile|memory|memories|data|facts)\b""")
    private val action=Regex("""\b(?:verify|check|compare|confirm|validate|fact-check)\b""")
    private val lead=Regex("""^(?:please )?(?:verify|check|compare|confirm|validate|fact-check)(?: (?:these|my|the) claims?)?(?: (?:against|using|with|from) (?:my |the )?(?:previously )?(?:saved|stored) (?:profile|memory|memories|data|facts))?[:, ]+""")
    private val instructions=Regex("""(?: correct (?:any incorrect information|anything that is wrong)[.])?(?: do not update(?: or overwrite)? my (?:existing )?memory[.])?(?: do not simply agree with me[.])?$""")
    private val tail=Regex("""[,.?; ]+(?:(?:please )?(?:verify|check|compare|confirm|validate|fact-check)(?: (?:each|these|my|the|all) (?:claims?|statements?)(?: independently)?)? )?(?:against|using|with|from|according to|based on|in) (?:my |the )?(?:previously )?(?:saved|stored) (?:profile|memory|memories|data|facts)[.?! ]*$""")
    fun answer(profile:String,input:String):String? {
        if(!input.contains("saved",true) && !input.contains("stored",true)) return null
        // Preserve line boundaries between labeled claims before whitespace folding.
        val q=input.lowercase().replace("’","'").replace('，',',').replace('،',',').replace('：',':')
            .replace(Regex("""[\u200B\u200E\u200F\uFEFF]"""),"")
            .replace(Regex("""(?<![.:,;?!\s])[ \t]*[\r\n]+\s*(?=[a-z][a-z -]{0,39} *:)"""),", ")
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
            return fields.joinToString("\n") { when(val fact=read(profile,it)) {
                Evidence.Missing -> "Not saved"
                Evidence.Ambiguous -> "No unambiguous saved value."
                is Evidence.Known -> fact.value
            } }
        }
        val body=check.matchEntire(q)?.groupValues?.get(1)
            ?: q.replace(lead,"").replace(tail,"").trimEnd('.','?','!',' ')
        val claims=splitClaims(body)
        if(claims.size !in 1..8) return null
        val lines=mutableListOf<String>()
        for(claim in claims) {
            val field=Field.entries.firstOrNull { Regex("^(?:"+it.claim+")").containsMatchIn(claim) }
            if(field==null) {
                // Never evaluate unknown keys or echo their supplied values.
                val label=labeled.find(claim)
                if(label!=null) lines+=label.groupValues[1].replaceFirstChar { it.uppercase() }+": Unsupported field."
                else if(claim.startsWith("i ")) lines+="Claim "+(lines.size+1)+": Unsupported field."
                else return null // Unstructured instructions are outside the verification grammar.
                continue
            }
            val supplied=suppliedValue(field,claim)
            val proposed=canonical(field,supplied)
            if(proposed==null) {
                lines+=field.label+": Invalid value."
                continue
            }
            lines+=field.label+": "+when(val fact=read(profile,field)) {
                Evidence.Missing -> "Not saved."
                Evidence.Ambiguous -> "No unambiguous saved value."
                is Evidence.Known -> {
                    val result=if(canonical(field,fact.value)==proposed) "Correct" else "Incorrect"
                    "$result. "+fact.value+"."
                }
            }
        }
        return lines.joinToString("\n")
    }
}