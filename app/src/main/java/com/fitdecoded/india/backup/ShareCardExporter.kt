package com.fitdecoded.india.backup

import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Renders a dark-theme FitDecoded workout summary PNG and launches the system Share sheet. */
class ShareCardExporter(private val context: Context) {

    data class ShareCardData(
        val title: String,
        val dateLabel: String,
        val durationMin: Int,
        val totalSets: Int,
        val totalVolumeKg: Double,
        val prHighlight: String? = null,
        val exercises: List<String> = emptyList(),
        val useImperial: Boolean = false,
    )

    suspend fun shareSession(s: WorkoutSession, sets: List<SetRow>): Result<Unit> {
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
                exercises = grouped,
                useImperial = imperial,
            ),
        )
    }

    companion object {
        suspend fun shareWorkoutCard(context: Context, data: ShareCardData): Result<Unit> = withContext(Dispatchers.IO) {
            runCatching {
                val bmp = renderBitmap(data)
                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                val file = File(dir, "fitdecoded_workout_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 95, out) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "${data.title} · ${data.dateLabel} · FitDecoded India")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(Intent.createChooser(intent, "Share workout summary").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }

        private fun renderBitmap(d: ShareCardData): Bitmap {
            val w = 1080
            val h = 1350
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)

            val bgPaint = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.parseColor("#0B0E11"), Color.parseColor("#131A22"), Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            val accentGlow = Paint().apply {
                color = Color.parseColor("#18B6FF4D")
                isAntiAlias = true
            }
            c.drawCircle(920f, 200f, 340f, accentGlow)

            val cardPaint = Paint().apply {
                color = Color.parseColor("#14191F")
                isAntiAlias = true
            }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#242D37")
                style = Paint.Style.STROKE
                strokeWidth = 3f
                isAntiAlias = true
            }

            val brandPaint = Paint().apply {
                color = Color.parseColor("#B6FF4D")
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                letterSpacing = 0.08f
                isAntiAlias = true
            }
            c.drawText("FITDECODED INDIA", 88f, 128f, brandPaint)

            val datePaint = Paint().apply {
                color = Color.parseColor("#8F9BA8")
                textSize = 34f
                isAntiAlias = true
            }
            c.drawText(d.dateLabel, 88f, 184f, datePaint)

            val titlePaint = Paint().apply {
                color = Color.parseColor("#F4F7FA")
                textSize = 68f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            c.drawText(d.title.take(24), 88f, 286f, titlePaint)

            val volValue = if (d.useImperial) "${Units.kgToDisplay(d.totalVolumeKg, "imperial").fmt0()} lb" else "${d.totalVolumeKg.fmt0()} kg"
            val stats = listOf(
                "DURATION" to "${d.durationMin} min",
                "SETS" to "${d.totalSets}",
                "VOLUME" to volValue,
            )
            val tileW = (w - 176f - 36f) / 3f
            val kpiLabelPaint = Paint().apply { color = Color.parseColor("#8F9BA8"); textSize = 26f; isAntiAlias = true }
            val kpiValPaint = Paint().apply {
                color = Color.parseColor("#B6FF4D"); textSize = 46f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            }
            stats.forEachIndexed { idx, (label, value) ->
                val left = 88f + idx * (tileW + 18f)
                val rect = RectF(left, 350f, left + tileW, 520f)
                c.drawRoundRect(rect, 28f, 28f, cardPaint)
                c.drawRoundRect(rect, 28f, 28f, borderPaint)
                c.drawText(label, left + 28f, 412f, kpiLabelPaint)
                c.drawText(value, left + 28f, 476f, kpiValPaint)
            }

            var y = 585f
            d.prHighlight?.let { pr ->
                val prBg = Paint().apply { color = Color.parseColor("#1FB6FF4D"); isAntiAlias = true }
                val prRect = RectF(88f, y, w - 88f, y + 104f)
                c.drawRoundRect(prRect, 24f, 24f, prBg)
                val prPaint = Paint().apply {
                    color = Color.parseColor("#B6FF4D"); textSize = 34f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
                }
                c.drawText("★ TOP ESTIMATE · ${pr.take(40)}", 122f, y + 64f, prPaint)
                y += 145f
            }

            val listRect = RectF(88f, y, w - 88f, 1180f)
            c.drawRoundRect(listRect, 32f, 32f, cardPaint)
            c.drawRoundRect(listRect, 32f, 32f, borderPaint)

            val secPaint = Paint().apply { color = Color.parseColor("#8F9BA8"); textSize = 28f; isAntiAlias = true }
            c.drawText("SESSION BREAKDOWN", 128f, y + 64f, secPaint)

            val exPaint = Paint().apply { color = Color.parseColor("#F4F7FA"); textSize = 36f; isAntiAlias = true }
            var rowY = y + 130f
            d.exercises.take(7).forEach { line ->
                c.drawText(line.take(46), 128f, rowY, exPaint)
                rowY += 68f
            }

            val footPaint = Paint().apply { color = Color.parseColor("#657280"); textSize = 28f; isAntiAlias = true }
            c.drawText("Private & local-first · Tracked with FitDecoded", 88f, 1270f, footPaint)

            return bmp
        }
    }
}
