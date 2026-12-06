package com.fitdecoded.india.backup

import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Renders dark-theme or transparent FitDecoded social cards/stickers (Poppins) and launches the system Share sheet. */
class ShareCardExporter(private val context: Context) {

    enum class CardStyle(val label: String) {
        FEED_4_5("4:5 Card"),
        STORY_9_16("9:16 Story"),
        STICKER_TRANSPARENT("Sticker"),
    }

    data class ShareCardData(
        val title: String,
        val dateLabel: String,
        val durationMin: Int,
        val totalSets: Int,
        val totalVolumeKg: Double,
        val prHighlight: String? = null,
        val prCount: Int = 0,
        val streakDays: Int = 0,
        val exercises: List<String> = emptyList(),
        val useImperial: Boolean = false,
        val style: CardStyle = CardStyle.FEED_4_5,
    )

    suspend fun shareSession(
        s: WorkoutSession,
        sets: List<SetRow>,
        style: CardStyle = CardStyle.FEED_4_5,
        prCount: Int = 0,
    ): Result<Unit> {
        val unitSys = runCatching { context.container.settings.current().unitSystem }.getOrNull()
        val imperial = Units.isImperial(unitSys)
        val working = sets.filter { !TrainingMath.isWarmupRow(it) }
        val durationMin = (s.accumulatedActiveMs / 60_000L).toInt().coerceAtLeast(1)
        val volKg = TrainingMath.volume(sets)
        val grouped = sets.groupBy { it.exerciseId }.map { (_, rows) ->
            val top = rows.filter { !TrainingMath.isWarmupRow(it) }.maxByOrNull { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
                ?: rows.first()
            val topTxt = when {
                top.weightKg != null && top.reps != null -> {
                    val wTxt = Units.fmtWeight(top.weightKg, unitSys)
                    " · best $wTxt × ${top.reps}"
                }
                top.reps != null -> " · ${top.reps} reps"
                top.durationSec != null -> " · ${top.durationSec}s"
                else -> ""
            }
            "${rows.first().exerciseName} (${rows.size} sets$topTxt)"
        }
        val bestSet = working.mapNotNull { r ->
            val e1rm = TrainingMath.estimated1rmWithRpe(r.weightKg ?: 0.0, r.reps ?: 0, r.rpe) ?: return@mapNotNull null
            r to e1rm
        }.maxByOrNull { it.second }
        val prLine = bestSet?.let { (r, e1rm) ->
            val eTxt = Units.fmtWeight(e1rm, unitSys)
            "${r.exerciseName} est. 1RM $eTxt"
        }
        return shareWorkoutCard(
            context,
            ShareCardData(
                title = s.name,
                dateLabel = Dates.fmtDow(s.epochDay),
                durationMin = durationMin,
                totalSets = working.size,
                totalVolumeKg = volKg,
                prHighlight = prLine,
                prCount = prCount,
                exercises = grouped,
                useImperial = imperial,
                style = style,
            ),
        )
    }

    suspend fun sharePrRecord(
        exerciseName: String,
        records: List<Pair<String, String>>,
        achievedDateLabel: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fonts = loadFonts(context)
            val bmp = renderMilestoneBitmap(
                badge = "NEW PERSONAL RECORD",
                headline = exerciseName,
                subline = achievedDateLabel,
                rows = records,
                footer = "Natural strength tracked · FitDecoded India",
                fonts = fonts,
            )
            shareBitmap(context, bmp, "fitdecoded_pr", "$exerciseName PR · FitDecoded India", "Share personal record")
        }
    }

