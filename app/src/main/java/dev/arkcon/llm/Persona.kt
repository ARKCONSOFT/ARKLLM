package dev.arkcon.llm

import android.content.Context

data class Persona(val name:String="ONE.", val traits:String="Thoughtful and practical",
                   val level:Int=1, val tone:String="Friendly and professional") {
    companion object {
        val levels=listOf("Quick","Balanced","Advanced","Deep thinking")
        fun activeSlot(ctx:Context)=ctx.getSharedPreferences("persona",0).getInt("activeSlot",0).coerceIn(0,1)
        fun select(ctx:Context,slot:Int) {ctx.getSharedPreferences("persona",0).edit().putInt("activeSlot",slot.coerceIn(0,1)).apply()}
        fun read(ctx:Context,slot:Int=activeSlot(ctx)):Persona {
            val p=ctx.getSharedPreferences(if(slot==0) "persona" else "persona2",0)
            val d=Persona()
            return Persona(p.getString("name",null)?.trim()?.ifBlank { d.name } ?: d.name,
                p.getString("traits",d.traits).orEmpty(),p.getInt("level",1).coerceIn(levels.indices),
                p.getString("tone",d.tone).orEmpty())
        }
    }
    fun save(ctx:Context,slot:Int=activeSlot(ctx)) {
        ctx.getSharedPreferences(if(slot==0) "persona" else "persona2",0).edit().putString("name",name).putString("traits",traits)
            .putInt("level",level).putString("tone",tone).apply()
    }
    fun instruction(base:String,budget:Int):String {
        val depth=listOf("Be brief.","Be clear and direct.","Explain important details.",
            "Check assumptions and calculations. Summarize the reasons for your answer.")[level]
        val identity="You are $name, the AI assistant in ${AppIdentity.fullName}, developed by ${AppIdentity.developer}."
        var text=if(identity.toByteArray().size<=budget) identity else "You are $name, the assistant in ARK ONE."
        if(("$text $base").toByteArray().size<=budget) text+=" $base"
        for(part in listOf(depth,"Tone: $tone.","Traits: $traits.")) {
            if(part=="Tone: ." || part=="Traits: .") continue
            if(("$text $part").toByteArray().size<=budget) text+=" $part"
        }
        return text
    }
    fun greeting(i:Int,hour:Int):String {
        val time=when(hour){in 5..11->"morning";in 12..16->"afternoon";else->"evening"}
        return listOf("Good $time. What’s on your mind?", "What would you like to work on today?",
            "Hi, I’m $name. Where shall we start?", "What can I help you figure out?",
            "Have a question or something you’d like to draft?", "What’s first on your list today?")[i%6]
    }
}

