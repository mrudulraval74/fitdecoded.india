package com.fitdecoded.india.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

/** Turns a finished design into a picture and hands it to another app or to the phone's gallery. Nothing is uploaded. */
class ShareCardExporter(private val context: Context, private val renderer: ShareCardRenderer = ShareCardRenderer(context)) {

    /** Where the picture goes. [packages] are tried in order; [MORE] opens the phone's own share list. */
    enum class Target(val label: String, val packages: List<String>) {
        INSTAGRAM("Instagram", listOf("com.instagram.android")),
        WHATSAPP("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b")),
        MORE("More", emptyList()),
        SAVE("Save", emptyList()),
    }

    private fun installed(target: Target): String? =
        target.packages.firstOrNull { runCatching { context.packageManager.getPackageInfo(it, 0) }.isSuccess }

    /** The buttons that work on this phone: apps that are missing are left out, and so is Save before Android 10. */
    fun targets(): List<Target> = Target.entries.filter {
        when (it) {
            Target.MORE -> true
            Target.SAVE -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q // older versions need a storage permission
            else -> installed(it) != null
        }
    }

    /** Draws [design] in full size and sends it to [target] with [caption]. */
    suspend fun send(design: ShareDesign, target: Target, caption: String) = withContext(Dispatchers.IO) {
        val bmp = renderer.render(design)
        // Only the cut-out label needs a see-through background; a JPEG is smaller and much faster to write.
        val png = design.size == ShareSize.STICKER && design.photo == null
        if (target == Target.SAVE) save(bmp, design.card.filePrefix, png)
        else {
            val uri = file(bmp, design.card.filePrefix, png)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = if (png) "image/png" else "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = android.content.ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val app = installed(target)
            val intent = if (app != null) send.setPackage(app) else Intent.createChooser(send, "Share")
            withContext(Dispatchers.Main) { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private fun Bitmap.write(out: OutputStream, png: Boolean) =
        if (!(if (png) compress(Bitmap.CompressFormat.PNG, 100, out) else compress(Bitmap.CompressFormat.JPEG, 95, out))) throw java.io.IOException("Could not write the image") else Unit

    private fun name(prefix: String, png: Boolean) = "${prefix}_${System.currentTimeMillis()}.${if (png) "png" else "jpg"}"

    private fun file(bmp: Bitmap, prefix: String, png: Boolean): Uri {
        val dir = File(context.cacheDir, "exports/cards").apply { mkdirs() }
        // The other app may still be reading the last card, so only old ones are removed.
        val old = System.currentTimeMillis() - 24 * 3_600_000L
        dir.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
        val file = File(dir, name(prefix, png))
        file.outputStream().use { bmp.write(it, png) }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun save(bmp: Bitmap, prefix: String, png: Boolean) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name(prefix, png))
            put(MediaStore.Images.Media.MIME_TYPE, if (png) "image/png" else "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FitDecoded")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw java.io.IOException("Could not create the image")
        try {
            resolver.openOutputStream(uri)?.use { bmp.write(it, png) } ?: throw java.io.IOException("Could not write the image")
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
    }
}
