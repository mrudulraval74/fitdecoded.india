package com.fitdecoded.india.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fitdecoded.india.container
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Backup to the user's own Google Drive. Google is used only to reach Drive; it has nothing to do with the
 * FitDecoded login. Only the `drive.appdata` scope is requested: the file lives in Drive's hidden app folder,
 * which only FitDecoded can read, and the app can't see the user's other files.
 *
 * **What is uploaded:** the normal backup ZIP (database, private photos, `manifest.json`), plus `prefs.json`
 * (small settings that follow the person, such as tips already seen) and `drive.json` (format version, time,
 * and a hash of the FitDecoded account it belongs to).
 *
 * **Encryption:** the whole ZIP is encrypted on the phone before upload with AES-256-GCM, using a key derived
 * from the user's backup password (PBKDF2-HMAC-SHA256, 210,000 rounds; see [BackupCrypto]). The password is
 * kept on this phone in Keystore-encrypted storage ([com.fitdecoded.india.data.prefs.SecureStore]) so backups
 * can run without asking. It is never uploaded, and Google and FitDecoded can't read the backup. A new phone
 * needs the password to restore; it can't be recovered.
 *
 * **Ownership:** `drive.json` holds SHA-256("fitdecoded-drive-owner:" + Supabase user ID). A restore is refused
 * unless it matches the signed-in account, so one person's backup can't be loaded into another account.
 *
 * **Safe replacement:** a new backup is uploaded under a temporary name and checked against Drive's MD5 before
 * it replaces anything. The one before it is kept as "previous"; older ones are deleted.
 */
object DriveBackup {
    const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    const val FILE_NAME = "fitdecoded-backup.fdbackup"
    /** Version of the Drive backup format (`drive.json`). Raise it when the format changes; older apps refuse newer files. */
    const val FORMAT_VERSION = 1
    const val MIN_PASSWORD = 8
    /** Google's page where people remove an app's access to their account completely. */
    const val GOOGLE_ACCESS_URL = "https://myaccount.google.com/connections"
    internal const val PREFS_ENTRY = "prefs.json"
    private const val META_ENTRY = "drive.json"
    private const val PASSWORD_KEY = "drive_backup_password"
    private const val PREVIOUS = ".previous"
    private const val UPLOADING = ".uploading"
    private const val WORK = "drive_backup_nightly"
    private const val SP = "drive_backup"

