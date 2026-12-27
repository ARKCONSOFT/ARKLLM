package dev.arkcon.llm

fun main() {
    // User-reported ordinary arithmetic must go to the model, not a customer quote.
    val calc="I ordered 30 drums at AED 532 each and received 16 drums. The remaining 14 drums now cost AED 570 each. My remaining advance is AED 7,448. How many full drums can I receive, and how much extra must I pay to receive all 14?"
    check(Sales.draft(calc)==null)
    val direct=Sales.calculate(calc)!!
    check(listOf("Full drums: 13","AED 38.00","AED 7,980.00","AED 532.00").all { it in direct }) {direct}
    check(Sales.calculate(calc.replace("remaining 14 drums","remaining 15 drums"))==null)
    check(Sales.calculate("Calculate (14 × 570) - 7448")=="532")
    check(Sales.calculate("Calculate 7448 / 570")!!.startsWith("13.066"))
    check(Sales.calculate("What is my invoice balance?")==null)
    check(Sales.calculate("Calculate March 2025")==null)
    check(Sales.calculate("What is 2026-12-27?")==null)
    check(Sales.calculate("2026-12-27?")==null)
    check(Sales.draft("What would 5 sheets cost at AED 85 each?")==null)
    check(Sales.draft("Mr A ordered 10 sheets. How many are needed to fill the order?")==null)
    check(Sales.draft("Customer quote unit cost 900, markup unknown")!!.contains("No customer quote"))
    val math=Business.supply("7448".toBigDecimal(),"14".toBigDecimal(),"570".toBigDecimal())
    check(math.count.toInt()==13 && math.credit.toInt()==38 && math.extra.toInt()==532)
    val ecQuery="What are my saved EC MODE rules? Specifically, what should you do when the customer's name is not provided?"
    check(Drafting.scope(ecQuery)=="General")
    check(Drafting.scope("Explain EC mode")== "General")
    check(Drafting.scope("How do I draft a WhatsApp message?")== "General")
    val ec="EC MODE: Inform the customer that 18mm marine plywood is currently out of stock. Commercial plywood is available."
    check(Drafting.scope(ec)=="WhatsApp")
    check(Drafting.scope("Inform the customer the item is available. EC mode")=="WhatsApp")
    check(Drafting.finalizeDraft("Hi [Customer Name], just letting you know that stock is available.", "WhatsApp")=="Just letting you know that stock is available.")
    check(Drafting.finalizeDraft("Dear [Recipient Name],\nWe have stock.", "WhatsApp")=="We have stock.")
    check(Drafting.finalizeDraft("Please pay AED [Amount].", "WhatsApp")==null)
    check(Drafting.finalizeDraft("Hi Mr Ahmed, stock is available.", "WhatsApp")=="Hi Mr Ahmed, stock is available.")
    val n=Notes("This is permanent user memory. My name is Sam Lee. My preferred name is Sam. I am from London.",
        "Your name is ONE. Keep assistant and user identities separate.")
        .append("/remember This is permanent professional memory. Sam works at Example Trading. His responsibilities include sales, purchasing and customer support.")
        .append("/rule When Sam requests EC MODE, output only a professional message. Never use placeholders.")
        .append("/rule In EC MODE, never insert placeholders such as [Customer Name]. If the recipient's name is not provided, omit it.")
    // Recreate the same note object from persisted text (no prior chat turns).
    val restored=Notes(n.profile,n.rules)
    val query="Without asking me for any information, tell me your name, my name, my employer, my professional responsibilities and your rule for customer messages when the recipient's name is missing."
    val answer=restored.recall(query,"ONE.")!!
    for(value in listOf("ONE.","Sam Lee","Example Trading","sales","omit it")) check(value in answer) {answer}
    check("not saved" in Notes().recall(query,"ONE.")!!)
    check("omit it" in restored.recall(ecQuery,"ONE.")!!)
    check("omit it" in restored.recall("What should you do when the customer's name is not provided?","ONE.")!!)
    check(restored.recall("What should I call you?","ONE.")=="I'm ONE.")
    check("Example Trading" in restored.recall("What is my employer?","ONE.")!!)
    check("Example Trading" in restored.recall("Tell me my employer and your name","ONE.")!!)
    val persona=Persona("ONE.","Analytical",2,"Calm and professional")
    val general=Drafting.systemPrompt("What is my employer?",persona,restored,emptyList(),"Answer directly.","",950,true,false,false)
    check("facts about the USER" in general && "Example Trading" in general && "Saved assistant rules" in general) {general}
    for(retry in listOf(false,true)) {
        val sys=Drafting.systemPrompt(ec,persona,restored,emptyList(),"Answer directly.","",1000,true,false,retry)
        check("WhatsApp message" in sys && "Saved assistant rules" in sys && "omit it" in sys) {sys}
        check("Example Trading" !in sys && "Sam Lee" !in sys) {sys}
        check(sys.toByteArray().size<=1000)
    }
    val isolated=Drafting.systemPrompt(ec,persona,restored,emptyList(),"Answer directly.","",1000,false,true,false)
    check("Example Trading" !in isolated && "Saved assistant rules" !in isolated)
    println("v5.1.5 regression checks passed: business routing, EC intent, placeholders, role-aware memory, direct recall, retry rules")
}
