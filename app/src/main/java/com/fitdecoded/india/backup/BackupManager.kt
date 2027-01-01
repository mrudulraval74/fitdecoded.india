package com.fitdecoded.india.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.data.db.AppDatabase
import com.fitdecoded.india.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupManifest(
    val app: String = "FitDecoded",
    val appVersion: String,
    val schemaVersion: Int,
    val createdAt: Long,
    val imagesRoot: String,
    val dbSha256: String,
    val imageCount: Int,
)

/** A backup problem with a message that can be shown to the user as it is. */
open class BackupException(message: String) : Exception(message)

/** The password doesn't open this encrypted data (or the data is damaged: encryption can't tell the two apart). */
class WrongPasswordException : BackupException("Wrong password or damaged backup")

/**
 * Backup format: a ZIP with manifest.json, the Room database file and private images.
 * Optional encryption: "FDENC1" + salt(16) + iv(12) + AES-256-GCM(zip), key = PBKDF2-HMAC-SHA256(password, 210k iterations).
 */
class BackupManager(
    private val context: Context, private val db: AppDatabase, private val images: ImageStore, private val databaseName: String = AppDatabase.NAME,
    /** Settings that follow the person (running program, AI meal plan, units…), kept beside the database in every backup. */
    private val carriedPrefs: suspend () -> ByteArray? = { null },
) {
    private val safetyFolder = if (databaseName == AppDatabase.NAME) "safety_legacy" else "safety_${databaseName.removePrefix("fitdecoded_").removeSuffix(".db") }"
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val magic = "FDENC1".toByteArray()

    /** Writes a backup to [target] (a SAF document Uri). Returns the manifest. */
    suspend fun createBackup(target: Uri, password: String?): BackupManifest = withContext(Dispatchers.IO) {
        if (password != null) require(password.length >= 8) { "Password must be at least 8 characters" }
        withTempZip { zip, manifest ->
            // Encrypting needs the whole ZIP in memory once; without a password it's copied straight from the file.
            val sealed = if (password.isNullOrEmpty()) null else encrypt(zip.readBytes(), password)
            context.contentResolver.openOutputStream(target, "w")?.use { out ->
                if (sealed != null) out.write(sealed) else zip.inputStream().use { it.copyTo(out) }
            } ?: throw BackupException("Can't write to the chosen location")
            manifest
        }
    }

    /** Unencrypted backup ZIP in memory (cloud sync encrypts it before upload). */
    suspend fun snapshotBytes(extraEntries: Map<String, ByteArray> = emptyMap()): ByteArray = withContext(Dispatchers.IO) { withTempZip(extraEntries) { zip, _ -> zip.readBytes() } }

    /** Just the database file, consistent (WAL flushed): cheaper than [snapshotBytes] when photos aren't needed. */
    suspend fun dbSnapshotBytes(): ByteArray = withContext(Dispatchers.IO) {
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        context.getDatabasePath(databaseName).readBytes()
    }

    /** Internal safety copy taken automatically before a restore. */
    suspend fun createSafetyBackup(): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, safetyFolder).apply { mkdirs() }
        dir.listFiles()?.sortedBy { it.lastModified() }?.dropLast(2)?.forEach { it.delete() } // keep last 3
        File(dir, "before_restore_${System.currentTimeMillis()}.fdbackup").also { out -> withTempZip { zip, _ -> zip.copyTo(out, overwrite = true) } }
    }

    /**
     * Keeps the cloud copy exactly as downloaded (still encrypted) before this phone's data replaces it, so choosing
     * "Keep this phone's data" can never be the end of the other copy. The last 3 are kept.
     */
    suspend fun saveReplacedCloudCopy(raw: ByteArray): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, safetyFolder + "_cloud").apply { mkdirs() }
        dir.listFiles()?.sortedBy { it.lastModified() }?.dropLast(2)?.forEach { it.delete() }
        File(dir, "cloud_before_replace_${System.currentTimeMillis()}.fdbackup").also { it.writeBytes(raw) }
    }

    /** Builds the backup ZIP in a temporary file, hands it to [use] and deletes it. Kept on disk so photos don't fill the memory. */
    private suspend fun <T> withTempZip(moreEntries: Map<String, ByteArray> = emptyMap(), use: (File, BackupManifest) -> T): T {
        val extraEntries = carriedPrefs()?.let { mapOf(DriveBackup.PREFS_ENTRY to it) }.orEmpty() + moreEntries
        // Flush WAL into the main db file so a single-file copy is consistent.
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val dbFile = context.getDatabasePath(databaseName)
        val dbBytes = dbFile.readBytes()
        val imgFiles = images.rootDir.walkTopDown().filter { it.isFile }.toList()
        val manifest = BackupManifest(
            appVersion = BuildConfig.VERSION_NAME, schemaVersion = db.openHelper.readableDatabase.version,
            createdAt = System.currentTimeMillis(), imagesRoot = images.rootDir.absolutePath,
            dbSha256 = sha256(dbBytes), imageCount = imgFiles.size,
        )
        // Built in a temporary file, not in memory: with many photos an in-memory ZIP plus its copy ran out of memory.
        val tmp = File.createTempFile("snapshot", ".zip", context.cacheDir)
        try {
        ZipOutputStream(java.io.BufferedOutputStream(tmp.outputStream())).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json")); zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("db/${AppDatabase.NAME}")); zip.write(dbBytes); zip.closeEntry()
            imgFiles.forEach { f ->
                zip.putNextEntry(ZipEntry("images/" + f.relativeTo(images.rootDir).invariantSeparatorsPath))
                f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            }
            extraEntries.forEach { (name, bytes) -> zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
        }
        return use(tmp, manifest)
        } finally {
            tmp.delete()
        }
    }

    data class Inspected(val manifest: BackupManifest, val zip: ByteArray)

    /** Reads and validates a backup without changing anything. */
    suspend fun inspect(source: Uri, password: String?): Inspected = withContext(Dispatchers.IO) {
        // Through a file, so its size is known: reading a stream of unknown length takes up to three times its size in memory.
        val tmp = File.createTempFile("restore", ".tmp", context.cacheDir)
        try {
            context.contentResolver.openInputStream(source)?.use { i -> tmp.outputStream().use { i.copyTo(it) } } ?: throw BackupException("Can't open the backup file")
            inspectBytes(tmp.readBytes(), password)
        } finally { tmp.delete() }
    }

    fun isEncrypted(raw: ByteArray) = raw.size > magic.size && raw.copyOfRange(0, magic.size).contentEquals(magic)

    fun inspectBytes(raw: ByteArray, password: String?): Inspected {
        val zip = if (isEncrypted(raw)) {
            if (password.isNullOrEmpty()) throw BackupException("This backup is encrypted. Enter its password.")
            decrypt(raw, password)
        } else raw
        var manifest: BackupManifest? = null
        var dbBytes: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(zip)).use { zin ->
            generateSequence { zin.nextEntry }.forEach { e ->
                if (e.name.contains("..")) throw BackupException("Backup contains an invalid path")
                when {
                    e.name == "manifest.json" -> manifest = runCatching { json.decodeFromString(BackupManifest.serializer(), zin.readBytes().decodeToString()) }.getOrNull()
                    e.name.startsWith("db/") -> dbBytes = zin.readBytes()
                }
            }
        }
        val m = manifest ?: throw BackupException("This isn't a FitDecoded backup (manifest missing)")
        if (m.app != "FitDecoded") throw BackupException("This isn't a FitDecoded backup")
        val d = dbBytes ?: throw BackupException("Backup is missing its database")
        if (sha256(d) != m.dbSha256) throw BackupException("Backup is corrupted (checksum mismatch)")
        val current = db.openHelper.readableDatabase.version
        if (m.schemaVersion > current) throw BackupException("Backup is from a newer app version (schema ${m.schemaVersion}). Update FitDecoded first.")
        return Inspected(m, zip)
    }

    /**
     * Replaces all current data with the backup. Caller must have confirmed with the user and the app
     * must restart afterwards (Room is closed here). Older schemas are migrated by Room on next open.
     */
    suspend fun restore(inspected: Inspected) = withContext(Dispatchers.IO) {
        createSafetyBackup()
        val staging = File(context.cacheDir, "restore_staging").apply { deleteRecursively(); mkdirs() }
        val stagedDb = File(staging, databaseName)
        val stagedImages = File(staging, "images").apply { mkdirs() }
        ZipInputStream(ByteArrayInputStream(inspected.zip)).use { zin ->
            generateSequence { zin.nextEntry }.forEach { e ->
                when {
                    e.name.startsWith("db/") -> stagedDb.outputStream().use { zin.copyTo(it) }
                    e.name.startsWith("images/") && !e.isDirectory -> {
                        val f = File(stagedImages, e.name.removePrefix("images/"))
                        if (!f.canonicalPath.startsWith(stagedImages.canonicalPath)) throw BackupException("Invalid image path in backup")
                        f.parentFile?.mkdirs(); f.outputStream().use { zin.copyTo(it) }
                    }
                }
            }
        }
        // Re-point stored image paths to this device's private folder.
        val newRoot = images.rootDir.absolutePath
        if (inspected.manifest.imagesRoot != newRoot) {
            SQLiteDatabase.openDatabase(stagedDb.path, null, SQLiteDatabase.OPEN_READWRITE).use { s ->
                val old = inspected.manifest.imagesRoot
                IMAGE_COLUMNS.forEach { (t, c) ->
                    s.execSQL("UPDATE $t SET $c = REPLACE($c, ?, ?) WHERE $c IS NOT NULL", arrayOf(old, newRoot))
                }
            }
        }
        db.close()
        val dbFile = context.getDatabasePath(databaseName)
        listOf(dbFile, File(dbFile.path + "-wal"), File(dbFile.path + "-shm")).forEach { it.delete() }
        stagedDb.copyTo(dbFile, overwrite = true)
        images.deleteAll()
        stagedImages.copyRecursively(images.rootDir, overwrite = true)
        staging.deleteRecursively()
    }

    /** The database file inside a backup ZIP. */
    fun dbBytesOf(zip: ByteArray): ByteArray = ZipInputStream(ByteArrayInputStream(zip)).use { zin ->
        generateSequence { zin.nextEntry }.firstOrNull { it.name.startsWith("db/") }?.let { zin.readBytes() }
    } ?: throw BackupException("Backup is missing its database")

    /** This device's private images folder (image paths stored in rows start with it). */
    val imagesRoot: String get() = images.rootDir.absolutePath

    /**
     * Adds the backup's images to this device's images folder without touching existing files
     * (used when merging cloud data in, rather than replacing everything).
     */
    suspend fun addImagesFrom(inspected: Inspected) = withContext(Dispatchers.IO) {
        val root = images.rootDir.apply { mkdirs() }
        ZipInputStream(ByteArrayInputStream(inspected.zip)).use { zin ->
            generateSequence { zin.nextEntry }.forEach { e ->
                if (!e.name.startsWith("images/") || e.isDirectory) return@forEach
                val f = File(root, e.name.removePrefix("images/"))
                if (!f.canonicalPath.startsWith(root.canonicalPath)) throw BackupException("Invalid image path in backup")
                if (f.exists()) return@forEach
                f.parentFile?.mkdirs()
                val tmp = File(f.path + ".part")
                tmp.outputStream().use { zin.copyTo(it) }
                tmp.renameTo(f)
            }
        }
    }

    fun encrypt(plain: ByteArray, password: String) = BackupCrypto.encrypt(plain, password)
    fun decrypt(data: ByteArray, password: String) = BackupCrypto.decrypt(data, password)

    companion object {
        /** Columns that store absolute paths into the private images folder. */
        val IMAGE_COLUMNS = listOf("weight_entries" to "photoPath", "meals" to "photoPath", "progress_photos" to "filePath")
        fun sha256(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
        fun readAll(i: InputStream) = i.readBytes()
    }
}

