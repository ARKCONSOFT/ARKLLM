package dev.arkcon.llm
fun main() {
    val intro="This is a permanent memory to keep and follow in all future conversations.\n\n"
    val work=intro+"Sam works at Example Trading. His professional responsibilities include sales and quotations. VAT is 5%."
    val personal=intro+"My full name is Sam Lee. My preferred name is Sam.\nNative place: London.\nEducation: B.Sc. Electronics, completed in 2012."
    val rule=intro+"Be concise. Check all calculations."
    val alternate="Remember the following as my permanent professional profile. Store this information for future conversations. No business action is requested.\n\nI work at Example Trading."
    val n=Notes().append(personal).append(work).append(rule)
    check(n.rules.startsWith("Be concise"))
    check(n.append(work)==n)
    check(n.append(alternate).profile.endsWith("I work at Example Trading."))
    check(Memory.payload("Prepare a quotation with VAT")==null)
    check(Memory.payload("Do you remember this?")==null)
    check(Notes().append("/rule Check totals").rules=="Check totals")
    check(Notes().append("/remember My name is Sam.").profile=="My name is Sam.")
    val query="What is your name? What is my name? Where do I work? What are my professional responsibilities? What is my native place and educational qualification? Answer briefly using only your saved memories. If you don't remember something, say so."
    val result=Notes(n.profile,n.rules).recall(query,"Mira")!!
    for(s in listOf("Mira","Sam Lee","Example Trading","sales","London","Electronics")) check(s in result) {result}
    check("not saved" in Notes().recall(query,"Mira")!!)
    check(n.recall("What is your name?","Nova")=="I'm Nova.")
    check(n.recall("Draft an email","Mira")==null)
    val large=Notes("മലയാളം. ".repeat(400)+n.profile,n.rules)
    for(b in listOf(0,80,200,900,1400)) check(large.context(query,b).toByteArray().size<=b)
    check("Example Trading" in large.context("Where do I work?",160))
    val claims="I live in Dubai, my primary language is Malayalam, and I graduated in 2014. Check each claim against my saved profile. Give one line per claim in the same order. Confirm what is correct and correct any mistakes."
    val facts=Notes("I live in Sharjah, United Arab Emirates.\nCurrent residential city: Sharjah.\nMy primary language is Malayalam. I use English for work.\nGraduation year: 2012.", "I live in Dubai.")
    check(facts.recall(claims,"ONE.")=="Current city: Incorrect. Sharjah.\nPrimary language: Correct. Malayalam.\nGraduation year: Incorrect. 2012.") { facts.recall(claims,"ONE.").toString() }
    val other=Notes("Current city: Dubai.\nPrimary language: French.\nGraduation year: 2014.")
    check(other.recall(claims,"A")=="Current city: Correct. Dubai.\nPrimary language: Incorrect. French.\nGraduation year: Correct. 2014.")
    check(Notes().recall(claims,"A")!!.lines().all { "No unambiguous" in it })
    check(Notes(facts.profile+"\nCurrent city: Doha.").recall(claims,"A")!!.startsWith("Current city: No unambiguous"))
    check(facts.recall("Using only my saved profile, give my current city, primary language and graduation year, in that order. Write exactly three lines, one value per line. No explanation.","A")=="Sharjah\nMalayalam\n2012")
    check(facts.recall("I live in Dubai. Write a message.","A")==null)
    check(facts.recall(claims.replace("I graduated in 2014","I like jazz"),"A")!!.startsWith("Could not verify"))
    check(facts.append(claims)==facts)
    val phonePrompt="I live in London, my primary language is English, and I graduated in 2020.\n\nCheck each claim against my saved profile.\nDo not update or overwrite my existing memory."
    check(facts.recall(phonePrompt,"A")=="Current city: Incorrect. Sharjah.\nPrimary language: Incorrect. Malayalam.\nGraduation year: Incorrect. 2012.")
    check(facts.append(phonePrompt)==facts)
    val alternateQuery="Please verify against my saved memory: I live in Dubai and I graduated in 2014."
    check(facts.recall(alternateQuery,"A")=="Current city: Incorrect. Sharjah.\nGraduation year: Incorrect. 2012.")
    check(other.recall(alternateQuery,"A")=="Current city: Correct. Dubai.\nGraduation year: Correct. 2014.")
    check(n.recall("Did I graduate in 2014 according to my saved memory?","A")=="Graduation year: Incorrect. 2012.")
    check(Notes("My current city is Paris. I live in Rome.").recall(alternateQuery,"A")!!.startsWith("Current city: No unambiguous"))
    check(Notes("",facts.profile).recall(alternateQuery,"A")!!.lines().all { "No unambiguous" in it })
    check(facts.recall("Verify my saved data about my passport","A")!!.startsWith("Could not verify"))
    check(facts.append(alternateQuery)==facts)
    println("Profile verification and exact-line retrieval passed")
    println("Memory commands, profile recall, duplicate prevention and prompt limits passed")
}