    suspend fun shareStreakMilestone(
        title: String,
        headline: String,
        rows: List<Pair<String, String>>,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fonts = loadFonts(context)
            val bmp = renderMilestoneBitmap(
                badge = title.uppercase(),
                headline = headline,
                subline = Dates.fmtDow(Dates.today()),
                rows = rows,
                footer = "Daily discipline · FitDecoded India",
                fonts = fonts,
            )
            shareBitmap(context, bmp, "fitdecoded_streak", "$headline · FitDecoded India", "Share achievement")
        }
    }

    suspend fun shareTransformation(
        beforePath: String,
        afterPath: String,
        pose: String,
        beforeLabel: String,
        afterLabel: String,
        daysApart: Int,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fonts = loadFonts(context)
            val w = 1080
            val h = 1350
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            drawBackdrop(c, w, h)

            val brandPaint = paint(fonts.bold, "#B6FF4D", 32f, letterSpacing = 0.08f)
            c.drawText("FITDECODED TRANSFORMATION", 72f, 108f, brandPaint)
            val subPaint = paint(fonts.semi, "#F4F7FA", 52f)
            c.drawText("${pose.replaceFirstChar { it.uppercase() }} · $daysApart Days Apart", 72f, 178f, subPaint)

            val cardTop = 230f
            val cardBottom = 1140f
            val slotW = 450f
            drawPhotoSlot(c, beforePath, RectF(72f, cardTop, 72f + slotW, cardBottom), "BEFORE", beforeLabel, fonts)
            drawPhotoSlot(c, afterPath, RectF(w - 72f - slotW, cardTop, w - 72f, cardBottom), "AFTER", afterLabel, fonts)

            val footPaint = paint(fonts.reg, "#8F9BA8", 28f)
            c.drawText("Private local-first tracking · FitDecoded India", 72f, 1256f, footPaint)
            shareBitmap(context, bmp, "fitdecoded_compare", "$daysApart-day transformation · FitDecoded India", "Share comparison")
        }
    }

    private data class Fonts(val bold: Typeface, val semi: Typeface, val reg: Typeface)

    companion object {
        internal fun dimensionsForStyle(style: CardStyle): Pair<Int, Int> = when (style) {
            CardStyle.FEED_4_5 -> 1080 to 1350
            CardStyle.STORY_9_16 -> 1080 to 1920
            CardStyle.STICKER_TRANSPARENT -> 1080 to 1080
        }

        internal fun prHeadline(prCount: Int, prHighlight: String?): String? = when {
            prCount > 0 && prHighlight != null -> "★ $prCount NEW PR${if (prCount > 1) "S" else ""} · $prHighlight"
            prCount > 0 -> "★ $prCount NEW PERSONAL RECORD${if (prCount > 1) "S" else ""}!"
            prHighlight != null -> "★ TOP ESTIMATE · $prHighlight"
            else -> null
        }

        suspend fun shareWorkoutCard(context: Context, data: ShareCardData): Result<Unit> = withContext(Dispatchers.IO) {
            runCatching {
                val fonts = loadFonts(context)
                val bmp = when (data.style) {
                    CardStyle.STICKER_TRANSPARENT -> renderStickerBitmap(data, fonts)
                    CardStyle.FEED_4_5, CardStyle.STORY_9_16 -> renderWorkoutBitmap(data, fonts)
                }
                shareBitmap(context, bmp, "fitdecoded_workout", "${data.title} · ${data.dateLabel} · FitDecoded India", "Share workout summary")
            }
        }

        private suspend fun shareBitmap(context: Context, bmp: Bitmap, prefix: String, shareText: String, chooserTitle: String) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 95, out) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        private fun loadFonts(ctx: Context): Fonts {
            val reg = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_regular) }.getOrNull() ?: Typeface.DEFAULT
            val semi = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_semibold) }.getOrNull() ?: Typeface.create(reg, Typeface.BOLD)
            val bold = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_bold) }.getOrNull() ?: Typeface.create(reg, Typeface.BOLD)
            return Fonts(bold = bold, semi = semi, reg = reg)
        }

        private fun paint(tf: Typeface, hex: String, size: Float, letterSpacing: Float = 0f) = Paint().apply {
            color = Color.parseColor(hex)
            textSize = size
            typeface = tf
            this.letterSpacing = letterSpacing
            isAntiAlias = true
        }

        private fun drawBackdrop(c: Canvas, w: Int, h: Int) {
            val bgPaint = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.parseColor("#0B0E11"), Color.parseColor("#131A22"), Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            c.drawCircle(w * 0.85f, h * 0.14f, 360f, Paint().apply { color = Color.parseColor("#18B6FF4D"); isAntiAlias = true })
            c.drawCircle(w * 0.15f, h * 0.86f, 260f, Paint().apply { color = Color.parseColor("#124FD1FF"); isAntiAlias = true })
        }

        private fun renderWorkoutBitmap(d: ShareCardData, fonts: Fonts): Bitmap {
            val (w, h) = dimensionsForStyle(d.style)
            val story = d.style == CardStyle.STORY_9_16
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            drawBackdrop(c, w, h)

            val cardPaint = Paint().apply { color = Color.parseColor("#14191F"); isAntiAlias = true }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#242D37"); style = Paint.Style.STROKE; strokeWidth = 3f; isAntiAlias = true
            }

            val topMargin = if (story) 210f else 128f
            c.drawText("FITDECODED INDIA", 88f, topMargin, paint(fonts.bold, "#B6FF4D", 34f, letterSpacing = 0.08f))
            c.drawText(d.dateLabel, 88f, topMargin + 56f, paint(fonts.reg, "#8F9BA8", 34f))
            c.drawText(d.title.take(24), 88f, topMargin + 158f, paint(fonts.bold, "#F4F7FA", 66f))

            val volValue = if (d.useImperial) "${Units.kgToDisplay(d.totalVolumeKg, "imperial").fmt0()} lb" else "${d.totalVolumeKg.fmt0()} kg"
            val stats = listOf("DURATION" to "${d.durationMin} min", "SETS" to "${d.totalSets}", "VOLUME" to volValue)
            val tileTop = topMargin + 220f
            val tileBottom = tileTop + 172f
            val tileW = (w - 176f - 36f) / 3f
            val kpiLabelPaint = paint(fonts.reg, "#8F9BA8", 24f)
            val kpiValPaint = paint(fonts.bold, "#B6FF4D", 44f)
            stats.forEachIndexed { idx, (label, value) ->
                val left = 88f + idx * (tileW + 18f)
                val rect = RectF(left, tileTop, left + tileW, tileBottom)
                c.drawRoundRect(rect, 28f, 28f, cardPaint)
                c.drawRoundRect(rect, 28f, 28f, borderPaint)
                c.drawText(label, left + 26f, tileTop + 60f, kpiLabelPaint)
                c.drawText(value, left + 26f, tileTop + 126f, kpiValPaint)
            }

            var y = tileBottom + 56f
            prHeadline(d.prCount, d.prHighlight)?.let { pr ->
                val prRect = RectF(88f, y, w - 88f, y + 104f)
                c.drawRoundRect(prRect, 24f, 24f, Paint().apply { color = Color.parseColor("#24B6FF4D"); isAntiAlias = true })
                c.drawRoundRect(prRect, 24f, 24f, Paint().apply { color = Color.parseColor("#66B6FF4D"); style = Paint.Style.STROKE; strokeWidth = 2f; isAntiAlias = true })
                c.drawText(pr.take(44), 120f, y + 64f, paint(fonts.bold, "#B6FF4D", 32f))
                y += 144f
            }

            val listBottom = if (story) h - 220f else h - 165f
            val listRect = RectF(88f, y, w - 88f, listBottom)
            c.drawRoundRect(listRect, 32f, 32f, cardPaint)
            c.drawRoundRect(listRect, 32f, 32f, borderPaint)

            c.drawText("SESSION BREAKDOWN", 128f, y + 64f, paint(fonts.semi, "#8F9BA8", 26f, letterSpacing = 0.06f))
            val exPaint = paint(fonts.reg, "#F4F7FA", 34f)
            var rowY = y + 128f
            val maxRows = if (story) 10 else 6
            d.exercises.take(maxRows).forEach { line ->
                if (rowY + 32f < listBottom - 24f) {
                    c.drawText(line.take(44), 128f, rowY, exPaint)
                    rowY += if (story) 78f else 66f
                }
            }

            val footY = if (story) h - 130f else h - 80f
            c.drawText("Private & local-first · Tracked with FitDecoded", 88f, footY, paint(fonts.reg, "#657280", 28f))
            return bmp
        }

        private fun renderStickerBitmap(d: ShareCardData, fonts: Fonts): Bitmap {
            val (w, h) = dimensionsForStyle(CardStyle.STICKER_TRANSPARENT)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.TRANSPARENT)

            val panelRect = RectF(72f, 210f, w - 72f, 870f)
            c.drawRoundRect(panelRect, 48f, 48f, Paint().apply { color = Color.parseColor("#DD0E1319"); isAntiAlias = true })
            c.drawRoundRect(panelRect, 48f, 48f, Paint().apply { color = Color.parseColor("#B6FF4D"); style = Paint.Style.STROKE; strokeWidth = 5f; isAntiAlias = true })

            c.drawText("FITDECODED INDIA", 124f, 304f, paint(fonts.bold, "#B6FF4D", 32f, letterSpacing = 0.09f))
            c.drawText(d.title.take(22), 124f, 392f, paint(fonts.bold, "#FFFFFF", 62f))
            c.drawText(d.dateLabel, 124f, 452f, paint(fonts.reg, "#B0BAC5", 32f))

            val volValue = if (d.useImperial) "${Units.kgToDisplay(d.totalVolumeKg, "imperial").fmt0()} lb" else "${d.totalVolumeKg.fmt0()} kg"
            val cols = listOf("TIME" to "${d.durationMin} min", "SETS" to "${d.totalSets}", "VOLUME" to volValue)
            cols.forEachIndexed { i, (lbl, v) ->
                val x = 124f + i * 285f
                c.drawText(lbl, x, 558f, paint(fonts.reg, "#8F9BA8", 26f))
                c.drawText(v, x, 620f, paint(fonts.bold, "#B6FF4D", 50f))
            }
            prHeadline(d.prCount, d.prHighlight)?.let { pr ->
                c.drawText(pr.take(42), 124f, 738f, paint(fonts.semi, "#FFFFFF", 32f))
            }
            c.drawText("Zero ads · On-device fitness tracker", 124f, 818f, paint(fonts.reg, "#8F9BA8", 26f))
            return bmp
        }

        private fun renderMilestoneBitmap(
            badge: String,
            headline: String,
            subline: String,
            rows: List<Pair<String, String>>,
            footer: String,
            fonts: Fonts,
        ): Bitmap {
            val w = 1080
            val h = 1350
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            drawBackdrop(c, w, h)

            val pill = RectF(88f, 118f, 640f, 184f)
            c.drawRoundRect(pill, 28f, 28f, Paint().apply { color = Color.parseColor("#24B6FF4D"); isAntiAlias = true })
            c.drawText(badge.take(28), 118f, 162f, paint(fonts.bold, "#B6FF4D", 28f, letterSpacing = 0.08f))

            c.drawText(headline.take(24), 88f, 290f, paint(fonts.bold, "#F4F7FA", 64f))
            c.drawText(subline, 88f, 356f, paint(fonts.reg, "#8F9BA8", 34f))

            val cardPaint = Paint().apply { color = Color.parseColor("#14191F"); isAntiAlias = true }
            val borderPaint = Paint().apply { color = Color.parseColor("#242D37"); style = Paint.Style.STROKE; strokeWidth = 3f; isAntiAlias = true }
            val listRect = RectF(88f, 430f, w - 88f, 1140f)
            c.drawRoundRect(listRect, 34f, 34f, cardPaint)
            c.drawRoundRect(listRect, 34f, 34f, borderPaint)

            var y = 528f
            rows.take(5).forEach { (lbl, value) ->
                c.drawText(lbl.uppercase(), 132f, y, paint(fonts.reg, "#8F9BA8", 28f))
                c.drawText(value, 132f, y + 54f, paint(fonts.bold, "#B6FF4D", 48f))
                y += 126f
            }
            c.drawText(footer, 88f, 1265f, paint(fonts.reg, "#657280", 28f))
            return bmp
        }

        private fun drawPhotoSlot(c: Canvas, path: String, rect: RectF, tag: String, dateLabel: String, fonts: Fonts) {
            c.drawRoundRect(rect, 28f, 28f, Paint().apply { color = Color.parseColor("#14191F"); isAntiAlias = true })
            val decoded = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            if (decoded != null) {
                val save = c.save()
                val clipPath = Path().apply { addRoundRect(rect, 28f, 28f, Path.Direction.CW) }
                c.clipPath(clipPath)
                val scale = maxOf(rect.width() / decoded.width, rect.height() / decoded.height)
                val dw = decoded.width * scale
                val dh = decoded.height * scale
                val dx = rect.centerX() - dw / 2f
                val dy = rect.centerY() - dh / 2f
                c.drawBitmap(decoded, null, RectF(dx, dy, dx + dw, dy + dh), Paint().apply { isFilterBitmap = true; isAntiAlias = true })
                decoded.recycle()
                c.restoreToCount(save)
            }
            val badgeRect = RectF(rect.left + 20f, rect.top + 20f, rect.left + 178f, rect.top + 72f)
            c.drawRoundRect(badgeRect, 18f, 18f, Paint().apply { color = Color.parseColor("#CC0B0E11"); isAntiAlias = true })
            c.drawText(tag, rect.left + 38f, rect.top + 56f, paint(fonts.bold, "#B6FF4D", 26f, letterSpacing = 0.06f))

            val footRect = RectF(rect.left, rect.bottom - 74f, rect.right, rect.bottom)
            c.drawRoundRect(footRect, 20f, 20f, Paint().apply { color = Color.parseColor("#CC0B0E11"); isAntiAlias = true })
            c.drawText(dateLabel, rect.left + 22f, rect.bottom - 26f, paint(fonts.semi, "#F4F7FA", 28f))
        }
    }
}