/** "FDENC1" + salt(16) + iv(12) + AES-256-GCM ciphertext; key = PBKDF2-HMAC-SHA256(password, 210k). */
object BackupCrypto {
    private val magic = "FDENC1".toByteArray()
    fun isEncrypted(data: ByteArray) = data.size >= magic.size && data.copyOfRange(0, magic.size).contentEquals(magic)

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 210_000, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    fun encrypt(plain: ByteArray, password: String): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv)) }
        // One output array: "magic + salt + iv + ciphertext" made two extra full-size copies of the backup.
        val head = magic.size + salt.size + iv.size
        val out = ByteArray(head + c.getOutputSize(plain.size))
        magic.copyInto(out); salt.copyInto(out, magic.size); iv.copyInto(out, magic.size + salt.size)
        val n = c.doFinal(plain, 0, plain.size, out, head)
        return if (head + n == out.size) out else out.copyOf(head + n)
    }

    fun decrypt(data: ByteArray, password: String): ByteArray {
        val o = magic.size
        if (data.size < o + 28) throw BackupException("Backup file is truncated")
        val salt = data.copyOfRange(o, o + 16); val iv = data.copyOfRange(o + 16, o + 28)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv)) }
                .doFinal(data, o + 28, data.size - o - 28) // no full-size copy of the input
        } catch (e: AEADBadTagException) { throw WrongPasswordException() }
    }
}
