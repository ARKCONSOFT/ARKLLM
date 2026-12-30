package dev.arkcon.llm
fun main() {
    val dark=ArkPalette.forLight(false);val light=ArkPalette.forLight(true)
    check(!dark.light && light.light)
    check(dark.surface==0xFF000000.toInt() && light.surface==0xFFF8F8FA.toInt())
    check(dark.text!=light.text && dark.drawer!=light.drawer)
    check(dark.composer==light.composer && dark.composer==0xFFE2E3E6.toInt())
    check(dark.control==light.control && dark.control==0xFF09090B.toInt())
    check(dark.controlIcon==light.controlIcon && dark.controlIcon==0xFFFFFFFF.toInt())
    check(dark.composerText==light.composerText && dark.composerHint==light.composerHint)
    println("Dark/light theme palettes and shared composer colors passed")
    check(MenuPage.restore("SETTINGS")==MenuPage.SETTINGS)
    check(MenuPage.restore("INVALID")==null && MenuPage.restore(null)==null)
    check(menuBusyReason("Ready",false,false,true)==null)
    check(menuBusyReason("Idle",false,false,true)!=null)
    check(menuBusyReason("Idle",false,false,false)==null)
    check(menuBusyReason("Generating",false,false,false)!=null)
    check(menuBusyReason("Ready",true,false,false)!=null)
    check(menuBusyReason("Ready",false,true,true)!=null)
    println("Menu routes, restore and busy gates passed")
    // Both composer lines use one frame and center-symmetric bounds.
    for(phase in listOf("Checking","Loading","Download","Closing","Generating")) {
        val start=composerGlowFrame(phase,true,0L,true)
        val middle=composerGlowFrame(phase,true,240L,true)
        val end=composerGlowFrame(phase,true,480L,true)
        check(start.animating && middle.animating && end.animating)
        check(start.extent in 0f..0.1f && middle.extent>start.extent && end.extent>=.999f)
        for(frame in listOf(start,middle,end)) {
            check(frame.strength in .58f..1f && frame.halfWidth(400f) in 0f..200f)
            check(kotlin.math.abs((200f-frame.halfWidth(400f))+(200f+frame.halfWidth(400f))-400f)<.001f)
        }
        val reduced=composerGlowFrame(phase,true,0,true)
        check(composerGlowFrame(phase,true,0,false).let {!it.animating && it.extent==1f && it.strength==1f && it.rgb==reduced.rgb})
    }
    check(composerGlowFrame("Loading",false,0,false).rgb==0xF5A623)
    check(composerGlowFrame("Generating",true,0,false).rgb==0x4285FF)
    check(composerGlowFrame("Generating",false,0,false).rgb==0x29D17D)
    check(composerGlowFrame("Retry",false,0,true).let {it.rgb==0xFF3333 && !it.animating})
    check(composerGlowFrame("Ready",false,0,true).let {it.rgb==0x666666 && !it.animating && !it.glowing})
    println("Dual composer CFD: status palette, center-out reveal, symmetric extent, pulse and reduced motion passed")
    val person=Persona("Mira","Careful",2,"Warm")
    check(person.instruction(SYSTEM,512).contains("Mira"))
    check(person.instruction(SYSTEM,512).contains("Careful"))
    check(person.instruction(SYSTEM,512).contains("Warm"))
    check(person.instruction(SYSTEM,120).toByteArray().size<=120)
    check((0..5).map {person.greeting(it,18)}.distinct().size==6)
    check(person.greeting(0,8).contains("morning"))
    check(Persona.levels.indices.map {person.copy(level=it).instruction(SYSTEM,512)}.distinct().size==4)
    println("Personality, greeting rotation and prompt budget passed")
    check(replyLimit(4096,250,false)==2048)
    check(replyLimit(2048,1440,false)==512)
    check(replyLimit(4096,250,true)==512)
    val cut="മലയാളം ".repeat(160)+"അവർ ഉപയോഗിക്കുന്ന ഏറ്റവും പുതിയ"
    check(probablyCut(cut,500,512))
    check(!probablyCut(cut+".",500,512))
    check(!probablyCut(cut,10,512))
    check(appendReply(cut,"സാങ്കേതികവിദ്യ.")==cut+" സാങ്കേതികവിദ്യ.")
    check(appendReply(cut,"അവർ ഉപയോഗിക്കുന്ന ഏറ്റവും പുതിയ സാങ്കേതികവിദ്യ.")==cut+" സാങ്കേതികവിദ്യ.")
    check(appendReply(cut,"")==cut)
    val unfinished="**Personality and Characteristics:** I am ONE.\n"+"I will operate independently within these defined"
    check(appendReply(unfinished,"**Personality:** I am a highly analytical intelligence.")==unfinished)
    check(appendReply(unfinished,"boundaries.")==unfinished+" boundaries.")
    check(appendReply(unfinished,unfinished+" boundaries.")==unfinished+" boundaries.")
    check(probablyCut("Please review the remaining items in this order",128,128))
    check(!probablyCut("Everything is complete.”",128,128))
    val request536="""Explain artificial intelligence to a complete beginner in approximately 800 words.

Cover these six sections in order:
1. What is artificial intelligence?
2. How does AI learn?
3. What are neural networks?
4. What is a large language model?
5. What are the limitations of AI?
6. What is the future of AI?

Use simple English, practical examples and maintain your usual personality throughout. Finish with a short conclusion. Do not repeat any section."""
    val partial536="1. What is artificial intelligence?\n\nMachines learn.\n\n2. How does AI learn?\n\n"+"Examples can be emails already marked as \""
    check(request536 in continuation(request536,partial536))
    check(probablyCut(partial536,384,384))
    val repeated536="The journey from raw data to intelligent action involves sophisticated algorithms, primarily machine learning."
    check(appendReply(repeated536+" Our next step is","testing. "+repeated536)==repeated536+" Our next step is")
    val plan536=checkNotNull(SectionPlan.parse(request536))
    check(plan536.titles.size==7 && plan536.titles.last()=="Conclusion")
    var assembled536=""
    for((i,title) in plan536.titles.withIndex()) {
        val p=plan536.prompt(request536,i,false)
        check(request536 in p && p.toByteArray().size<=1320)
        val body=plan536.body(i,title+"\nBody for section "+i+". Partial tail")
        check(body=="Body for section "+i+".")
        assembled536=plan536.join(assembled536,i,body)
    }
    check(plan536.titles.all {t->assembled536.lines().count {it==t}==1})
    check(plan536.body(0,"An example.\n2. How does AI learn?\nRepeated.")=="An example.")
    check(plan536.body(1,"This ends with a dangling word from").isBlank())
    check(SectionPlan.parse("1. Hello\n2. Test")==null)
    check(SectionPlan.parse("Sections\n1. One\n3. Three")==null)
    check(probablyCut("A long example that ends in we",380,384))
    check(!probablyCut("The message ends with a quote: \"finished.\"",380,384))
    check(continuation("x".repeat(1320),partial536).contains("x".repeat(1320)))
    val prompt=continuation(cut,cut)
    check(prompt.toByteArray().size<=1320 && '�' !in prompt && "ഏറ്റവും പുതിയ" in prompt)
    check(speechTag(cut,"en-US")=="ml-IN")
    check(speechTag("Hello there","ml-IN")=="en-US")
    check(speechTag("123","ml-IN")=="ml-IN")
    val parts=speechParts(cut)
    check(parts.size>1 && parts.all {it.length<=450} && parts.joinToString(" ")==cut)
    println("Reply limits, Malayalam continuation, speech routing and segmentation passed")
    val engines=listOf("default.tts","secondary.tts")
    check(speechEngineOrder("",engines,engines.first())==listOf(null,engines.last()))
    check(speechEngineOrder(engines.last(),engines,engines.first())==listOf(engines.last()))
    check(speechEngineOrder("uninstalled",engines,null).isEmpty())
    check(speechEngineOrder("",emptyList(),null)==listOf(null))
    check(speechSpeed(90)==0.9f && speechSpeed(100)==1f && speechSpeed(200)==1.5f)
    println("Engine selection, missing engine and speech speed checks passed")
    val fresh=Turn("hello","hi")
    val huge=Turn("q","a".repeat(2000))
    check(window(listOf(huge,fresh),"next")==listOf(fresh))
    check(window(listOf(fresh,huge),"next").isEmpty())
    check(window(listOf(fresh,Turn("cancelled")),"next")==listOf(fresh))
    check(window(listOf(fresh),"മ".repeat(440)).size==1)
    check(window(List(80) {fresh},"next").size<40)
    val gson=com.google.gson.Gson()
    val first=ThreadLog(title="Prior thread",rows=listOf(Turn("hello","reply")))
    val data=Book(prefs=Options(profile="sample",custom=linkedMapOf("a" to "b")),
        chats=mutableListOf(first),current=first.id)
    val restored=gson.fromJson(gson.toJson(data),Book::class.java)
    restored.chats.add(ThreadLog(title="Voice chat",rows=listOf(Turn("സുഖമാണോ","സുഖമാണ്"))))
    val result=gson.fromJson(gson.toJson(restored),Book::class.java)
    check(result.chats.first()==first)
    check(result.current==first.id)
    check(result.prefs==data.prefs)
    check(result.chats.last().rows.single().answer=="സുഖമാണ്")
    println("5 context and 4 history serialization checks passed")
}
