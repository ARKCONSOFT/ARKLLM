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
    println("Memory commands, profile recall, duplicate prevention and prompt limits passed")
}
