package dev.arkcon.llm
fun main(){
    listOf("Price?","Delivery today","paid","Stock?","AED 100","OTP","18mm").forEach {check(ReplyPolicy.guarded(it))}
    check(!ReplyPolicy.guarded("Good morning"))
    check(ReplyPolicy.valid(ReplyPolicy.fallback(true)))
    check(!ReplyPolicy.valid("word ".repeat(41)))
    check(!ReplyPolicy.valid(""))
    println("Secretary policy tests passed")
}
