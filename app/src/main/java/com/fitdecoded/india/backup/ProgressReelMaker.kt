package com.fitdecoded.india.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.ProgressPhoto
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Builds a vertical 9:16 progress reel (MP4, H.264, 30 fps, no audio) from the user's progress photos, fully on-device:
 * 1. intro: "MY TRANSFORMATION" over the first photo with a day counter,
 * 2. timeline: every photo of one pose, oldest to newest, with a slow zoom, cross-fades, the day number and the weight then,
 * 3. reveal: the first photo wiped away to show today's, then a split screen BEFORE | AFTER,
 * 4. outro: the numbers (days, weight change, workouts, waist) counting up.
 * Photos never leave the phone unless the user shares the finished video.
 */
class ProgressReelMaker(private val context: Context) {

    data class Shot(val path: String, val epochDay: Long, val weightKg: Double?)

    data class Story(
        val pose: String,
        val shots: List<Shot>,
        val weightChangeKg: Double?,
        val workouts: Int,
        val waistChangeCm: Double?,
        val unitSystem: String?,
    ) {
        val days: Int get() = (shots.last().epochDay - shots.first().epochDay).toInt()
    }

    companion object {
        const val FPS = 30
        const val MAX_SHOTS = 20
        private const val INTRO = 1.8
        private const val REVEAL = 4.2
        private const val OUTRO = 3.4
        private const val FADE = 0.25

        /** Poses with at least two photos, most photographed first. */
        fun posesWithProgress(photos: List<ProgressPhoto>): List<String> =
            photos.groupBy { it.pose }.filter { (_, l) -> l.map { it.epochDay }.distinct().size >= 2 }.entries.sortedByDescending { it.value.size }.map { it.key }

        /** Keeps the first and last photo and spreads the rest evenly, so long histories still fit a short reel. */
        internal fun <T> sample(list: List<T>, maxCount: Int): List<T> {
            if (list.size <= maxCount) return list
            return (0 until maxCount).map { i -> list[(i * (list.size - 1).toDouble() / (maxCount - 1)).roundToInt()] }.distinct()
        }

        internal fun perShotSeconds(n: Int): Double = (6.5 / n).coerceIn(0.4, 1.1)

        internal fun easeInOut(t: Double): Double { val x = t.coerceIn(0.0, 1.0); return if (x < 0.5) 4 * x * x * x else 1 - Math.pow(-2 * x + 2, 3.0) / 2 }
        internal fun easeOut(t: Double): Double { val x = t.coerceIn(0.0, 1.0); return 1 - Math.pow(1 - x, 3.0) }

        fun share(context: Context, file: File) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val i = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, ShareCardExporter.socialCaption("My transformation, day by day."))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(i, "Share progress reel").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        /** Copies the reel to Movies/FitDecoded (Android 10+, no permission needed). */
        suspend fun saveToGallery(context: Context, file: File) = withContext(Dispatchers.IO) {
            check(Build.VERSION.SDK_INT >= 29) { "Saving needs Android 10 or newer. Use Share instead." }
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/FitDecoded")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val r = context.contentResolver
            val uri = r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("Could not create the video")
            try {
                r.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("Could not write the video")
                values.clear(); values.put(MediaStore.Video.Media.IS_PENDING, 0); r.update(uri, values, null, null)
            } catch (e: Exception) { r.delete(uri, null, null); throw e }
        }
    }

    /** Collects the photos of [pose] and the numbers that go with them. */
    suspend fun story(pose: String): Story = withContext(Dispatchers.IO) {
        val repo = context.container.repo
        val photos = repo.bodyDao.photos().filter { it.pose == pose && File(it.filePath).exists() }
            .sortedWith(compareBy({ it.epochDay }, { it.timestamp })).distinctBy { it.epochDay }
        require(photos.size >= 2) { "Take at least two $pose photos on different days first." }
        val weights = repo.weightDao.all()
        fun weightOn(day: Long) = weights.filter { abs(it.epochDay - day) <= 7 }.minByOrNull { abs(it.epochDay - day) }?.weightKg
        val shots = sample(photos, MAX_SHOTS).map { Shot(it.filePath, it.epochDay, weightOn(it.epochDay)) }
        val first = shots.first().epochDay; val last = shots.last().epochDay
        val w0 = weightOn(first); val w1 = weightOn(last)
        val m = repo.bodyDao.measurements().filter { it.waist != null && it.epochDay in (first - 14)..(last + 14) }
        Story(
            pose = pose,
            shots = shots,
            weightChangeKg = if (w0 != null && w1 != null) w1 - w0 else null,
            workouts = repo.sessionDao.completedInRange(first, last).size,
            waistChangeCm = if (m.size >= 2) m.last().waist!! - m.first().waist!! else null,
            unitSystem = runCatching { context.container.settings.current().unitSystem }.getOrNull(),
        )
    }

    /** Renders the reel to an MP4 in the app cache and returns it. [onProgress] gets 0..1. */
    suspend fun render(story: Story, onProgress: (Float) -> Unit): File = withContext(Dispatchers.Default) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("fitdecoded_reel_") }?.forEach { it.delete() }
        val out = File(dir, "fitdecoded_reel_${System.currentTimeMillis()}.mp4")
        // Full HD where the phone's encoder supports it, else 720p.
        val enc = runCatching { Encoder(out, 1080, 1920) }.getOrElse { Encoder(out, 720, 1280) }
        try {
            Scenes(context, story, enc.w, enc.h).use { scenes ->
                val total = scenes.totalFrames
                for (f in 0 until total) {
                    coroutineContext.ensureActive()
                    enc.frame { c -> scenes.draw(c, f) }
                    if (f % 6 == 0) onProgress(f / total.toFloat())
                }
            }
            enc.finish()
        } catch (e: Throwable) {
            enc.abort(); out.delete(); throw e
        }
        onProgress(1f)
        out
    }

    // ---------------------------------------------------------------- drawing

    private class Scenes(ctx: Context, val s: Story, val w: Int, val h: Int) : AutoCloseable {
        private val k = w / 1080f                                   // everything is laid out for 1080 wide
        private val bold = font(ctx, R.font.poppins_bold, Typeface.DEFAULT_BOLD)
        private val semi = font(ctx, R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
        private val reg = font(ctx, R.font.poppins_regular, Typeface.DEFAULT)
        private val lime = Color.parseColor("#B6FF4D")
        private val white = Color.parseColor("#F4F7FA")
        private val muted = Color.parseColor("#B0BAC5")
        private val n = s.shots.size
        private val shotSec = perShotSeconds(n)
        private val introF = (INTRO * FPS).toInt()
        private val shotF = (shotSec * FPS).toInt()
        private val timelineF = shotF * n
        private val revealF = (REVEAL * FPS).toInt()
        private val outroF = (OUTRO * FPS).toInt()
        val totalFrames = introF + timelineF + revealF + outroF
        private val cache = LinkedHashMap<Int, Bitmap?>()
        private val firstBmp by lazy { load(0) }
        private val lastBmp by lazy { load(n - 1) }
        private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private fun font(ctx: Context, id: Int, fallback: Typeface) = runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: fallback

        /** Decodes photo [i] at about screen size; keeps the first, the last and two neighbours in memory. */
        private fun load(i: Int): Bitmap? {
            cache[i]?.let { return it }
            val path = s.shots[i].path
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h * 0.6) sample *= 2
            val b = runCatching { BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) }.getOrNull()
            cache[i] = b
            val keep = setOf(0, n - 1)
            while (cache.size > 4) {
                val victim = cache.keys.firstOrNull { it !in keep && it != i } ?: break
                cache.remove(victim)?.recycle()
            }
            return b
        }

        private fun shot(i: Int): Bitmap? = when (i) { 0 -> firstBmp; n - 1 -> lastBmp; else -> load(i) }

        override fun close() { cache.values.forEach { it?.recycle() }; cache.clear() }

        fun draw(c: Canvas, f: Int) {
            c.drawColor(Color.BLACK)
            when {
                f < introF -> intro(c, f / introF.toDouble())
                f < introF + timelineF -> timeline(c, f - introF)
                f < introF + timelineF + revealF -> reveal(c, (f - introF - timelineF) / revealF.toDouble())
                else -> outro(c, (f - introF - timelineF - revealF) / outroF.toDouble())
            }
        }

        // ---- helpers
        private fun p(tf: Typeface, color: Int, size: Float, spacing: Float = 0f, alpha: Double = 1.0) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; this.color = color; textSize = size * k; letterSpacing = spacing; this.alpha = (alpha.coerceIn(0.0, 1.0) * 255).toInt()
        }

        private fun cover(c: Canvas, b: Bitmap?, dst: RectF, zoom: Float = 1f, alpha: Double = 1.0, focusX: Float = 0.5f) {
            if (b == null) { c.drawRect(dst, Paint().apply { color = Color.parseColor("#14191F") }); return }
            val sc = max(dst.width() / b.width, dst.height() / b.height) * zoom
            val dw = b.width * sc; val dh = b.height * sc
            val left = dst.left + (dst.width() - dw) * focusX; val top = dst.centerY() - dh / 2
            bmpPaint.alpha = (alpha.coerceIn(0.0, 1.0) * 255).toInt()
            c.save(); c.clipRect(dst)
            c.drawBitmap(b, null, RectF(left, top, left + dw, top + dh), bmpPaint)
            c.restore()
        }

        private fun shade(c: Canvas, top: Float, bottom: Float, fromAlpha: Int, toAlpha: Int) {
            c.drawRect(0f, top, w.toFloat(), bottom, Paint().apply {
                shader = LinearGradient(0f, top, 0f, bottom, Color.argb(fromAlpha, 0, 0, 0), Color.argb(toAlpha, 0, 0, 0), Shader.TileMode.CLAMP)
            })
        }

        private fun pill(c: Canvas, text: String, x: Float, y: Float, paint: Paint, bg: Int, center: Boolean = false) {
            val tw = paint.measureText(text); val padX = 28 * k; val hgt = paint.textSize * 1.9f
            val left = if (center) x - tw / 2 - padX else x
            val r = RectF(left, y, left + tw + padX * 2, y + hgt)
            c.drawRoundRect(r, hgt / 2, hgt / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            c.drawText(text, left + padX, y + hgt / 2 + paint.textSize * 0.36f, paint)
        }

        private fun centered(c: Canvas, text: String, y: Float, paint: Paint) = c.drawText(text, (w - paint.measureText(text)) / 2, y, paint)

        private fun weightText(kg: Double) = Units.fmtWeight(kg, s.unitSystem)
        private fun signed(v: Double, fmt: (Double) -> String) = (if (v < 0) "−" else "+") + fmt(abs(v))
        private val full get() = RectF(0f, 0f, w.toFloat(), h.toFloat())

        // ---- 1. intro
        private fun intro(c: Canvas, t: Double) {
            cover(c, firstBmp, full, zoom = 1.15f - 0.07f * t.toFloat(), alpha = 0.55)
            c.drawColor(Color.argb(150, 8, 10, 12))
            val a = easeOut(t / 0.45)
            val rise = (1 - a).toFloat() * 60 * k
            centered(c, "MY", h * 0.40f + rise, p(semi, lime, 46f, 0.5f, a))
            centered(c, "TRANSFORMATION", h * 0.40f + 110 * k + rise, p(bold, white, 92f, 0.04f, a))
            // Lime line grows from the centre.
            val lw = (w * 0.62f) * easeOut((t - 0.25) / 0.5).toFloat()
            c.drawRoundRect(RectF((w - lw) / 2, h * 0.40f + 160 * k, (w + lw) / 2, h * 0.40f + 170 * k), 6 * k, 6 * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lime })
            val count = (s.days * easeOut((t - 0.35) / 0.6)).roundToInt()
            centered(c, "$count DAYS", h * 0.40f + 300 * k, p(bold, lime, 120f, 0.02f, easeOut((t - 0.3) / 0.3)))
            centered(c, "${Dates.fmtDay(s.shots.first().epochDay)}  →  ${Dates.fmtDay(s.shots.last().epochDay)}", h * 0.40f + 380 * k, p(reg, muted, 38f, alpha = easeOut((t - 0.5) / 0.4)))
            fadeIn(c, t, 0.12)
        }

        // ---- 2. timeline
        private fun timeline(c: Canvas, f: Int) {
            val i = (f / shotF).coerceAtMost(n - 1)
            val local = (f - i * shotF) / shotF.toDouble()                     // 0..1 inside this photo
            val zoom = 1.02f + 0.07f * local.toFloat()
            cover(c, shot(i), full, zoom)
            val fadeStart = 1 - FADE / shotSec
            if (i < n - 1 && local > fadeStart) {
                val a = (local - fadeStart) / (1 - fadeStart)
                cover(c, shot(i + 1), full, 1.02f, alpha = easeInOut(a))
            }
            shade(c, 0f, h * 0.30f, 200, 0)
            shade(c, h * 0.70f, h.toFloat(), 0, 220)
            val sh = s.shots[i]
            val day = (sh.epochDay - s.shots.first().epochDay).toInt()
            c.drawText("FITDECODED", 72 * k, 150 * k, p(bold, lime, 34f, 0.18f))
            val pop = 1 + 0.12 * (1 - easeOut(local / 0.25))                   // the day number "pops" on each new photo
            c.drawText("DAY $day", 72 * k, 290 * k, p(bold, white, (110 * pop).toFloat()))
            c.drawText(Dates.fmtDow(sh.epochDay), 72 * k, 355 * k, p(reg, muted, 38f))
            sh.weightKg?.let { pill(c, weightText(it), 72 * k, h - 330 * k, p(bold, Color.BLACK, 44f), lime) }
            // Progress track with a dot per photo.
            val left = 72 * k; val right = w - 72 * k; val y = h - 170 * k
            c.drawRoundRect(RectF(left, y - 4 * k, right, y + 4 * k), 4 * k, 4 * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 255, 255, 255) })
            val prog = ((i + local) / n).toFloat()
            c.drawRoundRect(RectF(left, y - 4 * k, left + (right - left) * prog, y + 4 * k), 4 * k, 4 * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lime })
            for (d in 0 until n) {
                val x = left + (right - left) * (if (n == 1) 0f else d / (n - 1f))
                c.drawCircle(x, y, (if (d <= i) 10 else 7) * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (d <= i) lime else Color.argb(140, 255, 255, 255) })
            }
            c.drawText("${s.pose.uppercase()} · ${i + 1} / $n", left, y + 70 * k, p(semi, muted, 30f, 0.1f))
        }

        // ---- 3. reveal: wipe, white flash, then split screen
        private fun reveal(c: Canvas, t: Double) {
            val sec = t * REVEAL
            val divider: Float = when {
                sec < 0.5 -> 0f
                sec < 2.1 -> w * easeInOut((sec - 0.5) / 1.6).toFloat()
                sec < 2.6 -> w.toFloat()
                else -> w * (1 - 0.5f * easeInOut((sec - 2.6) / 0.8).toFloat())
            }
            val split = sec >= 2.6
            val z = 1.04f + 0.03f * t.toFloat()
            if (!split) {
                cover(c, lastBmp, full, z)
                c.save(); c.clipRect(divider, 0f, w.toFloat(), h.toFloat()); cover(c, firstBmp, full, z); c.restore()
            } else {
                // Each half keeps the subject centred in its own half.
                cover(c, firstBmp, RectF(divider, 0f, w.toFloat(), h.toFloat()), z, focusX = 0.5f)
                cover(c, lastBmp, RectF(0f, 0f, divider, h.toFloat()), z, focusX = 0.5f)
            }
            shade(c, 0f, h * 0.28f, 210, 0)
            shade(c, h * 0.74f, h.toFloat(), 0, 210)
            if (divider in 1f..(w - 1f)) {
                c.drawRect(divider - 5 * k, 0f, divider + 5 * k, h.toFloat(), Paint().apply { color = lime })
                c.drawCircle(divider, h / 2f, 44 * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lime })
                c.drawText("⇆", divider - 22 * k, h / 2f + 16 * k, p(bold, Color.BLACK, 46f))
            }
            centered(c, "THEN  →  NOW", 200 * k, p(bold, white, 76f, 0.04f))
            val lblA = easeOut((sec - 2.7) / 0.4)
            val now = s.shots.last(); val then = s.shots.first()
            if (split) {
                pill(c, "NOW", 48 * k, h - 300 * k, p(bold, Color.BLACK, 36f, 0.1f, lblA), Color.argb((lblA * 255).toInt(), 182, 255, 77))
                c.drawText(Dates.fmtDay(now.epochDay), 48 * k, h - 200 * k, p(semi, white, 34f, alpha = lblA))
                pill(c, "THEN", w / 2f + 48 * k, h - 300 * k, p(bold, white, 36f, 0.1f, lblA), Color.argb((lblA * 200).toInt(), 20, 25, 31))
                c.drawText(Dates.fmtDay(then.epochDay), w / 2f + 48 * k, h - 200 * k, p(semi, white, 34f, alpha = lblA))
            } else {
                c.drawText(Dates.fmtDay(if (divider < w / 2f) then.epochDay else now.epochDay), 72 * k, h - 200 * k, p(semi, white, 40f))
            }
            // Flash as the wipe lands.
            val flash = (1 - abs(sec - 2.1) / 0.18).coerceIn(0.0, 1.0)
            if (flash > 0) c.drawColor(Color.argb((flash * 120).toInt(), 255, 255, 255))
        }

        // ---- 4. outro with counting numbers
        private fun outro(c: Canvas, t: Double) {
            cover(c, lastBmp, full, 1.1f + 0.05f * t.toFloat(), alpha = 0.35)
            c.drawColor(Color.argb(190, 8, 10, 12))
            val days = s.days
            centered(c, "DAY 0  →  DAY ${(days * easeOut(t / 0.5)).roundToInt()}", h * 0.25f, p(bold, white, 84f, alpha = easeOut(t / 0.2)))
            val rows = buildList {
                s.weightChangeKg?.let { add("WEIGHT" to { a: Double -> signed(it * a) { v -> weightText(v) } }) }
                if (s.workouts > 0) add("WORKOUTS" to { a: Double -> "${(s.workouts * a).roundToInt()}" })
                s.waistChangeCm?.let { add("WAIST" to { a: Double -> signed(Units.cmToDisplay(it * a, s.unitSystem)) { v -> "%.1f %s".format(v, Units.lengthUnit(s.unitSystem)) } }) }
                add("PHOTOS" to { a: Double -> "${(n * a).roundToInt()}" })
            }
            rows.forEachIndexed { idx, (label, value) ->
                val start = 0.12 + idx * 0.12
                val a = easeOut((t - start) / 0.3)
                if (a <= 0) return@forEachIndexed
                val y = h * 0.36f + idx * 190 * k + (1 - a).toFloat() * 50 * k
                centered(c, label, y, p(semi, muted, 34f, 0.2f, a))
                centered(c, value(easeOut((t - start) / 0.55)), y + 100 * k, p(bold, lime, 92f, alpha = a))
            }
            val endA = easeOut((t - 0.6) / 0.3)
            centered(c, "Tracked privately with", h - 250 * k, p(reg, muted, 34f, alpha = endA))
            centered(c, "FITDECODED INDIA", h - 180 * k, p(bold, lime, 54f, 0.12f, endA))
            if (t > 0.9) c.drawColor(Color.argb(((t - 0.9) / 0.1 * 255).toInt().coerceIn(0, 255), 0, 0, 0))
        }

        private fun fadeIn(c: Canvas, t: Double, len: Double) { if (t < len) c.drawColor(Color.argb(((1 - t / len) * 255).toInt(), 0, 0, 0)) }
    }

    // ---------------------------------------------------------------- encoding

    /**
     * H.264 encoder fed with YUV frames we convert ourselves, each with an exact timestamp, so no frame is ever
     * dropped (encoder input surfaces may drop frames that arrive faster than real time).
     */
    private class Encoder(file: File, val w: Int, val h: Int) {
        private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        private val info = MediaCodec.BufferInfo()
        private val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bmp)
        private val argb = IntArray(w * h)
        private val yRow = ByteArray(w)
        private val uRow = ByteArray(w / 2)
        private val vRow = ByteArray(w / 2)
        private var track = -1
        private var muxing = false
        private var frames = 0L
        private var written = 0L

        init {
            try {
                val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                    setInteger(MediaFormat.KEY_BIT_RATE, if (w >= 1080) 12_000_000 else 6_000_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }
                codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec.start()
            } catch (e: Exception) {
                runCatching { codec.release() }; runCatching { muxer.release() }; bmp.recycle(); file.delete(); throw e
            }
        }

        fun frame(draw: (Canvas) -> Unit) {
            draw(canvas)
            bmp.getPixels(argb, 0, w, 0, 0, w, h)
            val idx = inputIndex()
            val img = codec.getInputImage(idx) ?: error("The video encoder gave no input image")
            writeYuv(img)
            codec.queueInputBuffer(idx, 0, w * h * 3 / 2, frames * 1_000_000L / FPS, 0)
            frames++
            drain(false)
        }

        private fun inputIndex(): Int {
            repeat(500) {
                val i = codec.dequeueInputBuffer(10_000L)
                if (i >= 0) return i
                drain(false)
            }
            error("The video encoder stopped responding")
        }

        /** ARGB -> YUV 4:2:0 (BT.601, limited range), honouring each plane's row and pixel stride. */
        private fun writeYuv(img: android.media.Image) {
            val (yp, up, vp) = img.planes
            val yBuf = yp.buffer; val uBuf = up.buffer; val vBuf = vp.buffer
            for (y in 0 until h) {
                val o = y * w
                for (x in 0 until w) {
                    val c = argb[o + x]
                    val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                    yRow[x] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
                }
                yBuf.position(y * yp.rowStride); yBuf.put(yRow, 0, w)
            }
            val cw = w / 2
            for (cy in 0 until h / 2) {
                val o = cy * 2 * w
                for (cx in 0 until cw) {
                    // Average the 2x2 block for smoother colour edges.
                    val i = o + cx * 2
                    val c0 = argb[i]; val c1 = argb[i + 1]; val c2 = argb[i + w]; val c3 = argb[i + w + 1]
                    val r = (((c0 shr 16) and 0xFF) + ((c1 shr 16) and 0xFF) + ((c2 shr 16) and 0xFF) + ((c3 shr 16) and 0xFF)) shr 2
                    val g = (((c0 shr 8) and 0xFF) + ((c1 shr 8) and 0xFF) + ((c2 shr 8) and 0xFF) + ((c3 shr 8) and 0xFF)) shr 2
                    val b = ((c0 and 0xFF) + (c1 and 0xFF) + (c2 and 0xFF) + (c3 and 0xFF)) shr 2
                    uRow[cx] = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte()
                    vRow[cx] = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte()
                }
                putChroma(uBuf, up, cy, uRow, cw)
                putChroma(vBuf, vp, cy, vRow, cw)
            }
        }

        private fun putChroma(buf: java.nio.ByteBuffer, plane: android.media.Image.Plane, row: Int, data: ByteArray, n: Int) {
            val base = row * plane.rowStride
            if (plane.pixelStride == 1) { buf.position(base); buf.put(data, 0, n) }
            else { val ps = plane.pixelStride; val lim = buf.limit(); for (x in 0 until n) { val at = base + x * ps; if (at < lim) buf.put(at, data[x]) } }
        }

        private fun drain(end: Boolean) {
            if (end) {
                val i = inputIndex()
                codec.queueInputBuffer(i, 0, 0, frames * 1_000_000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            var idle = 0
            while (true) {
                val idx = codec.dequeueOutputBuffer(info, if (end) 10_000L else 0L)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> { if (!end || ++idle > 500) return }
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start(); muxing = true }
                    idx < 0 -> Unit
                    else -> {
                        val buf = codec.getOutputBuffer(idx)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && muxing && buf != null) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info); written++
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        fun finish() {
            drain(true)
            runCatching { codec.stop() }; codec.release(); bmp.recycle()
            if (muxing) muxer.stop()
            muxer.release()
            check(written > 0) { "The video encoder produced no frames" }
        }

        fun abort() { runCatching { codec.stop() }; runCatching { codec.release() }; runCatching { if (muxing) muxer.stop() }; runCatching { muxer.release() }; bmp.recycle() }
    }
}
