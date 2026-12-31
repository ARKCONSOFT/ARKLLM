package dev.arkcon.llm

import android.content.*
import android.database.sqlite.*
import android.security.keystore.*
import com.google.gson.Gson
import java.security.KeyStore
import java.util.UUID
import javax.crypto.*

data class Turn(val question:String="",val answer:String="",val personality:String?="")
data class ChatSummary(val id:String,val title:String,val preview:String,val time:Long=0L)
fun chatLine(text:String?)=text.orEmpty().trim().replace(Regex("\\s+")," ").take(160)

// Added within the encrypted JSON; old v2 books do not have row metadata.
data class TurnStamp(val rowId:Long?=null,val updatedAt:Long=0L)
data class ThreadLog(val id:String=UUID.randomUUID().toString(),var title:String="",var pin:Boolean=false,
    var time:Long=System.currentTimeMillis(),var rows:List<Turn> = emptyList(),
    var stamps:List<TurnStamp>? = emptyList()) {
    fun stamp(index:Int)=stamps.orEmpty().getOrNull(index) ?: TurnStamp()
}
data class Options(var profile:String="",var rules:String="",var mail:String="",var whatsapp:String="",
    var notes:MutableList<String> = mutableListOf(),var custom:MutableMap<String,String> = linkedMapOf(),
    var mode:String="General",var temp:Double=.7,var k:Int=40,var p:Double=.9,var context:Int=4096,
    var output:Int=768,var backend:String="Auto",var font:Int=17,var saver:Boolean=false,
    var auto:Boolean=false,var speed:Float=1f,var lang:String="English",var ec:Boolean=false,
    var offline:Boolean=false,var selected:String="",var vision:Boolean=false,var stats:Boolean=true)
data class Book(var prefs:Options=Options(),var chats:MutableList<ThreadLog> = mutableListOf(),var current:String="")

// Configure journal and durability through Android's connection-pool API before opening.
internal fun vaultOpenParams()=SQLiteDatabase.OpenParams.Builder()
    .setJournalMode("DELETE").setSynchronousMode("FULL").build()

/** One encrypted store, including on fresh installs. The existing v2 schema and
 * Android Keystore alias remain unchanged, so current encrypted books open as-is. */
