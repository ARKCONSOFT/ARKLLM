package dev.arkcon.llm

import android.content.*
import android.database.sqlite.*
import android.security.keystore.*
import com.google.gson.Gson
import java.security.KeyStore
import java.util.UUID
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

data class Turn(val question:String="",val answer:String="",val personality:String?="")
data class ChatSummary(val id:String,val title:String,val preview:String,val time:Long=0L)
fun chatLine(text:String?)=text.orEmpty().trim().replace(Regex("\\s+")," ").take(160)

data class ThreadLog(val id:String=UUID.randomUUID().toString(),var title:String="",var pin:Boolean=false,
    var time:Long=System.currentTimeMillis(),var rows:List<Turn> = emptyList())
data class Options(var profile:String="",var rules:String="",var mail:String="",var whatsapp:String="",
    var notes:MutableList<String> = mutableListOf(),var custom:MutableMap<String,String> = linkedMapOf(),
    var mode:String="General",var temp:Double=.7,var k:Int=40,var p:Double=.9,var context:Int=4096,
    var output:Int=768,var backend:String="Auto",var font:Int=17,var saver:Boolean=false,
    var auto:Boolean=false,var speed:Float=1f,var lang:String="English",var ec:Boolean=false,
    var offline:Boolean=false,var selected:String="",var vision:Boolean=false,var stats:Boolean=true)
data class Book(var prefs:Options=Options(),var chats:MutableList<ThreadLog> = mutableListOf(),var current:String="")
class Vault(ctx:Context):SQLiteOpenHelper(ctx,"chat.db",null,2) {
    private val key by lazy {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("ark-v2",null) as? SecretKey) ?: KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("ark-v2",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
        }.generateKey()
    }
    private fun encrypt(data:ByteArray):ByteArray {
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE,key)
        return c.iv+c.doFinal(data)
    }
    private fun decrypt(data:ByteArray):ByteArray {
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,data,0,12))
        return c.doFinal(data,12,data.size-12)
    }
    override fun onConfigure(db:SQLiteDatabase) { db.rawQuery("PRAGMA secure_delete=ON",null).use { it.moveToFirst() } }
    override fun onCreate(db:SQLiteDatabase)=db.execSQL("CREATE TABLE vault(n INTEGER PRIMARY KEY, payload BLOB NOT NULL)")
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int) {
        val list=mutableListOf<Turn>()
        db.rawQuery("SELECT q,a FROM turns ORDER BY id",null).use {
            while(it.moveToNext()) list.add(Turn(it.getString(0),it.getString(1)))
        }
        onCreate(db)
        val book=Book()
        if(list.isNotEmpty()) book.chats.add(ThreadLog(title="Earlier conversations",rows=list))
        write(db,book)
        db.execSQL("DROP TABLE turns")
    }
    fun read():Book {
        val out=java.io.ByteArrayOutputStream()
        readableDatabase.rawQuery("SELECT payload FROM vault ORDER BY n",null).use {
            while(it.moveToNext()) out.write(it.getBlob(0))
        }
        return if(out.size()==0) Book() else Gson().fromJson(String(decrypt(out.toByteArray()),Charsets.UTF_8),Book::class.java)
    }
    private fun write(db:SQLiteDatabase,b:Book) {
        val data=encrypt(Gson().toJson(b).toByteArray())
        db.delete("vault",null,null)
        var i=0
        while(i<data.size) {
            val end=minOf(data.size,i+524288)
            db.execSQL("INSERT INTO vault VALUES(?,?)",arrayOf(i,data.copyOfRange(i,end)))
            i=end
        }
    }
    fun save(b:Book) {
        val db=writableDatabase
        db.beginTransaction()
        try { write(db,b);db.setTransactionSuccessful() } finally { db.endTransaction() }
    }
}

// Only open the v2 store if the device already uses that schema.
// Preserve existing threads, preferences and the v2 active chat selection.
class CompatibleHistory(private val ctx:Context) {
    private val legacy by lazy { History(ctx) }
    private val vault by lazy { Vault(ctx) }
    private val encrypted by lazy {
        val file=ctx.getDatabasePath("chat.db")
        file.exists() && SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY).use { it.version==2 }
    }
    private val prefs by lazy { ctx.getSharedPreferences("voice",Context.MODE_PRIVATE) }
    private fun selected()=prefs.getString("thread",if(encrypted) "" else "legacy").orEmpty()
    @Synchronized fun listChats():List<Pair<String,String>> = if(!encrypted) legacy.listChats()
        else vault.read().chats.sortedByDescending {it.time}.map {it.id to it.title}
    @Synchronized fun summaries():List<ChatSummary> = if(!encrypted) legacy.summaries()
        else vault.read().chats.sortedByDescending {it.time}.map {log->
            val last=log.rows.lastOrNull()
            ChatSummary(log.id,chatLine(log.title.ifBlank {log.rows.firstOrNull()?.question.orEmpty()}),
                chatLine(last?.answer.orEmpty().ifBlank {last?.question.orEmpty()}),log.time)
        }
    private fun read(id:String):List<Turn> = if(!encrypted) legacy.recent(id)
        else vault.read().chats.firstOrNull {it.id==id}?.rows?.takeLast(60).orEmpty()
    @Synchronized fun trainingMessages():List<String> {
        val rows=if(encrypted) vault.read().chats.sortedBy { it.time }.flatMap {it.rows}.takeLast(500).map {it.question}
            else legacy.readableDatabase.rawQuery("SELECT q FROM turns ORDER BY id DESC LIMIT 500",null).use { c ->
                buildList { while(c.moveToNext()) add(c.getString(0).orEmpty()) }.asReversed()
            }
        return rows.filter {Memory.payload(it)!=null}.distinct()
    }
    @Synchronized fun recent()=read(selected())
    @Synchronized fun select(id:String):List<Turn> {
        val rows=read(id)
        prefs.edit().putString("thread",id).apply()
        return rows
    }
    @Synchronized fun save(turn:Turn,previous:Turn?=null) {
        val id=selected()
        if(!encrypted) {if(previous==null) legacy.save(id,turn) else legacy.extend(id,previous,turn);return}
        val book=vault.read()
        val log=book.chats.firstOrNull {it.id==id} ?: ThreadLog(title=turn.question.take(50)).also {book.chats.add(it)}
        if(previous!=null) check(log.rows.lastOrNull()==previous)
        log.rows=if(previous==null) log.rows+turn else log.rows.dropLast(1)+turn
        log.time=System.currentTimeMillis()
        vault.save(book)
        prefs.edit().putString("thread",log.id).apply()
    }
}


