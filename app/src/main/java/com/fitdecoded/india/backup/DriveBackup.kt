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
 * Backup to the user's own Google Drive, so a new phone can restore everything after signing in
 * with the same Google account. The file lives in Drive's hidden app folder (`appDataFolder`):
 * only FITDECODED can read it, it doesn't clutter the user's Drive, and it counts towards their
 * own storage. Only the `drive.appdata` scope is requested, never access to the user's other files.
 *
 * The file is the normal backup ZIP (database + private photos) plus `prefs.json`, which carries the
 * small settings that should follow the person (tips already seen, tour seen, pinned shortcuts), so
 * tips are not shown again on the new phone.
 *
 * Needs the Google Drive API enabled in the Google Cloud project of the app's OAuth client, with the
 * `drive.appdata` scope on its consent screen.
 */
object DriveBackup {
    const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    const val FILE_NAME = "fitdecoded-backup.fdbackup"
    private const val PREFS_ENTRY = "prefs.json"
    private const val WORK = "drive_backup_nightly"
    private const val SP = "drive_backup"

    private fun namespace(context: Context) = context.applicationContext.container.localStorageNamespace
    private fun fileName(context: Context): String = namespace(context).let { if (it == "legacy") FILE_NAME else "fitdecoded-backup-$it.fdbackup" }
    private fun prefsName(context: Context): String = namespace(context).let { if (it == "legacy") SP else "${SP}_$it" }
    private fun workName(context: Context): String = namespace(context).let { if (it == "legacy") WORK else "${WORK}_$it" }

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    }
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    data class CarriedPrefs(val dismissedTips: Set<String> = emptySet(), val tourSeen: Boolean = false, val pinnedTools: List<String>? = null)

    data class RemoteFile(val id: String, val modifiedMs: Long, val sizeBytes: Long)

    class DriveException(message: String) : Exception(message)

    fun request(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /** Asks Google for Drive access. When [AuthorizationResult.hasResolution] is true the caller must show Google's consent screen. */
    suspend fun authorize(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request()).await()

    /** An access token without any UI, or null when the user still has to grant access. */
    suspend fun silentToken(context: Context): String? = runCatching {
        authorize(context).takeIf { !it.hasResolution() }?.accessToken
    }.getOrNull()

    // ── Local state: on/off and when the last backup finished ──────────────────────────────
    fun isAutoOn(context: Context) = context.getSharedPreferences(prefsName(context), Context.MODE_PRIVATE).getBoolean("auto", false)
    fun lastBackupMs(context: Context) = context.getSharedPreferences(prefsName(context), Context.MODE_PRIVATE).getLong("last", 0L)
    private fun setLast(context: Context, ms: Long) = context.getSharedPreferences(prefsName(context), Context.MODE_PRIVATE).edit().putLong("last", ms).apply()

    /** Nightly backup while charging on Wi-Fi. Turning it off cancels the job; the file on Drive stays. */
    fun setAuto(context: Context, on: Boolean) {
        context.getSharedPreferences(prefsName(context), Context.MODE_PRIVATE).edit().putBoolean("auto", on).apply()
        val wm = WorkManager.getInstance(context)
        val work = workName(context)
        if (!on) { wm.cancelUniqueWork(work); return }
        val req = PeriodicWorkRequestBuilder<DriveBackupWorker>(24, TimeUnit.HOURS)
            .setInputData(Data.Builder().putString("storage_namespace", namespace(context)).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresCharging(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(work, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    // ── Backup ───────────────────────────────────────────────────────────────────────────
    /** Builds the backup and uploads it, replacing the previous one. Returns its size in bytes. */
    suspend fun backupNow(context: Context, token: String): Long = withContext(Dispatchers.IO) {
        val c = context.container
        val s = c.settings.settings.first()
        val prefs = CarriedPrefs(s.dismissedTips, s.tourSeen, s.pinnedTools)
        val bytes = withPrefs(c.backup.snapshotBytes(), json.encodeToString(CarriedPrefs.serializer(), prefs).toByteArray())
        val existing = latest(context, token)
        val media = "application/octet-stream".toMediaType()
        val req = if (existing == null) {
            val meta = JSONObject().put("name", fileName(context)).put("parents", org.json.JSONArray().put("appDataFolder")).toString()
            val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
                .addPart(meta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .addPart(bytes.toRequestBody(media))
                .build()
            Request.Builder().url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart").post(body)
        } else {
            Request.Builder().url("https://www.googleapis.com/upload/drive/v3/files/${existing.id}?uploadType=media").patch(bytes.toRequestBody(media))
        }
        call(req.header("Authorization", "Bearer $token").build())
        setLast(context, System.currentTimeMillis())
        bytes.size.toLong()
    }

    /** The backup file in the app folder, or null when this Google account has none yet. */
    suspend fun latest(context: Context, token: String): RemoteFile? = withContext(Dispatchers.IO) {
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&orderBy=modifiedTime%20desc&pageSize=10" +
            "&fields=files(id,name,modifiedTime,size)"
        val body = call(Request.Builder().url(url).header("Authorization", "Bearer $token").build())
        val files = JSONObject(body).optJSONArray("files") ?: return@withContext null
        (0 until files.length()).map { files.getJSONObject(it) }.firstOrNull { it.optString("name") == fileName(context) }?.let {
            RemoteFile(
                id = it.getString("id"),
                modifiedMs = runCatching { java.time.Instant.parse(it.getString("modifiedTime")).toEpochMilli() }.getOrDefault(0L),
                sizeBytes = it.optString("size").toLongOrNull() ?: 0L,
            )
        }
    }

    suspend fun download(token: String, id: String): ByteArray = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id?alt=media").header("Authorization", "Bearer $token").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw DriveException(errorText(r.code))
            r.body?.bytes() ?: throw DriveException("The backup on Google Drive is empty")
        }
    }

    /** Applies the carried settings from a downloaded backup (call before the app restarts after a restore). */
    suspend fun applyPrefs(context: Context, zip: ByteArray) {
        val raw = prefsOf(zip) ?: return
        val p = runCatching { json.decodeFromString(CarriedPrefs.serializer(), raw.decodeToString()) }.getOrNull() ?: return
        val st = context.container.settings
        p.dismissedTips.forEach { st.dismissTip(it) }
        if (p.tourSeen) st.setTourSeen(true)
        p.pinnedTools?.let { st.setPinnedTools(it) }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────────────────
    /** Copies a backup ZIP and adds `prefs.json` (replacing an older one). */
    internal fun withPrefs(zip: ByteArray, prefs: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { out ->
            ZipInputStream(ByteArrayInputStream(zip)).use { zin ->
                generateSequence { zin.nextEntry }.forEach { e ->
                    if (e.name == PREFS_ENTRY) return@forEach
                    out.putNextEntry(ZipEntry(e.name)); zin.copyTo(out); out.closeEntry()
                }
            }
            out.putNextEntry(ZipEntry(PREFS_ENTRY)); out.write(prefs); out.closeEntry()
        }
        return bos.toByteArray()
    }

    internal fun prefsOf(zip: ByteArray): ByteArray? = ZipInputStream(ByteArrayInputStream(zip)).use { zin ->
        generateSequence { zin.nextEntry }.firstOrNull { it.name == PREFS_ENTRY }?.let { zin.readBytes() }
    }

    private fun call(req: Request): String = http.newCall(req).execute().use { r ->
        if (!r.isSuccessful) throw DriveException(errorText(r.code))
        r.body?.string().orEmpty()
    }

    private fun errorText(code: Int) = when (code) {
        401 -> "Google Drive sign-in expired. Connect Google Drive again."
        403 -> "Google Drive refused access. Check that there is space in your Google storage."
        404 -> "No backup found on Google Drive."
        else -> "Google Drive didn't respond (error $code). Try again later."
    }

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
        val token = DriveBackup.silentToken(applicationContext) ?: return Result.success()
        return runCatching { DriveBackup.backupNow(applicationContext, token) }
            .fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.success() })
    }
}
