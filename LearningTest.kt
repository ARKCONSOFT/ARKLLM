package dev.arkcon.llm
fun main(){
    val q="Mr Giri nut and washer price increased cannot match your price. You can purchase from another supplier and take bolts from me. EC mode"
    val result=checkNotNull(Drafting.template(q))
    check(result.startsWith("Hi Mr Giri,") && result.contains("supply the bolts") && !result.contains("Subject"))
    check(Drafting.template(q.replace("Giri","Ravi"))!!.startsWith("Hi Mr Ravi,"))
    check(Drafting.template(q+" AED 140")==null)
    check(Drafting.template("Email "+q)==null)
    check(Drafting.scope("Email customer about 3 bolts. EC mode")=="Email")
    check(Drafting.scope("EC Mode please rewrite")=="WhatsApp")
    check(Drafting.scope("How much is 2+2?")=="General")
    val lesson=Lesson(q,"Private quote AED 16","Keep it friendly","WhatsApp")
    check(Learning.decode("[]")==emptyList<Lesson>())
    check(Learning.decode(com.google.gson.Gson().toJson(listOf(lesson)))==listOf(lesson))
    for(bad in listOf("[{","null","[null]","{}", """[{"request":null}]""", """[{},{"rule":null}]""")) {
        check(Learning.decode(bad)==null)
    }
    val list=listOf(lesson)
    check(Drafting.exact(q,list)==lesson.correction)
    check(Drafting.exact(q.replace("Giri","Ravi"),list)==null)
    check(Drafting.exact(q,emptyList())==null)
    val sys=Drafting.instructions("EC mode new request",list,"","base","",1000)
    check("Keep it friendly" in sys && "Giri" !in sys && "AED" !in sys)
    check("friendly" !in Drafting.instructions("email",list,"","base","",1000))
    check(Drafting.instructions(q,list,"","base","",120).toByteArray().size<=120)
    check(Drafting.clean("Subject: Sample\n\nHi Mr Giri")=="Hi Mr Giri")
    val data=com.google.gson.Gson().toJson(list)
    check(com.google.gson.Gson().fromJson(data,Array<Lesson>::class.java).single()==lesson)
    println("15 drafting, exact correction, scope, isolation and storage checks passed")
}
