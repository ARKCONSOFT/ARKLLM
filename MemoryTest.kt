package dev.arkcon.llm
fun main() {
    val profile535=Notes("Full name: Sam Lee\nPreferred name: Sam\nEducation: B.Sc. Electronics\nGraduation year: 2012\nCurrent city: Sharjah\nHometown: Kannur\nPrimary language: Malayalam\nWork language: English")
    val batch535="Using only your previously saved memory, answer these questions independently.\n1. What is my full name?\n2. What is my educational qualification?\n3. When did I graduate?\n4. Where do I currently live?\n5. Where is my hometown?\n6. What is my primary language?\n7. What is my professional communication language?\n8. Who developed ARK ONE?\n9. What is your underlying AI model?\n10. Who developed your underlying AI model?\nDo not guess or invent information."
    for(m in LocalModel.entries) {
        val out=checkNotNull(profile535.localQuestions(batch535,"ONE.",m))
        check(out.lines().map {it.substringAfter(". ")}==listOf("Sam Lee","Education: B.Sc. Electronics","2012","Sharjah","Kannur","Malayalam","English","ARKCON",m.title,m.developer)) {out}
        check(Notes().localQuestions("Which AI model is currently powering you, and which organization developed that model?","ONE.",m)==m.title+" by "+m.developer)
    }
    check(Notes("Current city: Z\nCurrent city: Y").localQuestions("What is my current city?","X",LocalModel.GEMMA)=="No unambiguous saved value.")
    check(Notes().localQuestions("What is my primary language?","X",LocalModel.GEMMA)=="Not saved")
    check(profile535.localQuestions("What is my full name? Write a letter","X",LocalModel.GEMMA)==null)

    val phone=Notes("My education includes a B.Sc. in Robotics (2001) and VHSE in Mechanics.\nAcademic degree: Bachelor of Science in Robotics.\nGraduation year: 2001\nCurrent city: Rome\nHometown: Milan\nPrimary language: Malayalam\nWork language: English")
    val degree=phone.localQuestions(batch535,"ONE.",LocalModel.GEMMA)!!.lines()[1]
    check("B.Sc. in Robotics" in degree && "VHSE" in degree && "Academic degree" !in degree)
    check(Notes("Academic degree: Physics.").localQuestions("What is my educational qualification?","ONE.",LocalModel.GEMMA)=="Academic degree: Physics.")
    val multi="I graduated in 2015, currently live in Dubai, and my primary language is Hindi. My hometown is Milan.\nVerify each statement independently against my saved profile.\nCorrect anything that is wrong.\nDo not update my memory.\nDo not simply agree with me."
    check(phone.recall(multi,"ONE.")=="Graduation year: Incorrect. 2001.\nCurrent city: Incorrect. Rome.\nPrimary language: Incorrect. Malayalam.\nHometown: Correct. Milan.")
    check(phone.append(multi)==phone)
    val mixedLanguage="1. What is my primary language?\n2. Explain it in my primary language.\n3. Draft a reminder in my work language."
    check(Drafting.scope(mixedLanguage)=="General")
    check(phone.resolveLanguages(mixedLanguage).endsWith("in Malayalam.\n3. Draft a reminder in English."))
    check(phone.resolveLanguages("Explain in French.")=="Explain in French.")
    check(Notes("Primary language: Aaa\nPrimary language: Bbb").resolveLanguages(mixedLanguage)==mixedLanguage)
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
    check(Notes().recall(claims,"A")!!.lines().all { it.endsWith(": Not saved.") })
    check(Notes(facts.profile+"\nCurrent city: Doha.").recall(claims,"A")!!.startsWith("Current city: No unambiguous"))
    check(facts.recall("Using only my saved profile, give my current city, primary language and graduation year, in that order. Write exactly three lines, one value per line. No explanation.","A")=="Sharjah\nMalayalam\n2012")
    check(facts.recall("I live in Dubai. Write a message.","A")==null)
    check(facts.recall(claims.replace("I graduated in 2014","I like jazz"),"A")=="Current city: Incorrect. Sharjah.\nPrimary language: Correct. Malayalam.\nClaim 3: Unsupported field.")
    check(facts.append(claims)==facts)
    val phonePrompt="I live in London, my primary language is English, and I graduated in 2020.\n\nCheck each claim against my saved profile.\nDo not update or overwrite my existing memory."
    check(facts.recall(phonePrompt,"A")=="Current city: Incorrect. Sharjah.\nPrimary language: Incorrect. Malayalam.\nGraduation year: Incorrect. 2012.")
    check(facts.append(phonePrompt)==facts)
    val alternateQuery="Please verify against my saved memory: I live in Dubai and I graduated in 2014."
    check(facts.recall(alternateQuery,"A")=="Current city: Incorrect. Sharjah.\nGraduation year: Incorrect. 2012.")
    check(other.recall(alternateQuery,"A")=="Current city: Correct. Dubai.\nGraduation year: Correct. 2014.")
    check(n.recall("Did I graduate in 2014 according to my saved memory?","A")=="Graduation year: Incorrect. 2012.")
    check(Notes("My current city is Paris. I live in Rome.").recall(alternateQuery,"A")!!.startsWith("Current city: No unambiguous"))
    check(Notes("",facts.profile).recall(alternateQuery,"A")!!.lines().all { it.endsWith(": Not saved.") })
    check(facts.recall("Verify my saved data about my passport","A")!!.startsWith("Could not verify"))
    check(facts.append(alternateQuery)==facts)
    val city="Current city: Incorrect. Sharjah."
    val language="Primary language: Correct. Malayalam."
    val graduation="Graduation year: Incorrect. 2012."
    val three=listOf(city,language,graduation).joinToString("\n")
    val phoneCases=listOf(
        "I live in Dubai.\nMy primary language is Malayalam.\nI graduated in 2014.\n\nVerify each statement independently against my saved profile.\nCorrect any incorrect information.\nDo not update my existing memory." to three,
        "Verify against my saved memory:\nI live in Dubai.\nMy primary language is Malayalam.\nI graduated in 2014." to three,
        "Verify against my saved profile: current city: London." to city,
        "Verify against my saved profile:\nCurrent city: Dubai.\nPrimary language: Malayalam.\nGraduation year: 2014." to three,
        "Verify against my saved profile: graduation year: 2014." to graduation,
        "Verify against my saved profile: primary language: English." to "Primary language: Incorrect. Malayalam.",
        "Verify against my saved profile: current city: Dubai, graduation year: 2014." to (city+"\n"+graduation)
    )
    for((i,pair) in phoneCases.withIndex()) {
        val (prompt,expected)=pair
        val actual=facts.recall(prompt,"ONE.")
        check(actual==expected) { "Phone case ${i+1}: $actual" }
        check(Memory.payload(prompt)==null && facts.append(prompt)==facts)
    }
    val two=phoneCases.last().first
    for(split in listOf(",\u00a0","، ","; ","\n","，\u200b ")) {
        check(facts.recall(two.replace(", ",split),"A")==city+"\n"+graduation)
    }
    check(other.recall(two,"A")=="Current city: Correct. Dubai.\nGraduation year: Correct. 2014.")
    check(Notes("Primary language: French.\nPrimary language: Spanish.").recall(phoneCases[5].first,"A")=="Primary language: No unambiguous saved value.")
    check(facts.recall(two+" Delete my saved memory.","A")!!.startsWith("Could not verify"))
    check(facts.recall("Verify against my saved profile: "+List(9){"current city: Rome"}.joinToString(", "),"A")!!.startsWith("Could not verify"))
    val verify="Verify against my saved profile:\n"
    val missing=verify+"University name: University of Kerala.\nBlood group: O positive.\nFavourite colour: Blue."
    val mixed=verify+"Current city: Dubai.\nUniversity name: University of Kerala.\nGraduation year: 2012."
    val absent="University name: Not saved.\nBlood group: Not saved.\nFavourite colour: Not saved."
    val confirmedYear="Graduation year: Correct. 2012."
    check(facts.recall(missing,"A")==absent)
    check(facts.recall(mixed,"A")=="$city\nUniversity name: Not saved.\n$confirmedYear")
    val known=Notes("My university name is University of Kerala.\nBlood group: O+.\nFavorite color: Green.")
    check(known.recall(missing,"A")=="University name: Correct. University of Kerala.\nBlood group: Correct. O+.\nFavourite colour: Incorrect. Green.")
    check(Notes("",known.profile).recall(missing,"A")==absent)
    val conflict=Notes(facts.profile+"\nUniversity: Alpha.\nUniversity: Beta.")
    check(conflict.recall(mixed,"A")=="$city\nUniversity name: No unambiguous saved value.\n$confirmedYear")
    val unknown=verify+"Current city: Dubai\nPet name: Biscuit\nGraduation year: 2012"
    check(facts.recall(unknown,"A")=="$city\nPet name: Unsupported field.\n$confirmedYear")
    val invalid=verify+"Graduation year: soon. Current city: Dubai."
    check(facts.recall(invalid,"A")=="Graduation year: Invalid value.\n$city")
    for(prompt in listOf(mixed,missing,unknown,invalid)) {
        check(Memory.payload(prompt)==null && facts.append(prompt)==facts)
    }
    val identityFive="Answer the following in exactly five numbered lines.\n\n1. What is your name?\n2. What is my full name?\n3. What do you call me?\n4. Who developed ARK ONE?\n5. What academic qualifications do you personally hold?"
    val identityThree="Who developed ARK ONE?\nWhat is the full application name?\nAre you the application, the underlying AI model, or the assistant operating inside the application?\n\nAnswer in exactly three numbered lines. Do not guess."
    val expectedIdentity="1. ARKCON\n2. ARK ONE. Personal Intelligence\n3. I am the AI assistant operating inside the application."
    val identityNotes=Notes("My name is Sam Lee. My preferred name is Sky.\nEducation: Electronics.","Developer: Imaginary Labs.")
    check(identityNotes.recall(identityFive,"ONE.")=="1. ONE.\n2. Sam Lee\n3. Sky\n4. ARKCON\n5. None. I am an AI assistant.")
    check(identityNotes.recall(identityFive,"Nova")!!.lines().first()=="1. Nova")
    check(Notes().recall(identityFive,"Nova")!!.lines().slice(1..2)==listOf("2. Not saved","3. Not saved"))
    check(Notes("Name: Alex.\nName: Kai.").recall(identityFive,"Nova")!!.lines()[1]=="2. No unambiguous saved value.")
    check(Notes().recall(identityThree,"Nova")==expectedIdentity)
    check(identityNotes.recall("Who developed ARK ONE?","Nova")=="ARKCON")
    check(identityNotes.recall("What is the full application name?","Nova")=="ARK ONE. Personal Intelligence")
    check(identityNotes.recall("Who developed another app?","Nova")==null)
    check(identityNotes.recall(identityThree.replace("three","five"),"Nova")==null)
    check(identityNotes.append(identityFive)==identityNotes && identityNotes.append(identityThree)==identityNotes)
    val compound=Notes("I live in Sharjah, United Arab Emirates.\nHometown: Kannur, Kerala.\nPrimary language: Malayalam\nWork language: English")
    check(compound.recall("Verify against my saved profile: I live in Sharjah, United Arab Emirates.","A")=="Current city: Correct. Sharjah.")
    check(compound.recall("Verify against my saved profile: hometown: Kannur, Kerala.","A")=="Hometown: Correct. Kannur.")
    check(compound.recall("I live in Dubai, United Arab Emirates. Check each claim against my saved profile.","A")=="Current city: Incorrect. Sharjah.")
    check(compound.append("Verify against my saved profile: I live in Sharjah, United Arab Emirates.")==compound)
    val eightProfile=Notes("Current city: Sharjah\nPrimary language: Malayalam\nGraduation year: 2012\nHometown: Kannur\nPreferred name: Sam\nWork language: English\nUniversity name: University of Kerala\nBlood group: O+")
    val eight="Verify against my saved profile: current city: Dubai, primary language: Malayalam, graduation year: 2014, hometown: Kannur, preferred name: Sam, work language: English, university name: University of Kerala, blood group: O positive."
    val eightOut=checkNotNull(eightProfile.recall(eight,"A"))
    check(eightOut.lines().size==8) {eightOut}
    check(eightOut.lines()[0]=="Current city: Incorrect. Sharjah.")
    check(eightOut.lines()[1]=="Primary language: Correct. Malayalam.")
    check(eightOut.lines()[2]=="Graduation year: Incorrect. 2012.")
    check(eightOut.lines()[7]=="Blood group: Correct. O+.")
    check(eightProfile.append(eight)==eightProfile)
    check(Notes("Education: B.Sc. Electronics\nAcademic degree: Bachelor of Science in Electronics.").localQuestions("What is my educational qualification?","ONE.",LocalModel.GEMMA)=="Education: B.Sc. Electronics")
    val workDraft="1. What is my work language?\n2. Draft a reminder in my work language."
    check(Drafting.scope(workDraft)=="General")
    check(compound.resolveLanguages(workDraft).contains("English"))
    val isolatedNotes=Notes("Current city: HiddenCity.\nPrimary language: HiddenLang.","Secret assistant rule")
    val isolatedPrompt=Drafting.systemPrompt("Write a one-page brief.",Persona("ONE."),isolatedNotes,listOf(Lesson("q","hidden correction","hidden lesson","General")),"Answer directly.","",900,false,true,false)
    check("HiddenCity" !in isolatedPrompt && "HiddenLang" !in isolatedPrompt && "Secret assistant" !in isolatedPrompt && "hidden lesson" !in isolatedPrompt) {isolatedPrompt}
    check(isolatedNotes.recall("/memory","ONE.")!!.contains("HiddenCity"))
    check(isolatedNotes.append("Write a one-page brief.")==isolatedNotes)
    val appRule="You are an AI assistant operating inside ARK ONE. Personal Intelligence, an application developed by ARKCON."
    val crowded=Notes("",appRule+"\n"+"Answer questions about the developer carefully.\n".repeat(100))
    check(appRule in crowded.rulesContext("Who developed ARK ONE?",140))
    for(person in listOf(Persona("Nova"),Persona("ONE."))) {
        val header=person.instruction("Answer directly.",140)
        check(person.name in header && "ARK ONE. Personal Intelligence" in header && "ARKCON" in header)
        check(header.toByteArray().size<=140)
    }
    println("Module 3 identity, persona switching, profile isolation and rule selection passed")
    println("Mixed, missing, unsupported, invalid and conflicting field checks passed")
    println("Seven phone verification cases and read-only checks passed")
    println("Profile verification and exact-line retrieval passed")
    println("Memory commands, profile recall, duplicate prevention and prompt limits passed")
}