    private fun namespace(context: Context) = context.applicationContext.container.localStorageNamespace
    private fun fileName(context: Context): String = namespace(context).let { if (it == "legacy") FILE_NAME else "fitdecoded-backup-$it.fdbackup" }
    private fun prefsName(context: Context): String = namespace(context).let { if (it == "legacy") SP else "${SP}_$it" }
    private fun workName(context: Context): String = namespace(context).let { if (it == "legacy") WORK else "${WORK}_$it" }
    private fun sp(context: Context) = context.getSharedPreferences(prefsName(context), Context.MODE_PRIVATE)

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    }
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class CarriedPrefs(
        val dismissedTips: Set<String> = emptySet(), val tourSeen: Boolean = false, val pinnedTools: List<String>? = null, val mealPlan: String? = null,
        // Since 1.11.20; null in older backups, which then leave the phone's own setting alone.
        val program: String? = null, val planMesoWeeks: String? = null, val stepGoal: Int? = null, val unitSystem: String? = null,
        val cycleTracking: Boolean? = null, val calorieCycling: Boolean? = null, val calorieCyclingBonus: Int? = null, val activeCreditPct: Int? = null,
    )

    /** The settings every backup and the cloud copy carry. Choices about this phone (app lock, AI and other consents) stay out. */
    internal fun carriedPrefs(s: com.fitdecoded.india.data.prefs.Settings): ByteArray = json.encodeToString(
        CarriedPrefs.serializer(),
        CarriedPrefs(
            s.dismissedTips, s.tourSeen, s.pinnedTools, s.mealPlan, s.program, s.planMesoWeeks, s.stepGoal, s.unitSystem,
            s.cycleTrackingEnabled, s.calorieCyclingEnabled, s.calorieCyclingBonusKcal, s.activeCalorieCreditPct,
        ),
    ).toByteArray()

    /** `drive.json`: which format this is, when it was made, and whose it is. */
    @Serializable
    data class DriveMeta(val app: String = "FitDecoded", val backupVersion: Int, val createdAt: Long, val ownerHash: String)

    data class RemoteFile(val id: String, val name: String, val modifiedMs: Long, val sizeBytes: Long)

    /** The latest backup on Drive and the one kept before it. */
    data class Backups(val current: RemoteFile?, val previous: RemoteFile?) {
        val newest: RemoteFile? get() = current ?: previous
    }

    /** A Drive problem with a message for the user. [code] is the HTTP status (0 for no connection). */
    class DriveException(message: String, val code: Int = 0) : BackupException(message) {
        /** Access expired or was removed: Google Drive must be connected again. */
        val needsReconnect: Boolean get() = code == 401
    }

    fun request(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /** Asks Google for Drive access. When [AuthorizationResult.hasResolution] is true the caller must show Google's consent screen. */
    suspend fun authorize(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request()).await()

    /** An access token without any UI, or null when the user still has to grant access. */
    suspend fun silentToken(context: Context): String? = runCatching {
        authorize(context).takeIf { !it.hasResolution() }?.accessToken
    }.getOrNull()

    // ── Local state ──────────────────────────────────────────────────────────────────────
    /** True after the user connected Google Drive in this app, until they disconnect. */
    fun isConnected(context: Context) = sp(context).getBoolean("connected", false)
    fun setConnected(context: Context, on: Boolean) { sp(context).edit().putBoolean("connected", on).apply() }
    fun isAutoOn(context: Context) = sp(context).getBoolean("auto", false)
    fun lastBackupMs(context: Context) = sp(context).getLong("last", 0L)
    fun lastSizeBytes(context: Context) = sp(context).getLong("last_size", 0L)
    private fun setLast(context: Context, ms: Long, size: Long) = sp(context).edit().putLong("last", ms).putLong("last_size", size).apply()

    fun hasPassword(context: Context) = context.container.accountSecure.get(PASSWORD_KEY) != null
    private fun password(context: Context): String? = context.container.accountSecure.get(PASSWORD_KEY)
    /** Saves the backup password for this account, Keystore-encrypted on this phone. */
    fun setPassword(context: Context, password: String) {
        if (password.length < MIN_PASSWORD) throw BackupException("The backup password needs at least $MIN_PASSWORD characters.")
        context.container.accountSecure.put(PASSWORD_KEY, password)
    }

    /**
     * Stops using Google Drive on this phone: no more backups, and the saved password is forgotten. The backup
     * stays in the user's Drive, and Google keeps the app's access until the user removes it on [GOOGLE_ACCESS_URL].
     */
    fun disconnect(context: Context) {
        setAuto(context, false)
        context.container.accountSecure.put(PASSWORD_KEY, null)
        sp(context).edit().putBoolean("connected", false).apply()
    }

    /** Nightly backup while charging on Wi-Fi. Turning it off cancels the job; the file on Drive stays. */
    fun setAuto(context: Context, on: Boolean) {
        sp(context).edit().putBoolean("auto", on).apply()
        val wm = WorkManager.getInstance(context)
        val work = workName(context)
        if (!on) { wm.cancelUniqueWork(work); return }
        val req = PeriodicWorkRequestBuilder<DriveBackupWorker>(24, TimeUnit.HOURS)
            .setInputData(Data.Builder().putString("storage_namespace", namespace(context)).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresCharging(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(work, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    // ── Ownership ────────────────────────────────────────────────────────────────────────
    /** The account fingerprint stored in a backup: a hash, so the backup doesn't carry the account ID itself. */
    fun ownerHash(userId: String): String = sha256Hex("fitdecoded-drive-owner:$userId".toByteArray())

    private fun currentOwner(context: Context): String? = context.container.auth.session.value?.userId?.let(::ownerHash)

    /** Checks `drive.json` before anything is restored. Throws a [BackupException] saying what is wrong. */
    internal fun checkMeta(meta: DriveMeta?, expectedOwner: String?) {
        if (meta == null) throw BackupException("This backup can't be checked: it has no account details. It may be from an older app version or damaged.")
        if (meta.app != "FitDecoded") throw BackupException("This isn't a FitDecoded backup.")
        if (meta.backupVersion < 1) throw BackupException("This backup is damaged (unknown format).")
        if (meta.backupVersion > FORMAT_VERSION) throw BackupException("This backup was made by a newer version of FitDecoded. Update the app, then restore.")
        if (expectedOwner == null) throw BackupException("Sign in to FitDecoded first, then restore.")
        if (meta.ownerHash != expectedOwner) throw BackupException("This backup belongs to a different FitDecoded account. Sign in with the account that made it.")
    }

    // ── Backup ───────────────────────────────────────────────────────────────────────────
    /**
     * Builds, encrypts, checks and uploads a backup, keeping the one before it. Returns the uploaded size in bytes.
     * Nothing on Drive is replaced unless the new file arrived complete.
     */
    suspend fun backupNow(context: Context, token: String): Long = withContext(Dispatchers.IO) {
        val c = context.container
        val pass = password(context) ?: throw BackupException("Set a backup password first.")
        val owner = currentOwner(context) ?: throw BackupException("Sign in to FitDecoded first.")
        val meta = json.encodeToString(DriveMeta.serializer(), DriveMeta(backupVersion = FORMAT_VERSION, createdAt = System.currentTimeMillis(), ownerHash = owner)).toByteArray()
        // The extra files go straight into the snapshot, and the plain ZIP is let go once encrypted, so the phone
        // holds at most two full copies of the backup at a time.
        val bytes = run {
            val zip = c.backup.snapshotBytes(mapOf(META_ENTRY to meta)) // prefs.json is in every snapshot
            BackupCrypto.encrypt(zip, pass)
        }
        // Check the file can be opened before it goes anywhere.
        open(context, bytes, pass)

        val name = fileName(context)
        val all = list(token)
        all.filter { it.name == name + UPLOADING }.forEach { delete(token, it.id) } // left over from an interrupted upload
        val uploaded = upload(token, name + UPLOADING, bytes)
        if (uploaded.md5 != md5Hex(bytes) || uploaded.size != bytes.size.toLong()) {
            runCatching { delete(token, uploaded.id) }
            throw DriveException("The backup didn't reach Google Drive complete. Your previous backup is unchanged. Try again.")
        }
        // The new file is safe on Drive: now keep one previous backup and drop older ones.
        all.filter { it.name == name + PREVIOUS }.forEach { delete(token, it.id) }
        all.firstOrNull { it.name == name }?.let { rename(token, it.id, name + PREVIOUS) }
        rename(token, uploaded.id, name)
        setLast(context, System.currentTimeMillis(), bytes.size.toLong())
        bytes.size.toLong()
    }

    /** This account's latest backup and the one before it. */
    suspend fun find(context: Context, token: String): Backups = withContext(Dispatchers.IO) {
        val name = fileName(context)
        val all = list(token)
        Backups(all.firstOrNull { it.name == name }, all.firstOrNull { it.name == name + PREVIOUS })
    }

    /** The newest backup on Drive, or null when this Google account has none yet. */
    suspend fun latest(context: Context, token: String): RemoteFile? = find(context, token).newest

    suspend fun download(token: String, id: String): ByteArray = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id?alt=media").header("Authorization", "Bearer $token").build()
        execute(req) { r -> r.body?.bytes()?.takeIf { it.isNotEmpty() } ?: throw DriveException("The backup on Google Drive is empty.") }
    }

    /** The saved password, if any, so a restore on the same phone doesn't ask for it. */
    fun savedPassword(context: Context): String? = password(context)

    /**
     * Decrypts and checks a downloaded backup: password, ZIP, database checksum, app version, format version and
     * account. Nothing is changed on the phone. Throws a [BackupException] with the reason when it can't be used.
     */
    fun open(context: Context, raw: ByteArray, password: String): BackupManager.Inspected {
        if (!BackupCrypto.isEncrypted(raw)) throw BackupException("This backup isn't encrypted, so it wasn't made by this version of FitDecoded. It can't be restored.")
        val inspected = context.container.backup.inspectBytes(raw, password)
        val meta = entryOf(inspected.zip, META_ENTRY)?.let { runCatching { json.decodeFromString(DriveMeta.serializer(), it.decodeToString()) }.getOrNull() }
        checkMeta(meta, currentOwner(context))
        return inspected
    }

    /**
     * Applies the carried settings from a backup (call before the app restarts after a restore). With [onlyMissing]
     * (this phone keeps its data and the copy is added to it) only what the person hasn't got here is filled in, and
     * [withProgram] says whether the copy's workout plans kept their ids, so a program can point at them.
     */
    suspend fun applyPrefs(context: Context, zip: ByteArray, onlyMissing: Boolean = false, withProgram: Boolean = true) {
        val raw = prefsOf(zip) ?: return
        val p = runCatching { json.decodeFromString(CarriedPrefs.serializer(), raw.decodeToString()) }.getOrNull() ?: return
        val st = context.container.settings
        p.dismissedTips.forEach { st.dismissTip(it) }
        if (p.tourSeen) st.setTourSeen(true)
        val now = st.settings.first()
        if (!onlyMissing || now.pinnedTools == null) p.pinnedTools?.let { st.setPinnedTools(it) }
        if (!onlyMissing || now.mealPlan == null) p.mealPlan?.let { st.setMealPlan(it) }
        if (withProgram && (!onlyMissing || now.program == null)) {
            p.program?.let { com.fitdecoded.india.domain.Transformation.decode(it) }?.let { st.setProgram(it) }
            p.planMesoWeeks?.let { st.setPlanMesoWeeks(it) }
        }
        if (onlyMissing) return
        p.stepGoal?.let { st.setStepGoal(it) }
        p.unitSystem?.let { st.setUnitSystem(it) }
        p.cycleTracking?.let { st.setCycleTrackingEnabled(it) }
        p.calorieCycling?.let { st.setCalorieCycling(it, p.calorieCyclingBonus ?: 250) }
        p.activeCreditPct?.let { st.setActiveCalorieCreditPct(it) }
    }

    // ── Drive REST calls ─────────────────────────────────────────────────────────────────
    private data class Uploaded(val id: String, val md5: String, val size: Long)

    private fun list(token: String): List<RemoteFile> {
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&orderBy=modifiedTime%20desc&pageSize=100" +
            "&fields=files(id,name,modifiedTime,size)"
        val body = execute(Request.Builder().url(url).header("Authorization", "Bearer $token").build()) { it.body?.string().orEmpty() }
        val files = JSONObject(body).optJSONArray("files") ?: return emptyList()
        return (0 until files.length()).map { files.getJSONObject(it) }.map {
            RemoteFile(
                id = it.getString("id"),
                name = it.optString("name"),
                modifiedMs = runCatching { java.time.Instant.parse(it.getString("modifiedTime")).toEpochMilli() }.getOrDefault(0L),
                sizeBytes = it.optString("size").toLongOrNull() ?: 0L,
            )
        }
    }

    private fun upload(token: String, name: String, bytes: ByteArray): Uploaded {
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put("appDataFolder")).toString()
        val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(meta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(bytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val req = Request.Builder().url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,md5Checksum,size")
            .header("Authorization", "Bearer $token").post(body).build()
        val o = JSONObject(execute(req) { it.body?.string().orEmpty() })
        return Uploaded(o.getString("id"), o.optString("md5Checksum").lowercase(), o.optString("size").toLongOrNull() ?: -1L)
    }

    private fun rename(token: String, id: String, name: String) {
        val req = Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id?fields=id")
            .header("Authorization", "Bearer $token")
            .patch(JSONObject().put("name", name).toString().toRequestBody("application/json; charset=UTF-8".toMediaType())).build()
        execute(req) { }
    }

    private fun delete(token: String, id: String) {
        execute(Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id").header("Authorization", "Bearer $token").delete().build()) { }
    }

    /** Runs a Drive call, turning HTTP and network failures into [DriveException]s with a message for the user. */
    private fun <T> execute(req: Request, read: (okhttp3.Response) -> T): T = try {
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw DriveException(errorText(r.code, r.body?.string().orEmpty()), r.code)
            read(r)
        }
    } catch (e: java.io.IOException) {
        throw DriveException("No connection to Google Drive. Check your internet and try again.")
    }

    /** A message for a failed Drive call, from its HTTP status and Google's error reason. */
    internal fun errorText(code: Int, body: String = ""): String = when {
        code == 401 -> "Google Drive access has expired or was removed. Connect Google Drive again."
        code == 403 && ("storageQuotaExceeded" in body || "quotaExceeded" in body) -> "Your Google storage is full. Free up space in Google Drive, then try again."
        code == 403 && ("rateLimitExceeded" in body || "userRateLimitExceeded" in body) -> "Google Drive is busy. Wait a minute and try again."
        code == 403 -> "Google Drive refused access. Connect Google Drive again."
        code == 404 -> "No backup found on Google Drive."
        code == 429 -> "Google Drive is busy. Wait a minute and try again."
        code >= 500 -> "Google Drive isn't available right now. Try again later."
        else -> "Google Drive didn't respond (error $code). Try again later."
    }

    // ── ZIP helpers ──────────────────────────────────────────────────────────────────────
    /** Copies a backup ZIP and adds [entries], replacing any with the same names. */
    internal fun withEntries(zip: ByteArray, entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { out ->
            ZipInputStream(ByteArrayInputStream(zip)).use { zin ->
                generateSequence { zin.nextEntry }.forEach { e ->
                    if (e.name in entries) return@forEach
                    out.putNextEntry(ZipEntry(e.name)); zin.copyTo(out); out.closeEntry()
                }
            }
            entries.forEach { (name, bytes) -> out.putNextEntry(ZipEntry(name)); out.write(bytes); out.closeEntry() }
        }
        return bos.toByteArray()
    }

    /** Copies a backup ZIP and adds `prefs.json` (replacing an older one). */
    internal fun withPrefs(zip: ByteArray, prefs: ByteArray): ByteArray = withEntries(zip, mapOf(PREFS_ENTRY to prefs))

    internal fun entryOf(zip: ByteArray, name: String): ByteArray? = ZipInputStream(ByteArrayInputStream(zip)).use { zin ->
        generateSequence { zin.nextEntry }.firstOrNull { it.name == name }?.let { zin.readBytes() }
    }

    internal fun prefsOf(zip: ByteArray): ByteArray? = entryOf(zip, PREFS_ENTRY)

    internal fun md5Hex(b: ByteArray): String = java.security.MessageDigest.getInstance("MD5").digest(b).joinToString("") { "%02x".format(it) }
    private fun sha256Hex(b: ByteArray): String = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }
}

/** Nightly Drive backup. Skips quietly when Drive access was removed; the Backup screen shows the last success. */
class DriveBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val expected = inputData.getString("storage_namespace") ?: "legacy"
        if (applicationContext.container.localStorageNamespace != expected) return Result.success()
        if (!com.fitdecoded.india.BuildConfig.DRIVE_BACKUP_ENABLED || !DriveBackup.isAutoOn(applicationContext)) return Result.success()
        if (!DriveBackup.isConnected(applicationContext) || !DriveBackup.hasPassword(applicationContext)) return Result.success()
        val token = DriveBackup.silentToken(applicationContext) ?: return Result.success()
        return runCatching { DriveBackup.backupNow(applicationContext, token) }
            .fold({ Result.success() }, { e ->
                // Access removed or storage full won't fix itself by retrying; the Backup screen shows the last success.
                val permanent = e is DriveBackup.DriveException && (e.code == 401 || e.code == 403)
                if (!permanent && runAttemptCount < 3) Result.retry() else Result.success()
            })
    }
}
