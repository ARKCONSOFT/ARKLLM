package dev.arkcon.llm
fun main(){
    check(ReplyPolicy.allowed("com.whatsapp",false,false,"hello"))
    check(ReplyPolicy.allowed("com.whatsapp.w4b",false,false,"Hi"))
    check(!ReplyPolicy.allowed("com.whatsapp",true,false,"hello"))
    check(!ReplyPolicy.allowed("com.whatsapp",false,true,"hi"))
    check(!ReplyPolicy.allowed("other",false,false,"hi"))
    check(!ReplyPolicy.allowed("com.whatsapp",false,false," "))
    listOf("Price?","Delivery today","paid","Stock?","AED 100","OTP","18mm").forEach {check(ReplyPolicy.guarded(it))}
    check(!ReplyPolicy.guarded("Good morning"))
    check(ReplyPolicy.valid(ReplyPolicy.fallback(true)))
    check(!ReplyPolicy.valid("word ".repeat(41)))
    check(!ReplyPolicy.valid(""))
    println("Secretary policy tests passed")
}
