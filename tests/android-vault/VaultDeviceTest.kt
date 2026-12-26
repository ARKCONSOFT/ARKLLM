package dev.arkcon.llm

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.os.Process
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator

/**
 * Disposable self-targeted test app. Never accesses dev.arkcon.llm or its keys.
 * This exercises the actual Android Vault source, real SQLiteOpenHelper and Android
 * Keystore (not a mock). Run on an isolated emulator or test device.
 */
class VaultDeviceTest:Instrumentation() {
    private lateinit var ctx:Context
    private var mode="all"
    private val phrase="ARK-PRIVATE-VAULT-TEST-1479e93"
    private val rows=listOf(
        LegacyTurn(11,"legacy",phrase+" Malayalam മലയാളം","first reply","ONE.",0),
        LegacyTurn(12,"thread-B","second","second reply","Example",1234567),
        LegacyTurn(13,"legacy","third","third reply","ONE.",1234569),
        LegacyTurn(14,"thread-B","fourth","fourth reply","Example",1234570)
    )
    override fun onCreate(arguments:Bundle?) {
        super.onCreate(arguments)
        mode=arguments?.getString("mode") ?: "all"
        start()
    }
    override fun onStart() {
        ctx=targetContext.applicationContext
        val result=Bundle()
        try {
            check(ctx.packageName=="dev.arkcon.llm.vaulttest") {"Not the disposable test package."}
            when(mode) {
                "all" -> {fresh();legacy(true);legacy(false);encryptedV2();rollback()}
                "interrupt" -> {interruptProcess()}
                "recover" -> {recoverAfterInterruptedProcess()}
                else -> error("Unknown test mode")
            }
            result.putString("stream","\nPASS: Android Vault tests ($mode)\n")
            finish(Activity.RESULT_OK,result)
        } catch(t:Throwable) {
            result.putString("stream","\nFAIL: "+t.stackTraceToString()+"\n")
            finish(Activity.RESULT_CANCELED,result)
        }
    }
    private fun reset() {
        check(ctx.packageName=="dev.arkcon.llm.vaulttest")
        Vault.shared(ctx).close()
        ctx.deleteDatabase("chat.db")
        check(!ctx.getDatabasePath("chat.db").exists())
        check(ctx.getSharedPreferences("voice",Context.MODE_PRIVATE).edit().clear().commit())
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        if(store.containsAlias("ark-v2")) store.deleteEntry("ark-v2")
    }
    private fun inspectClean(expectedVersion:Int=2) {
        val dbFile=ctx.getDatabasePath("chat.db")
        SQLiteDatabase.openDatabase(dbFile.path,null,SQLiteDatabase.OPEN_READONLY).use {db->
            check(db.version==expectedVersion)
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='turns'",null).use {check(!it.moveToFirst())}
            db.rawQuery("SELECT 1 FROM vault_cleanup WHERE id=1",null).use {check(!it.moveToFirst())}
        }
        dbFile.parentFile!!.listFiles().orEmpty().filter {it.name.startsWith("chat.db")}.forEach {
            check(!it.readBytes().toString(Charsets.ISO_8859_1).contains(phrase)) {"Plaintext marker found in "+it.name}
        }
    }
    private fun fresh() {
        reset()
        val history=CompatibleHistory(ctx)
        history.select("fresh-thread")
        val turn=Turn(phrase,"fresh answer","ONE.")
        history.save(turn)
        check(history.recent()==listOf(turn))
        Vault.shared(ctx).close()
        check(CompatibleHistory(ctx).recent()==listOf(turn))
        Vault.shared(ctx).close()
        inspectClean()
    }
    private fun fixture(rich:Boolean):List<LegacyTurn> {
        reset()
        val sample=if(rich) rows else rows.take(2).map {it.copy(thread="legacy",personality="",updatedAt=0)}
        ctx.openOrCreateDatabase("chat.db",Context.MODE_PRIVATE,null).use {db->
            if(rich) {
                db.execSQL("CREATE TABLE turns(id INTEGER PRIMARY KEY,q TEXT,a TEXT,thread TEXT NOT NULL DEFAULT 'legacy',personality TEXT NOT NULL DEFAULT '',updated_at INTEGER NOT NULL DEFAULT 0)")
                for(row in sample) db.execSQL("INSERT INTO turns(id,q,a,thread,personality,updated_at) VALUES(?,?,?,?,?,?)",
                    arrayOf<Any>(row.id,row.question,row.answer,row.thread,row.personality,row.updatedAt))
            } else {
                db.execSQL("CREATE TABLE turns(id INTEGER PRIMARY KEY,q TEXT,a TEXT)")
                for(row in sample) db.execSQL("INSERT INTO turns(id,q,a) VALUES(?,?,?)",arrayOf<Any>(row.id,row.question,row.answer))
            }
            db.version=1
        }
        if(rich) check(ctx.getSharedPreferences("voice",Context.MODE_PRIVATE).edit().putString("thread","thread-B").commit())
        check(ctx.getDatabasePath("chat.db").readBytes().toString(Charsets.ISO_8859_1).contains(phrase))
        return sample
    }
    private fun legacy(rich:Boolean) {
        val expected=fixture(rich)
        Vault(ctx).use {v->
            val book=v.read()
            check(originalRows(book)==expected)
            check(book.current==if(rich) "thread-B" else "legacy")
        }
        inspectClean()
        Vault(ctx).use {v->check(originalRows(v.read())==expected)}
    }
    private fun encryptedV2() {
        reset()
        val json="""{"prefs":{"profile":"old profile","rules":"old rule","notes":["old note"]},"chats":[{"id":"old","title":"Old","pin":true,"time":123,"rows":[{"question":"$phrase","answer":"old answer","personality":"Example"}]}],"current":"old"}"""
        val key=KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("ark-v2",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
        }.generateKey()
        // Produce the v5.0.0/v2 payload format independently of the new helper.
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.ENCRYPT_MODE,key)}
        val sealed=cipher.iv+cipher.doFinal(json.toByteArray())
        ctx.openOrCreateDatabase("chat.db",Context.MODE_PRIVATE,null).use {db->
            db.execSQL("CREATE TABLE vault(n INTEGER PRIMARY KEY, payload BLOB NOT NULL)")
            db.execSQL("INSERT INTO vault VALUES(?,?)",arrayOf(0,sealed))
            db.version=2
        }
        Vault(ctx).use {v->
            val book=v.read()
            check(book.current=="old" && book.chats.single().pin && book.chats.single().time==123L)
            check(book.prefs.profile=="old profile" && book.prefs.notes==listOf("old note"))
            check(book.chats.single().rows.single()==Turn(phrase,"old answer","Example"))
        }
        inspectClean()
        // An unavailable key is a failure, not a reason to create a replacement
        // or overwrite the old encrypted payload.
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        store.deleteEntry("ark-v2")
        check(runCatching {Vault(ctx).use {it.read()}}.isFailure)
        check(!KeyStore.getInstance("AndroidKeyStore").apply {load(null)}.containsAlias("ark-v2"))
        SQLiteDatabase.openDatabase(ctx.getDatabasePath("chat.db").path,null,SQLiteDatabase.OPEN_READONLY).use {db->
            db.rawQuery("SELECT payload FROM vault ORDER BY n",null).use {c->
                check(c.moveToFirst() && c.getBlob(0).contentEquals(sealed) && !c.moveToNext())
            }
        }
    }
    private fun assertOriginal() {
        SQLiteDatabase.openDatabase(ctx.getDatabasePath("chat.db").path,null,SQLiteDatabase.OPEN_READWRITE).use {db->
            check(db.version==1)
            val actual=db.rawQuery(legacySelect(setOf("id","thread","q","a","personality","updated_at")),null).use {c->
                buildList {while(c.moveToNext()) add(LegacyTurn(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5)))}
            }
            check(actual==rows)
            db.rawQuery("SELECT name FROM sqlite_master WHERE name='vault'",null).use {check(!it.moveToFirst())}
        }
    }
    private fun rollback() {
        fixture(true)
        Vault(ctx).use {v->
            SQLiteDatabase.openDatabase(ctx.getDatabasePath("chat.db"),vaultOpenParams()).use {db->
                v.onConfigure(db)
                db.beginTransaction()
                try {
                    v.onUpgrade(db,1,2)
                    db.version=2
                    // Deliberately do not mark this transaction successful.
                } finally {db.endTransaction()}
            }
        }
        assertOriginal()
        Vault(ctx).use {v->check(originalRows(v.read())==rows)}
        inspectClean()
    }
    private fun interruptProcess() {
        fixture(true)
        val v=Vault(ctx)
        val db=SQLiteDatabase.openDatabase(ctx.getDatabasePath("chat.db"),vaultOpenParams())
        v.onConfigure(db)
        db.beginTransaction()
        v.onUpgrade(db,1,2)
        db.version=2
        // Kill the disposable instrumentation process after verified DROP but
        // before COMMIT, without closing the DB. SQLite must recover on reopen.
        Process.killProcess(Process.myPid())
        error("Expected disposable test process to terminate")
    }
    private fun recoverAfterInterruptedProcess() {
        assertOriginal()
        Vault(ctx).use {v->check(originalRows(v.read())==rows && v.read().current=="thread-B")}
        inspectClean()
    }
}
