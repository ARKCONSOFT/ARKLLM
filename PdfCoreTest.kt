package dev.arkcon.llm

fun main() {
    check(PdfCore.validate("", "Hello").title=="ARK ONE. Document")
    check(PdfCore.validate("Report", "one\r\ntwo\rthree").body=="one\ntwo\nthree")
    val malayalam="മലയാളം — രേഖ"
    check(PdfCore.validate("Test",malayalam).body==malayalam)
    check(runCatching { PdfCore.validate("Report", "  ") }.isFailure)
    check(runCatching { PdfCore.validate("x".repeat(121),"test") }.isFailure)
    check(runCatching { PdfCore.validate("Title","x".repeat(50001)) }.isFailure)
    check(PdfCore.fileName("A/B:C\\D").none { it in "/:\\" })
    check(PdfCore.fileName("...").endsWith(".pdf"))
    check(PdfCore.pageRanges(listOf(0,11,22,33,44),22)==listOf(0..1,2..3))
    check(PdfCore.pageRanges(listOf(0,10,20,30,40,50),25)==listOf(0..1,2..3,4..4))
    check(PdfCore.pageRanges(listOf(0,10),10)==listOf(0..0))
    check(runCatching {PdfCore.pageRanges(listOf(0,50),20)}.isFailure)
    val heights=(0..125).map {it*14}
    val pages=PdfCore.pageRanges(heights,620)
    check(pages.flatten()==(0 until 125).toList())
    check(pages.all {heights[it.last+1]-heights[it.first]<=620})
    check(builtInPlugins.single().id=="pdf")
    println("15 PDF core checks passed (validation, Unicode, filename, pagination, registry).")
}
