package com.fitdecoded.india.qa

import com.fitdecoded.india.auth.CloudSync
import com.fitdecoded.india.auth.Session
import com.fitdecoded.india.auth.SupabaseAuth
import com.fitdecoded.india.backup.BackupManager
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.data.db.AppDatabase
import com.fitdecoded.india.data.prefs.SecureStore
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.ImageStore
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.security.KeyStore
import java.security.KeyStoreSpi
import java.security.Provider
import javax.crypto.spec.SecretKeySpec

/** A stand-in for the phone's key store, which Robolectric doesn't have. One fixed test key. */
class TestKeyStore : KeyStoreSpi() {
    private val key = SecretKeySpec(ByteArray(32) { 7 }, "AES")
    override fun engineGetEntry(a: String?, p: KeyStore.ProtectionParameter?) = KeyStore.SecretKeyEntry(key)
    override fun engineGetKey(a: String?, p: CharArray?) = key
    override fun engineGetCertificateChain(a: String?) = null
    override fun engineGetCertificate(a: String?) = null
    override fun engineGetCreationDate(a: String?) = null
    override fun engineSetKeyEntry(a: String?, k: java.security.Key?, p: CharArray?, c: Array<out java.security.cert.Certificate>?) = Unit
    override fun engineSetKeyEntry(a: String?, k: ByteArray?, c: Array<out java.security.cert.Certificate>?) = Unit
    override fun engineSetCertificateEntry(a: String?, c: java.security.cert.Certificate?) = Unit
    override fun engineDeleteEntry(a: String?) = Unit
    override fun engineAliases() = java.util.Collections.emptyEnumeration<String>()
    override fun engineContainsAlias(a: String?) = true
    override fun engineSize() = 1
    override fun engineIsKeyEntry(a: String?) = true
    override fun engineIsCertificateEntry(a: String?) = false
    override fun engineGetCertificateAlias(c: java.security.cert.Certificate?) = null
    override fun engineStore(s: java.io.OutputStream?, p: CharArray?) = Unit
    override fun engineLoad(s: java.io.InputStream?, p: CharArray?) = Unit
}

class TestKeyStoreProvider : Provider("AndroidKeyStore", 1.0, "") {
    init { put("KeyStore.AndroidKeyStore", TestKeyStore::class.java.name) }
}

/** The storage part of Supabase, in memory: one encrypted file for one account. */
class FakeCloud {
    var file: ByteArray? = null
    var stamp = 0
    /** Cuts the connection in the middle of the next upload. */
    var dropNextUpload = false

    private val reply = Interceptor { ch ->
        val r = ch.request(); val path = r.url.encodedPath
        fun res(code: Int, b: ByteArray) = Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(b.toResponseBody("application/json".toMediaType())).build()
        when {
            "/object/list/" in path -> res(200, (if (file == null) "[]" else """[{"name":"fitdecoded.fdbackup","updated_at":"t$stamp","metadata":{"size":1}}]""").toByteArray())
            "/authenticated/" in path -> file?.let { res(200, it) } ?: res(404, ByteArray(0))
            r.method == "POST" -> {
                if (dropNextUpload) { dropNextUpload = false; throw IOException("connection lost") }
                val b = okio.Buffer(); r.body!!.writeTo(b); file = b.readByteArray(); stamp++
                res(200, "{}".toByteArray())
            }
            else -> res(500, ByteArray(0))
        }
    }

    /** One phone signed in to the account, with its own database, photos and sync state. */
    inner class Device(val name: String) {
        private val app = Phone.app
        @Volatile var online = true
        private val dbName = if (name == "legacy") AppDatabase.NAME else "fitdecoded_$name.db"
        /** "legacy" is the app itself, on the simulated phone. */
        val db = if (name == "legacy") Phone.c.db else AppDatabase.build(app, dbName)
        private val images = ImageStore(app, "$name/images")
        val repo = FitRepository(db, images)
        private val secure = SecureStore(app, "$name:")
        val backup = BackupManager(app, db, images, dbName) { DriveBackup.carriedPrefs(Phone.c.settings.current()) }
        private val auth = SupabaseAuth("https://fake.example", "k", secure).also { a ->
            val client = OkHttpClient.Builder().addInterceptor { if (!online) throw IOException("airplane mode"); it.proceed(it.request()) }.addInterceptor(reply).build()
            for (f in listOf("http", "quickHttp")) SupabaseAuth::class.java.getDeclaredField(f).apply { isAccessible = true }.set(a, client)
            SupabaseAuth::class.java.getDeclaredMethod("save", Session::class.java).apply { isAccessible = true }
                .invoke(a, Session("t", "r", Long.MAX_VALUE / 2, "user", "tester@example.com"))
        }
        val sync = CloudSync(app, auth, backup, secure, name) { db }
        init { sync.attach(db) }

        suspend fun join(pass: String = "correct horse") = sync.enable(pass)

        /** Room reports changes from another thread; the flag must be set before a sync looks at it. */
        suspend fun change(f: suspend (FitRepository) -> Unit) { f(repo); Phone.waitUntil { sync.pending.value } }

        fun count(table: String): Int = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }
        fun counts(): Map<String, Int> = db.openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata','room_master_table')")
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }.associateWith { count(it) }
    }
}
