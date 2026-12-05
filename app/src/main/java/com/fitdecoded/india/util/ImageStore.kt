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
class ImageStore(private val context: Context) {
    private val dir: File get() = File(context.filesDir, "images").apply { mkdirs() }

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

    fun delete(path: String?) { if (path != null && path.startsWith(dir.absolutePath)) File(path).delete() }

    fun clearCaptures() { File(context.cacheDir, "captures").deleteRecursively() }

    fun deleteAll() { dir.deleteRecursively(); clearCaptures() }

    val rootDir: File get() = dir
}
