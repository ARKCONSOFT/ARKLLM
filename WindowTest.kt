package dev.arkcon.llm
fun main() {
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
