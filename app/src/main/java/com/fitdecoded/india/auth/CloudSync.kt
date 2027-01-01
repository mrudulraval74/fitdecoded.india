package com.fitdecoded.india.auth

import android.content.Context
import androidx.room.InvalidationTracker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fitdecoded.india.backup.BackupCrypto
import com.fitdecoded.india.backup.BackupManager
import com.fitdecoded.india.backup.WrongPasswordException
import com.fitdecoded.india.data.db.AppDatabase
import com.fitdecoded.india.data.prefs.SecureStore
import com.fitdecoded.india.container
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit

/** The cloud copy couldn't be merged automatically (the user can still choose a copy by hand). */
open class MergeException(message: String) : Exception(message)

/** The cloud copy was locked with a different sync passphrase than the one saved on this phone. */
class CloudLockedException : MergeException("Your cloud data is locked with a different sync passphrase.")

/**
 * Automatic encrypted cloud sync: the whole dataset is uploaded as one encrypted file, and copies changed on
 * different devices are combined row by row.
 *
 * - Live: any database change marks local data "dirty" and uploads ~5 s later (debounced so a burst of edits
 *   becomes one upload; network only). While the app is open, [live] also checks the cloud every 30 s.
 * - Pending changes upload as soon as the app is left, and a 15-minute background job (Android's minimum)
 *   retries failures and notices updates from other devices while the app is closed.
 * - Data is encrypted on the phone with the user's sync passphrase (AES-256-GCM, PBKDF2) before upload;
 *   the server only ever stores ciphertext in the user's private folder.
 * - If the cloud copy changed on another device, it is merged row by row into this phone's data ([SyncMerge]):
 *   changes from both devices are kept, and the merged result is uploaded. A copy of the last synced database
 *   ("base") is kept on the phone so the merge can tell edits and deletions apart from rows that never existed.
 *   A copy made by an older app version is upgraded first.
 *   Only if the merge can't run is the user asked: for the right passphrase when the cloud copy was locked with
 *   another one ([unlock]), otherwise to choose a copy.
 */
