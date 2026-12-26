package dev.arkcon.llm

object ReplyPolicy {
    fun allowed(pkg:String, group:Boolean, summary:Boolean, text:String) =
        pkg in setOf("com.whatsapp","com.whatsapp.w4b") && !group && !summary && text.isNotBlank()
    fun fallback(busy:Boolean) = if(busy)
        "Thanks for your message. I'm busy right now and will get back to you when I'm available."
        else "Thanks for your message. Let me check and get back to you."
    fun guarded(message:String) = Regex("""(?i)\b(price|rate|stock|delivery|deliver|paid|payment|balance|invoice|credit|amount|quote|available|availability|order|aed|otp|password|code)\b|\d""").containsMatchIn(message)
    fun valid(text:String)=text.isNotBlank() && text.length<=500 && text.trim().split(Regex("""\s+""")).size<=40
}

