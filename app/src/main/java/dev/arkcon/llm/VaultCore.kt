package dev.arkcon.llm

import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** v2 wire format remains exactly 12-byte IV followed by AES-GCM ciphertext/tag. */
object VaultCipher {
    fun seal(data:ByteArray,key:SecretKey):ByteArray {
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE,key)
        check(c.iv.size==12) {"Unexpected encryption IV size."}
        return c.iv+c.doFinal(data)
    }
    fun open(data:ByteArray,key:SecretKey):ByteArray {
        require(data.size>=28) {"Incomplete encrypted chat history."}
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,data,0,12))
        return c.doFinal(data,12,data.size-12)
    }
}
data class LegacyTurn(val id:Long,val thread:String,val question:String,val answer:String,
                      val personality:String,val updatedAt:Long)

/** Handle the original 3-column v1 schema and later additive v1 schemas. */
fun legacySelect(columns:Set<String>):String {
    require(columns.containsAll(listOf("id","q","a"))) {"Unknown plaintext history format. Existing data has been kept."}
    val thread=if("thread" in columns) "thread" else "'legacy' AS thread"
    val persona=if("personality" in columns) "personality" else "'' AS personality"
    val timestamp=if("updated_at" in columns) "updated_at" else "0 AS updated_at"
    return "SELECT id,$thread,q,a,$persona,$timestamp FROM turns ORDER BY id"
}
fun migrateLegacy(rows:List<LegacyTurn>,selection:String?):Book {
    val ordered=rows.sortedBy {it.id}
    check(ordered.map {it.id}.distinct().size==ordered.size) {"Duplicate legacy chat row IDs."}
    val logs=ordered.groupBy {it.thread}.map { (id,records)->
        ThreadLog(id=id,title=records.first().question,time=records.last().updatedAt,
            rows=records.map {Turn(it.question,it.answer,it.personality)},
            stamps=records.map {TurnStamp(it.id,it.updatedAt)})
    }.toMutableList()
    return Book(chats=logs,current=selection ?: "legacy")
}
fun originalRows(book:Book):List<LegacyTurn> = book.chats.flatMap {log->
    log.rows.mapIndexed {index,turn->
        val stamp=log.stamp(index)
        LegacyTurn(checkNotNull(stamp.rowId),log.id,turn.question,turn.answer,turn.personality.orEmpty(),stamp.updatedAt)
    }
}.sortedBy {it.id}

/** Verification runs before the supplied deletion step; caller owns the DB transaction. */
fun verifiedMigration(rows:List<LegacyTurn>,book:Book,write:(Book)->Unit,read:()->Book,dropSource:()->Unit) {
    write(book)
    val restored=read()
    check(restored==book && originalRows(restored)==rows.sortedBy {it.id}) {"Encrypted chat migration verification failed. Original history has been kept."}
    dropSource()
}
fun saveTurn(book:Book,selected:String,turn:Turn,previous:Turn?,now:Long) {
    val log=book.chats.firstOrNull {it.id==selected}
        ?: ThreadLog(id=selected.ifBlank {UUID.randomUUID().toString()},title=turn.question.take(50),time=now).also {
            check(previous==null) {"Cannot extend missing conversation."}
            book.chats.add(it)
        }
    val oldStamps=log.rows.indices.map(log::stamp)
    if(previous!=null) {
        check(log.rows.lastOrNull()==previous)
        log.rows=log.rows.dropLast(1)+turn
        log.stamps=oldStamps.dropLast(1)+oldStamps.last().copy(updatedAt=now)
    } else {
        val latestId=book.chats.asSequence().flatMap {it.stamps.orEmpty().asSequence()}.mapNotNull {it.rowId}.maxOrNull()?.coerceAtLeast(0L) ?: 0L
        check(latestId<Long.MAX_VALUE) {"Chat history row ID capacity reached."}
        log.rows=log.rows+turn
        log.stamps=oldStamps+TurnStamp(latestId+1,now)
    }
    log.time=now
    book.current=log.id
}

/** Legacy v1 IDs preserve the exact across-thread question order; older v2
 * rows without row stamps stay in their established thread/timestamp order. */
fun trainingQuestions(book:Book):List<String> = book.chats.sortedBy {it.time}.flatMap {log->
    log.rows.mapIndexed {index,turn->log.stamp(index).rowId to turn.question}
}.sortedWith(compareBy<Pair<Long?,String>> {it.first!=null}.thenBy {it.first ?: 0L}).map {it.second}

/** Gson can leave nulls in Kotlin non-null fields of previously stored books. */
fun sanitizeTurn(turn:Turn?)=Turn((turn?.question as String?).orEmpty(),(turn?.answer as String?).orEmpty(),turn?.personality)
@Suppress("SENSELESS_COMPARISON","USELESS_CAST")
fun sanitizeBook(book:Book?):Book {
    val source=book ?: return Book()
    val prefs=(source.prefs as Options?) ?: Options()
    if((prefs.notes as MutableList<String>?)==null) prefs.notes=mutableListOf()
    if((prefs.custom as MutableMap<String,String>?)==null) prefs.custom=linkedMapOf()
    val chats=((source.chats as MutableList<ThreadLog>?) ?: mutableListOf()).mapNotNull {log->
        if((log as ThreadLog?)==null) return@mapNotNull null
        val rows=((log.rows as List<Turn>?) ?: emptyList()).map(::sanitizeTurn)
        val stamps=(log.stamps as List<TurnStamp>?)?.map {(it as TurnStamp?) ?: TurnStamp()}
        ThreadLog(id=((log.id as String?) ?: "").ifBlank {UUID.randomUUID().toString()},title=(log.title as String?) ?: "",
            pin=log.pin,time=log.time,rows=rows,stamps=stamps)
    }.toMutableList()
    return Book(prefs=prefs,chats=chats,current=(source.current as String?) ?: "")
}

/** Cleanup/VACUUM is best-effort. A failure must never block opening retained history. */
fun cleanupFailureBlocksOpen()=false

/** Missing or unusable Keystore material must keep ciphertext; never mint a replacement key. */
fun mayCreateHistoryKey(createRequested:Boolean,aliasPresent:Boolean,encryptedPayloadPresent:Boolean)=
    createRequested && !aliasPresent && !encryptedPayloadPresent

/** v1 plaintext remains readable when encrypted upgrade cannot finish. */
fun legacyFallbackAllowed(schemaVersion:Int,turnsTablePresent:Boolean)=schemaVersion<2 && turnsTablePresent
