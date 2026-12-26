package dev.arkcon.llm
fun main(){
    val bad="Psrindapathie: ഈ തെ തന "+"ൻ ".repeat(15)
    check(ReplyGuard.looping(bad))
    check(ReplyGuard.invalid("hello",bad))
    check(ReplyGuard.invalid("intrduce your self","මැපියායක, දැක්ක දැක්කාය.".repeat(3)))
    check(ReplyGuard.invalid("let's training begins","මම්පුර්, දැක්කාය."))
    check(ReplyGuard.invalid("hello","..."))
    check(!ReplyGuard.invalid("Hello","Hi, how can I help?"))
    check(!ReplyGuard.invalid("Reply in Malayalam","സുഖമാണോ?"))
    check(!ReplyGuard.invalid("സുഖമാണോ","സുഖമാണ്"))
    check(!ReplyGuard.invalid("hello","നമസ്കാരം","Malayalam"))
    check(!ReplyGuard.invalid("Translate to Sinhala","ආයුබෝවන්"))
    check(!ReplyGuard.invalid("Order","10 10 10 10 10 10 10"))
    println("Reply guard checks passed")
}