class CloudSync(
    private val context: Context,
    private val auth: SupabaseAuth,
    private val backup: BackupManager,
    private val secure: SecureStore,
    private val storageNamespace: String = "legacy",
    private val database: () -> AppDatabase,
) {
    enum class State { OFF, IDLE, SYNCING, UPDATE_AVAILABLE, CONFLICT, ERROR }
    data class Status(val state: State, val lastSyncAt: Long = 0, val message: String? = null,
        /** The cloud copy needs a different passphrase ([unlock]) before anything can be combined. */
        val needsPassphrase: Boolean = false,
    )

    private val prefs = context.getSharedPreferences(if (storageNamespace == "legacy") "fd_sync" else "fd_sync_$storageNamespace", Context.MODE_PRIVATE)
    private val passphraseKey = if (storageNamespace == "legacy") PASSPHRASE else "${PASSPHRASE}_$storageNamespace"
    private val workName = if (storageNamespace == "legacy") WORK else "${WORK}_$storageNamespace"
    private val periodicWorkName = if (storageNamespace == "legacy") PERIODIC else "${PERIODIC}_$storageNamespace"
    private val dbName = if (storageNamespace == "legacy") AppDatabase.NAME else "fitdecoded_$storageNamespace.db"
    private val lock = Mutex()
    private val _status = MutableStateFlow(Status(if (enabled) State.IDLE else State.OFF, prefs.getLong(LAST_AT, 0)))
    val status: StateFlow<Status> = _status

    val enabled: Boolean get() = prefs.getBoolean(ENABLED, false) && secure.get(passphraseKey) != null && auth.session.value != null
    private var dirty: Boolean
        get() = prefs.getBoolean(DIRTY, false)
        set(v) { prefs.edit().putBoolean(DIRTY, v).apply(); _pending.value = v }
    private val _pending = MutableStateFlow(prefs.getBoolean(DIRTY, false))
    /** True while this phone has changes that haven't reached the cloud yet. */
    val pending: StateFlow<Boolean> = _pending
    private var cloudStamp: String?
        get() = prefs.getString(STAMP, null)
        set(v) { prefs.edit().putString(STAMP, v).apply() }

    /** Watches every table; any write marks data dirty and schedules a debounced upload. */
    fun attach(db: AppDatabase) {
        val tables = db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata','room_master_table')")
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        if (tables.isEmpty()) return
        db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(tables.toTypedArray()) {
            override fun onInvalidated(tables: Set<String>) {
                if (suppressDirty) return
                dirty = true
                if (enabled) schedule()
            }
        })
    }

    @Volatile private var suppressDirty = false

    /** The cloud version this phone's passphrase couldn't open: not downloaded again until it or the passphrase changes. */
    @Volatile private var lockedStamp: String? = null

    fun schedule(delaySeconds: Long = LIVE_DELAY_S) {
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(Data.Builder().putString("storage_namespace", storageNamespace).build())
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, req)
    }

    /** Background safety net: every 15 minutes (Android's minimum) when online. */
    fun schedulePeriodic() {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setInputData(Data.Builder().putString("storage_namespace", storageNamespace).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(periodicWorkName, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** App came to the foreground: make sure the background job exists (the [live] loop does the checking). */
    fun onAppOpened() { if (enabled) schedulePeriodic() }

    /** Runs while the app is on screen: syncs now, then every 30 s. Cancel the calling coroutine to stop. */
    suspend fun live() {
        while (true) {
            if (enabled) syncNow(quiet = true)
            kotlinx.coroutines.delay(LIVE_POLL_MS)
        }
    }

    /** App went to the background: upload pending changes right away instead of waiting. */
    fun onAppLeft() { if (enabled && dirty) schedule(delaySeconds = 0) }

    /** Turns sync on with [passphrase] (stored Keystore-encrypted on this device) and runs a first sync. */
    suspend fun enable(passphrase: String): Status {
        if (passphrase.length < 8) throw AuthException("Sync passphrase must be at least 8 characters")
        secure.put(passphraseKey, passphrase)
        lockedStamp = null
        prefs.edit().putBoolean(ENABLED, true).apply()
        schedulePeriodic()
        return syncNow()
    }

    /**
     * Opens a cloud copy that was locked with a different passphrase: checks [passphrase] against it, uses it for
     * sync on this phone from now on (so other devices still using it keep working) and combines both copies.
     * Nothing changes, here or in the cloud, when it's the wrong one.
     */
    suspend fun unlock(passphrase: String): Status {
        lock.withLock {
            if (!enabled) throw AuthException("Turn on sync first")
            val raw = auth.downloadBackup() ?: throw AuthException("Cloud data not found")
            withContext(Dispatchers.Default) {
                try { if (BackupCrypto.isEncrypted(raw)) BackupCrypto.decrypt(raw, passphrase) } catch (e: WrongPasswordException) {
                    throw AuthException("That passphrase doesn't open your cloud data. Check capitals and spaces, or try an older one.")
                }
            }
            secure.put(passphraseKey, passphrase)
            lockedStamp = null
        }
        return syncNow()
    }

    fun disable() {
        prefs.edit().putBoolean(ENABLED, false).remove(STAMP).apply()
        lockedStamp = null
        clearBase()
        secure.put(passphraseKey, null)
        WorkManager.getInstance(context).cancelUniqueWork(workName)
        WorkManager.getInstance(context).cancelUniqueWork(periodicWorkName)
        _status.value = Status(State.OFF)
    }

    /**
     * Reconciles with the cloud. Uploads local changes; a newer cloud copy is merged into this phone's data
     * (keeping changes from both sides) and the merged result uploaded. If the merge can't run, the newer copy
     * is reported as UPDATE_AVAILABLE (or CONFLICT if both sides changed) for the user to choose.
     */
    suspend fun syncNow(quiet: Boolean = false): Status = lock.withLock {
        if (!enabled) return Status(State.OFF).also { _status.value = it }
        // A quiet check with nothing to upload doesn't flash "Syncing…" every 30 s.
        // Nor does waiting for a passphrase: the box would vanish while the user types in it.
        val waiting = _status.value.takeIf { it.needsPassphrase && lockedStamp != null }
        if (waiting == null && (!quiet || dirty)) _status.value = _status.value.copy(state = State.SYNCING, message = null)
        val result = try {
            val info = auth.cloudInfo()
            if (waiting != null && info != null && info.updatedAt == lockedStamp) return waiting
            val cloudChanged = info != null && info.updatedAt.isNotBlank() && info.updatedAt != cloudStamp
            when (val decision = reconcileDecision(cloudChanged, hasCloudInfo = info != null, isDirty = dirty)) {
                State.UPDATE_AVAILABLE, State.CONFLICT -> {
                    if (quiet && !dirty) _status.value = _status.value.copy(state = State.SYNCING, message = null)
                    try {
                        mergeFromCloud(info!!.updatedAt)
                    } catch (e: CloudLockedException) {
                        lockedStamp = info!!.updatedAt
                        Status(decision, lastAt(), e.message, needsPassphrase = true)
                    } catch (e: MergeException) {
                        val why = "Couldn't combine the data automatically: ${e.message}"
                        if (decision == State.CONFLICT) Status(State.CONFLICT, lastAt(), "This phone and another device both changed data. $why")
                        else Status(State.UPDATE_AVAILABLE, lastAt(), (if (cloudStamp == null) "Your account has data from another device. " else "Newer data from another device is available. ") + why)
                    }
                }
                State.SYNCING -> {
                    upload()
                    Status(State.IDLE, lastAt())
                }
                else -> {
                    prefs.edit().putLong(LAST_AT, System.currentTimeMillis()).apply()
                    Status(State.IDLE, lastAt())
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            waiting ?: Status(State.ERROR, lastAt(), e.message ?: "Sync failed")
        } catch (e: OutOfMemoryError) {
            // Sync runs in the background: running short of memory must never close the app. The half-done
            // merge was rolled back with its transaction, and the next sync tries again.
            Status(State.ERROR, lastAt(), "Not enough free memory to sync right now. Will try again shortly.")
        }
        _status.value = result
        result
    }

    /**
     * Resolves a conflict (or first sync) by keeping this phone's data and overwriting the cloud copy. The cloud copy
     * is saved on this phone first; if that fails, nothing is overwritten.
     */
    suspend fun keepThisPhone(): Status = lock.withLock {
        val before = _status.value
        try {
            val raw = auth.downloadBackup()
            if (raw != null) backup.saveReplacedCloudCopy(raw)
            else if (auth.cloudInfo() != null) throw AuthException("Couldn't save a copy of the cloud data first, so nothing was replaced. Try again.")
            upload(clearDirtyAfter = true, force = true)
            lockedStamp = null
            Status(State.IDLE, lastAt()).also { _status.value = it }
        } catch (e: Exception) {
            _status.value = before // still to be resolved
            throw if (e is AuthException || e is kotlinx.coroutines.CancellationException) e else AuthException(e.message ?: "Couldn't update the cloud copy")
        }
    }

    /**
     * Downloads and validates the cloud copy, replaces local data with it (a safety copy is kept) and
     * returns true. The caller must restart the app afterwards.
     */
    suspend fun applyCloud(passphrase: String? = null): Boolean = lock.withLock {
        val pass = passphrase ?: secure.get(passphraseKey) ?: throw AuthException("Enter your sync passphrase")
        val bytes = auth.downloadBackup() ?: throw AuthException("No cloud data found for this account")
        val inspected = try { backup.inspectBytes(bytes, pass) } catch (e: Exception) { throw AuthException(e.message ?: "Couldn't read cloud data") }
        if (passphrase != null) { secure.put(passphraseKey, passphrase); prefs.edit().putBoolean(ENABLED, true).apply(); schedulePeriodic() }
        val stamp = auth.cloudInfo()?.updatedAt
        suppressDirty = true
        try {
            backup.restore(inspected)
            com.fitdecoded.india.backup.DriveBackup.applyPrefs(context, inspected.zip)
        } finally {
            suppressDirty = false
        }
        // The restored database is now what this phone and the cloud agree on: the base for future merges.
        saveBase(context.getDatabasePath(dbName).readBytes())
        lockedStamp = null
        prefs.edit().putString(STAMP, stamp).putBoolean(DIRTY, false).putLong(LAST_AT, System.currentTimeMillis()).apply()
        true
    }

    private val baseFile get() = File(File(context.filesDir, if (storageNamespace == "legacy") "sync" else "sync_$storageNamespace"), "base.db")

    /** Remembers [dbBytes] as the last state both this phone and the cloud had. */
    private fun saveBase(dbBytes: ByteArray) {
        val f = baseFile
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        tmp.writeBytes(dbBytes)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        prefs.edit().putString(BASE_SHA, BackupManager.sha256(dbBytes)).apply()
    }

    private fun clearBase() { baseFile.delete(); prefs.edit().remove(BASE_SHA).apply() }

    /**
     * Downloads the cloud copy, merges it into this phone's data and uploads the result when the cloud is
     * missing anything from this phone. If the cloud changes again meanwhile, merges that too.
     * Throws [MergeException] when the copies can't be merged automatically.
     */
    private suspend fun mergeFromCloud(stampAtStart: String): Status {
        var stamp = stampAtStart
        repeat(MAX_MERGE_ROUNDS) {
            // The downloaded copy is only held inside downloadAndMerge, so it is freed before the upload below.
            val result = downloadAndMerge()
            if (result.changedCloud) {
                val now = runCatching { auth.cloudInfo()?.updatedAt }.getOrNull()
                if (!now.isNullOrBlank() && now != stamp) { stamp = now; return@repeat } // another device uploaded meanwhile
                upload(force = true)
            } else {
                // The cloud already holds everything: just remember it as the agreed state.
                dirty = false
                cloudStamp = stamp
                saveBase(backup.dbSnapshotBytes())
                prefs.edit().putLong(LAST_AT, System.currentTimeMillis()).apply()
            }
            val msg = when {
                result.keptBoth > 0 -> "Combined data from your other device (${result.keptBoth} entries were added on both and kept)."
                result.fromCloud > 0 -> "Combined data from your other device."
                else -> null
            }
            return Status(State.IDLE, lastAt(), msg)
        }
        throw AuthException("Cloud data kept changing. Will try again shortly.")
    }

    /** Downloads and opens the cloud copy and merges it in. Throws [MergeException] when it can't be merged. */
    private suspend fun downloadAndMerge(): SyncMerge.TablesResult {
        val pass = secure.get(passphraseKey) ?: throw AuthException("Sync passphrase missing")
        val inspected = run {
            val raw = auth.downloadBackup() ?: throw AuthException("Cloud data not found")
            try { backup.inspectBytes(raw, pass) } catch (e: WrongPasswordException) { throw CloudLockedException() } catch (e: Exception) { throw MergeException(e.message ?: "couldn't read the cloud data") }
        }
        return try {
            // Joining the cloud copy for the first time here: the running program and the AI meal plan come along too.
            val joining = cloudStamp == null
            val noPlansHere = joining && database().planDao().planCount() == 0
            mergeInto(inspected).also { r ->
                if (joining) runCatching { com.fitdecoded.india.backup.DriveBackup.applyPrefs(context, inspected.zip, onlyMissing = true, withProgram = noPlansHere) }
                // Reminders that came from the other phone ring here too, without waiting for the next start of the app.
                if (r.changedLocal) runCatching {
                    com.fitdecoded.india.notify.MedReminders.syncAll(context)
                    com.fitdecoded.india.notify.Reminders.ensureScheduled(context, database().habitDao().reminders())
                }
            }
        } catch (e: MergeException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw MergeException(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Merges [inspected] (the cloud copy) into the local database in one transaction. */
    private suspend fun mergeInto(inspected: BackupManager.Inspected): SyncMerge.TablesResult = withContext(Dispatchers.IO) {
        val db = database()
        val localVersion = db.openHelper.readableDatabase.version
        if (inspected.manifest.schemaVersion > localVersion) {
            throw MergeException("the other device has a newer version of FitDecoded. Update the app on this phone.")
        }
        val staging = File(context.cacheDir, "sync_merge").apply { deleteRecursively(); mkdirs() }
        try {
            val schemas = SyncDatabase.schemas { db.openHelper.readableDatabase.query(it) }
            val cloudRoot = inspected.manifest.imagesRoot
            val localRoot = backup.imagesRoot
            val imageCols = BackupManager.IMAGE_COLUMNS.toSet()
            // Image paths in the cloud rows point at the other device's folder: point them at this device's.
            val reroot: ((String, String, Any?) -> Any?)? = if (cloudRoot == localRoot) null else ({ t, c, v ->
                if (v is String && (t to c) in imageCols && v.startsWith(cloudRoot)) localRoot + v.removePrefix(cloudRoot) else v
            })
            fun open(bytes: ByteArray, name: String): SQLiteDatabase {
                val f = File(staging, name).apply { writeBytes(bytes) }
                fun openRaw() = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READWRITE)
                val raw = openRaw()
                if (raw.version >= localVersion) return raw
                raw.close()
                // Written by an older app version: bring this scratch copy up to date with the app's own upgrade steps.
                AppDatabase.build(context, f.path).run { try { openHelper.writableDatabase } finally { close() } }
                return openRaw()
            }
            // The copies stay on disk and are read one table at a time during the merge: reading all three whole
            // databases into memory ran phones with a lot of history out of memory.
            val cloudDb = open(backup.dbBytesOf(inspected.zip), "cloud.db")
            val baseDb = baseFile.takeIf { it.exists() }?.let { f ->
                runCatching { open(f.readBytes(), "base.db") }.getOrNull()?.let { if (it.version == localVersion) it else { it.close(); null } }
            }
            try {
                val cloud = SyncDatabase.source(schemas, { sql -> cloudDb.rawQuery(sql, null) }, reroot)
                val savedBase = baseDb?.let { b -> SyncDatabase.source(schemas, { sql -> b.rawQuery(sql, null) }) }
                // Nothing changed here since the last sync, so this phone's data *is* the last agreed state.
                val localIsBase = savedBase == null && !dirty && cloudStamp != null
                backup.addImagesFrom(inspected) // before rows that point at them
                db.runInTransaction(Callable {
                    val w = db.openHelper.writableDatabase
                    val local = SyncDatabase.source(schemas, { w.query(it) })
                    val r = SyncMerge.mergeTables(schemas, savedBase ?: local.takeIf { localIsBase }, local, cloud)
                    if (r.changedLocal) {
                        w.execSQL("PRAGMA defer_foreign_keys = ON")
                        SyncDatabase.apply(w, r.diffs)
                    }
                    r
                })
            } finally {
                cloudDb.close()
                baseDb?.close()
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    suspend fun hasCloudData(): Boolean = runCatching { auth.cloudInfo() != null }.getOrDefault(false)

    /** Uploads this phone's data. Skipped (unless [force]) when it's byte-for-byte what was last synced. */
    private suspend fun upload(clearDirtyAfter: Boolean = false, force: Boolean = false) {
        val pass = secure.get(passphraseKey) ?: throw AuthException("Sync passphrase missing")
        val prevStamp = cloudStamp
        dirty = false // changes made during the upload re-mark it dirty
        // Check the database alone first: building the full snapshot (with every photo) only to find nothing
        // changed used a lot of memory every 30 seconds.
        if (!force && prevStamp != null) {
            val current = try { backup.dbSnapshotBytes() } catch (e: Exception) { dirty = true; throw e }
            if (BackupManager.sha256(current) == prefs.getString(BASE_SHA, null)) {
                prefs.edit().putLong(LAST_AT, System.currentTimeMillis()).apply()
                return
            }
        }
        val dbBytes = try {
            // The plain ZIP is only held inside encryptedSnapshot, so it is freed before the upload.
            val (encrypted, db) = encryptedSnapshot(pass)
            auth.uploadBackup(encrypted)
            db
        } catch (e: Exception) { dirty = true; throw e } catch (e: OutOfMemoryError) { dirty = true; throw e }
        // Poll briefly so Supabase Storage's updated_at settles; avoids self-conflict on the next 30s check.
        var freshStamp: String? = null
        for (attempt in 0..2) {
            val stamp = runCatching { auth.cloudInfo()?.updatedAt }.getOrNull()
            if (!stamp.isNullOrBlank() && (stamp != prevStamp || attempt == 2)) {
                freshStamp = stamp
                break
            }
            if (attempt < 2) kotlinx.coroutines.delay(250)
        }
        if (freshStamp != null) cloudStamp = freshStamp
        saveBase(dbBytes)
        if (clearDirtyAfter) dirty = false
        prefs.edit().putLong(LAST_AT, System.currentTimeMillis()).apply()
    }

    /** This phone's data, encrypted for upload, and the database inside it. */
    private suspend fun encryptedSnapshot(pass: String): Pair<ByteArray, ByteArray> {
        val zip = backup.snapshotBytes()
        return BackupCrypto.encrypt(zip, pass) to backup.dbBytesOf(zip)
    }

    private fun lastAt() = prefs.getLong(LAST_AT, 0)

    /** Forgets sync state for this device (on sign-out / account deletion). Local data is kept. */
    fun reset() { lockedStamp = null; prefs.edit().clear().apply(); baseFile.delete(); secure.put(passphraseKey, null); WorkManager.getInstance(context).cancelUniqueWork(workName); WorkManager.getInstance(context).cancelUniqueWork(periodicWorkName); _status.value = Status(State.OFF) }

    companion object {
        private const val WORK = "fd_cloud_sync"
        private const val PERIODIC = "fd_cloud_sync_periodic"
        private const val LIVE_DELAY_S = 5L
        private const val LIVE_POLL_MS = 30_000L
        private const val MAX_MERGE_ROUNDS = 3
        private const val BASE_SHA = "base_sha"
        private const val ENABLED = "enabled"; private const val DIRTY = "dirty"; private const val STAMP = "cloud_stamp"; private const val LAST_AT = "last_at"
        const val PASSPHRASE = "sync_passphrase"

        /** Determines sync reconciliation action. Returns [State.SYNCING] when an upload should run. */
        internal fun reconcileDecision(cloudChanged: Boolean, hasCloudInfo: Boolean, isDirty: Boolean): State = when {
            cloudChanged && isDirty -> State.CONFLICT
            cloudChanged -> State.UPDATE_AVAILABLE
            isDirty || !hasCloudInfo -> State.SYNCING
            else -> State.IDLE
        }
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val expected = inputData.getString("storage_namespace") ?: "legacy"
        if (applicationContext.container.localStorageNamespace != expected) return Result.success()
        val s = applicationContext.container.sync.syncNow()
        // Retries with exponential backoff; the 15-minute periodic sync keeps trying after that.
        return if (s.state == CloudSync.State.ERROR && runAttemptCount < 6) Result.retry() else Result.success()
    }
}
