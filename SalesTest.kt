package dev.arkcon.llm
fun main(){
    fun ask(s:String)=checkNotNull(Sales.draft(s)){s}
    fun verify(s:String,vararg expect:String):String {
        val answer=ask(s)
        check(expect.all {it in answer}){answer}
        return answer
    }
    val quote="Mr Ahmed 18mm marine plywood 50 sheets cost 85 AED per sheet add 15% markup and 5% VAT. Make customer quotation WhatsApp EC mode. Do not disclose cost or profit."
    val a=verify(quote,"Hi Mr Ahmed","18mm marine plywood","50 sheets","97.75","4,887.50","244.38","5,131.88")
    check(listOf("cost","markup","profit","85","15%").none {a.contains(it,true)})
    verify(quote.replace("85 AED","100 AED").replace("50 sheets","10 sheets"),"115.00","1,207.50")
    verify(quote.replace("5% VAT","VAT"),"No customer quote")
    verify(quote.replace("50 sheets","0 sheets"),"No customer quote")
    val order="Mr Joseph ordered 150 sheets of 12mm MDF. Already delivered 85 sheets and another 25 sheets today. Draft a WhatsApp message informing him about the delivered quantity and remaining balance. EC mode."
    verify(order,"Hi Mr Joseph","25 sheets of 12mm MDF today","85 sheets delivered earlier","110 of the 150","40 sheets")
    verify(order.replace("85 sheets","130 sheets"),"Please check")
    verify(order.replace("85 sheets","125 sheets"),"complete")
    val pay="Mr Kareem total outstanding AED 12500 received AED 5000 yesterday and AED 2500 today. Draft a polite WhatsApp message confirming received payments and requesting the remaining balance. EC mode."
    verify(pay,"5,000.00 yesterday","2,500.00 today","7,500.00","balance is AED 5,000.00")
    verify(pay.replace("12500","7,500"),"settled in full")
    verify(pay.replace("12500","7,000"),"credit of AED 500.00")
    verify(pay.replace("12500","15,200.50"),"balance is AED 7,700.50")
    verify("Mr Ali total invoices AED 25000 sales return AED 3500 payment received AED 10000. Draft a polite WhatsApp message requesting the remaining outstanding amount. EC mode.","3,500.00","10,000.00","11,500.00")
    val advance="Mr Hassan paid advance AED 7448 for 14 drums of Fevicol SH 50kg at old price AED 532 per drum. New price AED 570 per drum. Explain how many full drums can be supplied within the advance, remaining credit and additional payment required for all 14 drums. Customer friendly WhatsApp EC mode."
    verify(advance,"Fevicol SH 50kg","13 full drums","38.00","additional AED 532.00")
    verify(advance.replace("570","500"),"full order","448.00","No additional")
    verify(advance.replace("7448","7000"),"Please check")
    verify(advance.replace("570","0"),"Please check")
    check(Sales.draft("Mr Sameer still AED 1070 balance pending. EC mode")==null)
    check(Sales.draft("Mr Giri nut and washer price increased cannot match your price. EC mode")==null)
    check(Sales.draft("What is artificial intelligence?")==null)
    check(Business.run(9,listOf("100","50","15")).endsWith("Pending: 35"))
    Sales.examples.values.forEach {check(ask(it).startsWith("Hi Mr"))}
    verify(quote.replace("per sheet","per drum"),"No customer quote")
    verify(advance.replace("per drum","per sheet"),"Please check")
    verify(quote.replace("WhatsApp","Email"),"Subject: Quotation","Dear Mr Ahmed")
    verify("Customer quote unit cost 900, markup unknown","No customer quote")
    println("Sales drafts, confidentiality, partial deliveries, payment allocation and prepaid checks passed")
}
