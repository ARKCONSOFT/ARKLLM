package dev.arkcon.llm

fun main() {
    fun test(i:Int,vararg s:String)=Business.run(i,s.toList())
    check(test(0,"125 × 48")=="6000")
    check(test(0,"(100 + 50) * 5%")=="7.5")
    check(runCatching { test(0,"1/0") }.isFailure)
    check(test(1,"105","5").contains("Excluding VAT: AED 100.00"))
    check(test(2,"100","5").contains("Including VAT: AED 105.00"))
    val c=test(3,"10,096.23","5","5")
    check(c.contains("9615.457142857") && c.contains("Commission (5%): AED 480.772857"))
    val q=test(4,"Plywood","40","125","15","5")
    check(listOf("143.75","5750.00","287.50","6037.50","750.00").all {it in q})
    check(test(5,"12300","7500","850").endsWith("3950.00"))
    check(test(5,"2500\n3750\n1850\n4200","2000\n5000","850").endsWith("4450.00"))
    val d=test(6,"30","532","16","570")
    check(listOf("7448.00","units: 13","38.00","532.00").all {it in d})
    val m=test(7,"UPVC glue 500ml 3 tins\nGI box 3x3\nBolt M12x100mm\nWhite 280ml 12 pcs\nWhite 280ml 36 pcs\nBlack 280ml 24 pcs")
    check(listOf("500ml | 3 | tins","3x3 | Not specified","100mm | Not specified","White 280ml | 48","Black 280ml | 24").all {it in m})
    check(memoryPrompt("","").isEmpty())
    check(window(listOf(Turn("old","answer")),"prompt","a".repeat(1430)).isEmpty())
    println("Business calculations, material parsing and memory checks passed")
}
