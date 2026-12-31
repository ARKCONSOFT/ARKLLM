package dev.arkcon.llm

import com.google.gson.Gson
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

fun main() {
    val phrase="VAULT-UNIQUE-FIXTURE-e3a9 Malayalam മലയാളം"
    val key=SecretKeySpec(ByteArray(32){(it+3).toByte()},"AES")
    val other=SecretKeySpec(ByteArray(32){(it+4).toByte()},"AES")
    val sealed=VaultCipher.seal(phrase.toByteArray(),key)
    check(!sealed.toString(Charsets.ISO_8859_1).contains("VAULT-UNIQUE-FIXTURE-e3a9"))
    check(VaultCipher.open(sealed,key).toString(Charsets.UTF_8)==phrase)
    check(!sealed.contentEquals(VaultCipher.seal(phrase.toByteArray(),key)))
    val altered=sealed.clone().apply {this[lastIndex]=(this[lastIndex].toInt() xor 1).toByte()}
    check(runCatching {VaultCipher.open(altered,key)}.isFailure)
    check(runCatching {VaultCipher.open(sealed,other)}.isFailure)
    check(runCatching {VaultCipher.open(sealed.copyOf(10),key)}.isFailure)
    // Existing v2 wire format: provider-generated IV + GCM ciphertext and tag.
    val oldCipher=Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.ENCRYPT_MODE,key)}
    val oldPayload=oldCipher.iv+oldCipher.doFinal(phrase.toByteArray())
    check(VaultCipher.open(oldPayload,key).toString(Charsets.UTF_8)==phrase)

    check(legacySelect(setOf("id","q","a"))=="SELECT id,'legacy' AS thread,q,a,'' AS personality,0 AS updated_at FROM turns ORDER BY id")
    check(legacySelect(setOf("id","q","a","thread","personality","updated_at"))=="SELECT id,thread,q,a,personality,updated_at FROM turns ORDER BY id")
    check(runCatching {legacySelect(setOf("id","a"))}.isFailure)
    val rows=listOf(
        LegacyTurn(1,"legacy",phrase,"reply","ONE.",0),
        LegacyTurn(2,"chat-b","second","second response","Mira",110),
        LegacyTurn(3,"legacy","third","third response","ONE.",220),
        LegacyTurn(4,"chat-b","fourth","", "Mira",220)
    )
    val book=migrateLegacy(rows,"chat-b")
    check(book.current=="chat-b" && book.chats.map {it.id}==listOf("legacy","chat-b"))
    check(book.chats.first().time==220L && book.chats.first().rows.size==2)
    check(originalRows(book)==rows && trainingQuestions(book)==rows.map {it.question})
    check(migrateLegacy(emptyList(),null).chats.isEmpty())
    val many=(1L..1201L).map { LegacyTurn(it,"thread-"+(it%3),"Q-$it","answer-"+it,"ONE.",it) }
    val manyBook=migrateLegacy(many,"thread-1")
    check(originalRows(manyBook)==many && trainingQuestions(manyBook).size==1201)
    check(runCatching {migrateLegacy(rows+rows.first(),null)}.isFailure)

    val gson=Gson()
    var stored=ByteArray(0)
    var dropped=false
    verifiedMigration(rows,book,{stored=VaultCipher.seal(gson.toJson(it).toByteArray(),key)},
        {gson.fromJson(String(VaultCipher.open(stored,key)),Book::class.java)}) {dropped=true}
    check(dropped)
    val decoded=gson.fromJson(String(VaultCipher.open(stored,key)),Book::class.java)
    check(decoded==book)
    check(!stored.toString(Charsets.ISO_8859_1).contains("VAULT-UNIQUE-FIXTURE-e3a9"))
    for(fail in listOf("write","read","verify")) {
        dropped=false
        val outcome=runCatching {verifiedMigration(rows,book,{
            if(fail=="write") error("simulated interruption during write")
        },{
            if(fail=="read") error("simulated interruption before verification")
            if(fail=="verify") book.copy(chats=mutableListOf()) else book
        }) {dropped=true}}
        check(outcome.isFailure && !dropped) {fail}
    }
    // Old v2 JSON has no stamps. Preserve active chat, pinned flag, preferences, text.
    val v2="""{"prefs":{"profile":"old profile","rules":"old rule","notes":["old note"]},"chats":[{"id":"v2","title":"Old","pin":true,"time":73,"rows":[{"question":"old Q","answer":"old A","personality":"Mira"}]}],"current":"v2"}"""
    val older=gson.fromJson(v2,Book::class.java)
    check(older.current=="v2" && older.chats.single().pin && older.chats.single().time==73L)
    check(older.prefs.profile=="old profile" && older.prefs.notes==listOf("old note"))
    check(older.chats.single().stamp(0)==TurnStamp())
    val previous=older.chats.single().rows.single()
    saveTurn(older,"v2",Turn("old Q","extended","Mira"),previous,88)
    check(older.chats.single().stamp(0)==TurnStamp(null,88))
    saveTurn(older,"new-thread",Turn("new q","new a","ONE."),null,99)
    check(older.current=="new-thread" && older.chats.last().id=="new-thread")
    check(older.prefs.profile=="old profile" && older.chats.first().pin)
    saveTurn(decoded,"legacy",Turn("third","updated third","ONE."),decoded.chats.first().rows.last(),300)
    check(decoded.chats.first().stamps!!.last()==TurnStamp(3,300L))
    saveTurn(decoded,"legacy",Turn("fifth","fifth response","ONE."),null,400)
    check(decoded.chats.first().stamps!!.last()==TurnStamp(5,400L))
    check(decoded.chats[1].rows==book.chats[1].rows)
    val broken=gson.fromJson("""{"prefs":null,"chats":[{"id":null,"title":null,"rows":[{"question":null,"answer":null,"personality":null}]}],"current":null}""",Book::class.java)
    val safe=sanitizeBook(broken)
    check(safe.current=="" && safe.chats.single().rows.single()==Turn("","",null) && safe.prefs.notes.isEmpty())
    check(sanitizeBook(null).chats.isEmpty())
    check(!cleanupFailureBlocksOpen())
    check(mayCreateHistoryKey(true,false,false) && !mayCreateHistoryKey(true,false,true) && !mayCreateHistoryKey(false,false,false) && !mayCreateHistoryKey(true,true,false))
    check(legacyFallbackAllowed(1,true) && !legacyFallbackAllowed(2,true) && !legacyFallbackAllowed(1,false))
    val recovered=migrateLegacy(listOf(LegacyTurn(1,"legacy","","","",0)),null)
    check(originalRows(recovered).single().question=="" && recovered.chats.single().rows.single().answer=="")
    println("Vault core: AES-GCM compatibility, authentication, full migration, verification-before-delete, v2 metadata and continuation passed")
}