class Vault(ctx:Context):SQLiteOpenHelper(ctx.applicationContext,"chat.db",null,2) {
    private val context=ctx.applicationContext
    private fun payloadPresent(db:SQLiteDatabase?=null):Boolean {
        val open=db ?: return runCatching {
            val file=context.getDatabasePath("chat.db")
            file.exists() && SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY).use {inspect->
                inspect.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='vault'",null).use {exists->
                    exists.moveToFirst() && inspect.rawQuery("SELECT 1 FROM vault LIMIT 1",null).use {it.moveToFirst()}
                }
            }
        }.getOrDefault(true)
        return runCatching {
            tableExists(open,"vault") && open.rawQuery("SELECT 1 FROM vault LIMIT 1",null).use {it.moveToFirst()}
        }.getOrDefault(true)
    }
    private fun key(create:Boolean,db:SQLiteDatabase?=null):SecretKey {
        try {
            val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey("ark-v2",null) as? SecretKey)?.let {return it}
            val aliasPresent=store.containsAlias("ark-v2")
            // Never silently generate a different key for an existing encrypted book.
            check(mayCreateHistoryKey(create,aliasPresent,payloadPresent(db))) {
                "Encrypted chat history key is unavailable. Existing data has been kept."
            }
            return KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder("ark-v2",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256).setBlockModes("GCM").setEncryptionPaddings("NoPadding")
                    .setRandomizedEncryptionRequired(true).build())
            }.generateKey()
        } catch(e:Exception) {
            throw IllegalStateException(e.message ?: "Encrypted chat history key is unavailable. Existing data has been kept.",e)
        }
    }
    init {setOpenParams(vaultOpenParams());setWriteAheadLoggingEnabled(false)}
    override fun onConfigure(db:SQLiteDatabase) {
        super.onConfigure(db)
        if(db.isReadOnly) return
        // Checkpoint/close any pre-existing WAL before touching plaintext.
        // A DELETE rollback journal protects atomic migration, then disappears at commit.
        runCatching {
            if(db.isWriteAheadLoggingEnabled) db.disableWriteAheadLogging()
            db.rawQuery("PRAGMA journal_mode=DELETE",null).use {it.moveToFirst()}
            db.rawQuery("PRAGMA secure_delete=ON",null).use {it.moveToFirst()}
        }
        val journal=runCatching {
            db.rawQuery("PRAGMA journal_mode",null).use {if(it.moveToFirst()) it.getString(0) else null}
        }.getOrNull()
        if(journal!=null && !journal.equals("delete",true) && db.version<2) {
            android.util.Log.w("ArkVault","Chat database journal is $journal; legacy history will stay readable if upgrade cannot finish.")
        }
    }
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE vault(n INTEGER PRIMARY KEY, payload BLOB NOT NULL)")
        db.execSQL("CREATE TABLE vault_cleanup(id INTEGER PRIMARY KEY CHECK(id=1))")
    }
    private fun tableExists(db:SQLiteDatabase,name:String)=db.rawQuery(
        "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",arrayOf(name)).use {it.moveToFirst()}

    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int) {
        check(old==1 && new==2 && db.inTransaction()) {"Unsupported chat database upgrade. Existing data has been kept."}
        val columns=db.rawQuery("PRAGMA table_info(turns)",null).use {c->
            buildSet {while(c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name")))}
        }
        val rows=db.rawQuery(legacySelect(columns),null).use {c->
            buildList {
                while(c.moveToNext()) {
                    // Keep every original row. Missing text becomes empty rather than aborting the upgrade.
                    check(!c.isNull(0)) {"Invalid legacy chat row. Migration stopped; original history has been kept."}
                    add(LegacyTurn(c.getLong(0),c.getString(1) ?: "legacy",c.getString(2).orEmpty(),
                        c.getString(3).orEmpty(),c.getString(4).orEmpty(),if(c.isNull(5)) 0L else c.getLong(5)))
                }
            }
        }
        val selection=context.getSharedPreferences("voice",Context.MODE_PRIVATE).getString("thread",null)
        val book=migrateLegacy(rows,selection)
        onCreate(db)
        // SQLiteOpenHelper owns this transaction. Throwing anywhere here rolls back
        // the new table, ciphertext, deletion and schema-version change together.
        verifiedMigration(rows,book,{writeBook(db,it)},{readBook(db)}) {
            db.execSQL("DROP TABLE turns")
            db.execSQL("INSERT INTO vault_cleanup(id) VALUES(1)")
        }
    }

    override fun onOpen(db:SQLiteDatabase) {
        super.onOpen(db)
        if(db.isReadOnly) return
        // Cleanup is best-effort. Encrypted history must remain openable if VACUUM,
        // authentication, or free-space checks fail.
        try {
            if(!tableExists(db,"vault") || !tableExists(db,"vault_cleanup")) {
                if(tableExists(db,"vault")) readBook(db)
                db.beginTransaction()
                try {
                    db.execSQL("CREATE TABLE IF NOT EXISTS vault_cleanup(id INTEGER PRIMARY KEY CHECK(id=1))")
                    if(tableExists(db,"vault")) db.execSQL("INSERT OR IGNORE INTO vault_cleanup(id) VALUES(1)")
                    db.setTransactionSuccessful()
                } finally {db.endTransaction()}
            }
            if(!tableExists(db,"vault_cleanup")) return
            val pending=db.rawQuery("SELECT 1 FROM vault_cleanup WHERE id=1",null).use {it.moveToFirst()}
            if(pending && !db.inTransaction()) {
                val before=readBook(db)
                db.execSQL("VACUUM")
                check(readBook(db)==before) {"Chat verification after cleanup failed."}
                db.delete("vault_cleanup","id=1",null)
            }
        } catch(e:Exception) {
            if(cleanupFailureBlocksOpen()) throw e
            android.util.Log.w("ArkVault","Encrypted history retained; secure cleanup pending.",e)
        }
    }
    private val codec by lazy { Gson() }
    private fun readBook(db:SQLiteDatabase):Book {
        val out=java.io.ByteArrayOutputStream()
        db.rawQuery("SELECT n,payload FROM vault ORDER BY n",null).use {
            while(it.moveToNext()) {
                check(it.getLong(0)==out.size().toLong()) {"Incomplete encrypted chat history."}
                val chunk=it.getBlob(1)
                check(chunk.isNotEmpty()) {"Incomplete encrypted chat history."}
                out.write(chunk)
            }
        }
        if(out.size()==0) return Book()
        val data=VaultCipher.open(out.toByteArray(),key(false,db))
        return sanitizeBook(data.inputStream().reader(Charsets.UTF_8).use { codec.fromJson(it,Book::class.java) })
    }
    fun read():Book=try {
        readBook(writableDatabase)
    } catch(e:Exception) {
        readLegacyFallback() ?: throw e
    }
    private fun readLegacyFallback():Book? {
        val file=context.getDatabasePath("chat.db")
        if(!file.exists()) return null
        return runCatching {
            SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY).use {db->
                val turns=tableExists(db,"turns")
                if(!legacyFallbackAllowed(db.version,turns)) return@use null
                val columns=db.rawQuery("PRAGMA table_info(turns)",null).use {c->
                    buildSet {while(c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name")))}
                }
                val rows=db.rawQuery(legacySelect(columns),null).use {c->
                    buildList {
                        while(c.moveToNext()) {
                            if(c.isNull(0)) continue
                            add(LegacyTurn(c.getLong(0),c.getString(1) ?: "legacy",c.getString(2).orEmpty(),
                                c.getString(3).orEmpty(),c.getString(4).orEmpty(),if(c.isNull(5)) 0L else c.getLong(5)))
                        }
                    }
                }
                val selection=context.getSharedPreferences("voice",Context.MODE_PRIVATE).getString("thread",null)
                migrateLegacy(rows,selection)
            }
        }.getOrNull()
    }
    private fun writeBook(db:SQLiteDatabase,b:Book) {
        val data=VaultCipher.seal(codec.toJson(sanitizeBook(b)).toByteArray(Charsets.UTF_8),key(true,db))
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
        check(db.version>=2 && tableExists(db,"vault")) {"Chat history is still being upgraded. Existing chats have been kept."}
        db.beginTransaction()
        try {writeBook(db,sanitizeBook(b));db.setTransactionSuccessful()} finally {db.endTransaction()}
    }
    companion object {
        // All activity and application history callers share one helper/lock.
        internal val access=Any()
        private var instance:Vault?=null
        internal fun shared(ctx:Context):Vault=synchronized(access) {
            instance ?: Vault(ctx).also {instance=it}
        }
    }
}

/** All conversation operations now go through Vault; no plaintext writer. */
class CompatibleHistory(private val ctx:Context) {
    private val vault by lazy {Vault.shared(ctx)}
    private val prefs by lazy {ctx.getSharedPreferences("voice",Context.MODE_PRIVATE)}
    private fun selected(book:Book)=prefs.getString("thread",null) ?: book.current
    fun listChats():List<Pair<String,String>> = synchronized(Vault.access) {
        vault.read().chats.sortedWith(compareByDescending<ThreadLog> {it.time}.thenByDescending {it.stamp(it.rows.lastIndex).rowId ?: 0})
            .map {it.id to it.title.ifBlank {it.rows.firstOrNull()?.question.orEmpty()}.take(50)}
    }
    fun summaries():List<ChatSummary> = synchronized(Vault.access) {
        vault.read().chats.sortedWith(compareByDescending<ThreadLog> {it.time}.thenByDescending {it.stamp(it.rows.lastIndex).rowId ?: 0}).map {log->
            val last=log.rows.lastOrNull()
            ChatSummary(log.id,chatLine(log.title.ifBlank {log.rows.firstOrNull()?.question.orEmpty()}),
                chatLine(last?.answer.orEmpty().ifBlank {last?.question.orEmpty()}),log.time)
        }
    }
    fun trainingMessages():List<String> = synchronized(Vault.access) {
        trainingQuestions(vault.read()).takeLast(500).filter {Memory.payload(it)!=null}.distinct()
    }
    fun recent():List<Turn> = synchronized(Vault.access) {
        val book=vault.read()
        book.chats.firstOrNull {it.id==selected(book)}?.rows?.takeLast(60).orEmpty()
    }
    fun select(id:String):List<Turn> = synchronized(Vault.access) {
        val book=vault.read()
        check(prefs.edit().putString("thread",id).commit()) {"Could not save selected chat."}
        book.chats.firstOrNull {it.id==id}?.rows?.takeLast(60).orEmpty()
    }
    fun save(turn:Turn,previous:Turn?=null) = synchronized(Vault.access) {
        val book=vault.read()
        val id=selected(book)
        saveTurn(book,id,turn,previous,System.currentTimeMillis())
        vault.save(book)
        // The encrypted Book itself retains the active chat even if this pref write fails.
        if(prefs.getString("thread",null)!=book.current) check(prefs.edit().putString("thread",book.current).commit()) {"Chat saved; could not save selected chat."}
    }
}
