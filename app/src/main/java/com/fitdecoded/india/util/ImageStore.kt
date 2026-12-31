package com.fitdecoded.india.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Private image storage under app-internal files/images/. Images are never written to the shared
 * media store, are excluded from cloud backup, and are deleted with the app.
 * Imported images are re-encoded (downscaled, EXIF stripped incl. GPS location) before saving.
 */
class ImageStore(private val context: Context, private val storageFolder: String = "images") {
    private val dir: File get() = File(context.filesDir, storageFolder).apply { mkdirs() }

    /** A temporary capture target for the system camera, shared only via a scoped FileProvider URI. */
    fun newCaptureUri(): Pair<File, Uri> {
        val capDir = File(context.cacheDir, "captures").apply { mkdirs() }
        val f = File(capDir, "cap_${UUID.randomUUID()}.jpg")
        return f to FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    }

    /** Copies + downsizes the image into private storage. Returns the absolute private path. */
    fun importToPrivate(source: Uri, subfolder: String, maxDim: Int = 1600): String? = runCatching {
        val bmp = decodeScaled(source, maxDim) ?: return null
        val folder = File(dir, subfolder).apply { mkdirs() }
        val out = File(folder, "${UUID.randomUUID()}.jpg")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        out.absolutePath
    }.getOrNull()

    fun decodeScaled(source: Uri, maxDim: Int): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) sample *= 2
        val raw = cr.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val rotation = cr.openInputStream(source)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val scale = minOf(1f, maxDim.toFloat() / maxOf(raw.width, raw.height))
        if (rotation == 0f && scale == 1f) return raw
        val m = Matrix().apply { postRotate(rotation); postScale(scale, scale) }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    }

    // ---------- Profile photo ----------
    /** Bumped whenever the profile photo changes, so every avatar on screen refreshes. */
    val avatarVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    val avatarFile: File get() = File(dir, "profile/avatar.jpg")

    /**
     * The whole photo the profile photo was cut from, so it can be adjusted again. Named after the profile photo it
     * belongs to: a sync or restore that brings a different profile photo then never opens the wrong original.
     */
    private fun originalFile(avatar: ByteArray) =
        File(avatarFile.parentFile, "$ORIGINAL${java.util.zip.CRC32().apply { update(avatar) }.value.toString(16)}.jpg")

    /** A picked photo, ready to be adjusted: turned upright and at most 1600 px. */
    fun openForAvatar(source: Uri): Bitmap? = runCatching { decodeScaled(source, 1600) }.getOrNull().also { clearCaptures() }

    /** The photo to adjust again. Photos saved before the original was kept open as they are. */
    fun avatarOriginal(): Bitmap? = runCatching {
        val original = originalFile(avatarFile.readBytes())
        BitmapFactory.decodeFile((if (original.exists()) original else avatarFile).path)
    }.getOrNull()

    /**
     * Saves the [crop] of [photo] as the profile photo, and the whole photo next to it. Private files, never a
     * database blob. Re-encoding drops EXIF (incl. GPS location), and at most 1024 px keeps the photo at ~100–200 KB.
     */
    fun saveAvatar(photo: Bitmap, crop: com.fitdecoded.india.domain.PhotoFrame.Crop): Boolean = runCatching {
        val target = avatarFile.apply { parentFile?.mkdirs() }
        val scale = minOf(1f, 1024f / crop.side)
        val cut = Bitmap.createBitmap(photo, crop.x, crop.y, crop.side, crop.side, Matrix().apply { postScale(scale, scale) }, true)
        val bytes = java.io.ByteArrayOutputStream().also { cut.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val original = originalFile(bytes)
        writeSafely(original) { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        writeSafely(target) { it.write(bytes) }
        originals().filter { it != original }.forEach { it.delete() }
        avatarVersion.value++
        true
    }.getOrDefault(false)

    private fun originals() = avatarFile.parentFile?.listFiles { f -> f.name.startsWith(ORIGINAL) }.orEmpty()

    private fun writeSafely(target: File, write: (FileOutputStream) -> Unit) {
        val tmp = File(target.path + ".tmp")
        FileOutputStream(tmp).use(write)
        if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
    }

    fun removeAvatar() { avatarFile.delete(); originals().forEach { it.delete() }; avatarVersion.value++ }

    fun delete(path: String?) { if (path != null && path.startsWith(dir.absolutePath)) { File(path).delete(); File("$path.analysis.json").delete() } }

    fun clearCaptures() { File(context.cacheDir, "captures").deleteRecursively() }

    fun deleteAll() { dir.deleteRecursively(); clearCaptures() }

    val rootDir: File get() = dir

    private companion object { const val ORIGINAL = "avatar_original_" }
}
