package com.fitdecoded.india.backup

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.DailyLog
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.util.Dates
import java.io.OutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draws the progress report as a designed A4 PDF: a one-page summary (headline cards, calories-by-day
 * chart, macro split, training and lifestyle panels) followed by a day-by-day log laid out as tables.
 * Uses only the figures already in [Analytics.Report]; anything missing is shown as "no data", never invented.
 */
class ReportPdf(private val r: Analytics.Report, private val title: String, private val unitSys: String?) {

    private object C {
        const val CHARCOAL = 0xFF101719.toInt()
        const val LIME = 0xFFB8F36B.toInt()
        const val GREEN = 0xFF2F6B00.toInt()
        const val TEAL = 0xFF006E50.toInt()
        const val CARBS = 0xFF11679A.toInt()
        const val FAT = 0xFF8D5700.toInt()
        const val FIBRE = 0xFF6B3AA8.toInt()
        const val TEXT = 0xFF101719.toInt()
        const val MUTED = 0xFF394745.toInt()
        const val FAINT = 0xFF6B7A76.toInt()
        const val BORDER = 0xFFD9E2DE.toInt()
        const val TILE = 0xFFF1F5F3.toInt()
        const val STRIP = 0xFFE6EEE9.toInt()
        const val BAND = 0xFFDFF5C4.toInt()
        const val SLATE = 0xFF9AA8A4.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val HEADER_SUB = 0xFFC9D4D3.toInt()
    }

    private val w = 595
    private val h = 842
    private val m = 36f
    private val right = w - m
    private val cw = w - 2 * m
    private val bottomLimit = h - 46f

    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var pageNo = 0
    private var y = 0f
    private val cv: Canvas get() = page!!.canvas

    private val bold: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private fun p(size: Float, color: Int = C.TEXT, isBold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; textAlign = align
            typeface = if (isBold) bold else Typeface.DEFAULT
        }
    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    private fun stroke(color: Int, width: Float = 0.6f) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = width }

    private val periodText = "${Dates.fmtDay(r.from)} – ${Dates.fmtDay(r.to)}"
    private val wUnit = Units.weightUnit(unitSys)

    // ---------- formatting helpers ----------
    private fun n0(v: Double) = String.format(Locale.US, "%,d", v.roundToInt())
    private fun n0(v: Int) = String.format(Locale.US, "%,d", v)
    private fun weight(kg: Double) = Units.fmtWeight(kg, unitSys)
    private fun mass(kg: Double) = "${n0(Units.kgToDisplay(kg, unitSys))} $wUnit"
    private fun liftWeight(kg: Double): String {
        val v = Units.kgToDisplay(kg, unitSys)
        val s = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
        return "$s $wUnit"
    }

    private fun ellipsize(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var t = text
        while (t.isNotEmpty() && paint.measureText("$t…") > maxW) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }

    private fun text(s: String, x: Float, yy: Float, paint: Paint) = cv.drawText(s, x, yy, paint)
    private fun hline(x1: Float, x2: Float, yy: Float, color: Int = C.BORDER) = cv.drawLine(x1, yy, x2, yy, stroke(color))
    private fun round(l: Float, t: Float, rr: Float, b: Float, radius: Float, paint: Paint) = cv.drawRoundRect(RectF(l, t, rr, b), radius, radius, paint)

    // ---------- pages ----------
    private fun finishPage() {
        page?.let { pg ->
            val c = pg.canvas
            c.drawLine(m, h - 32f, right, h - 32f, stroke(C.BORDER))
            c.drawText("FITDECODED · Developed by VERIQON TECHNOLOGIES", m, h - 20f, p(7.5f, C.FAINT))
            c.drawText("Page $pageNo", right, h - 20f, p(7.5f, C.FAINT, align = Paint.Align.RIGHT))
            doc.finishPage(pg)
        }
        page = null
    }

    private var continuation: (() -> Unit)? = null

    private fun newPage() {
        finishPage()
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
        if (pageNo > 1) {
            text("FITDECODED", m, 30f, p(8f, C.TEXT, true))
            text("$title · $periodText", m + 58f, 30f, p(8f, C.FAINT))
            hline(m, right, 38f)
            y = 58f
            continuation?.invoke()
        }
    }

    private fun ensure(space: Float) { if (y + space > bottomLimit) newPage() }

    private fun sectionTitle(label: String, x: Float = m, yy: Float = y): Float {
        cv.drawRect(x, yy - 9f, x + 3f, yy + 1f, fill(C.GREEN))
        text(label, x + 9f, yy, p(11f, C.TEXT, true))
        return yy + 16f
    }

    // ---------- summary page ----------
    private fun header() {
        cv.drawRect(0f, 0f, w.toFloat(), 104f, fill(C.CHARCOAL))
        cv.drawRect(0f, 104f, w.toFloat(), 107f, fill(C.LIME))
        text("FIT", m, 44f, p(22f, C.LIME, true))
        text("DECODED", m + p(22f, isBold = true).measureText("FIT"), 44f, p(22f, C.WHITE, true))
        text(title, m, 64f, p(11f, C.HEADER_SUB))
        text(periodText, right, 44f, p(13f, C.WHITE, true, Paint.Align.RIGHT))
        text("Generated ${Dates.fmtDay(Dates.today())}", right, 62f, p(8.5f, C.HEADER_SUB, align = Paint.Align.RIGHT))
        text("All figures come from your recorded data. Nutrition values may include estimates. Not medical advice.", m, 90f, p(7.5f, C.HEADER_SUB))
        y = 132f
    }

    private class Kpi(val label: String, val value: String, val unit: String, val line1: String, val line2: String)

    private fun kpiCards() {
        val wt = r.weight; val nu = r.nutrition; val wo = r.workouts
        val wtUnit = wUnit
        val toGo = if (wt.current != null && wt.target != null) {
            val d = Units.kgToDisplay(wt.target - wt.current.weightKg, unitSys)
            if (kotlin.math.abs(d) < 0.05) "Target reached" else "${String.format(Locale.US, "%.1f", kotlin.math.abs(d))} $wtUnit to target"
        } else wt.target?.let { "Target ${weight(it)}" } ?: "No target set"
        val cards = listOf(
            Kpi("WEIGHT", wt.current?.let { Units.fmtWeight(it.weightKg, unitSys, withUnit = false) } ?: "—", if (wt.current != null) wtUnit else "",
                wt.netChange?.let { "${Units.fmtSignedWeight(it, unitSys)} this period" } ?: "Not enough entries", toGo),
            Kpi("AVG CALORIES", nu.avgKcal?.let { n0(it) } ?: "—", if (nu.avgKcal != null) "kcal/day" else "",
                if (nu.daysLogged > 0) "${nu.daysLogged} day${if (nu.daysLogged == 1) "" else "s"} logged" else "No food logged",
                if (nu.calorieMin != null && nu.daysLogged > 0) "On target ${nu.calorieTargetDays} of ${nu.daysLogged} days" else ""),
            Kpi("AVG PROTEIN", nu.avgProtein?.let { n0(it) } ?: "—", if (nu.avgProtein != null) "g/day" else "",
                nu.proteinTarget?.let { "Target $it g/day" } ?: "",
                if (nu.proteinTarget != null && nu.daysLogged > 0) "Hit ${nu.proteinTargetDays} of ${nu.daysLogged} days" else ""),
            Kpi("TRAINING", n0(wo.sessions), if (wo.sessions == 1) "session" else "sessions",
                if (wo.sessions > 0) "${n0(wo.totalSets)} sets · ${n0(wo.totalReps)} reps" else "No workouts",
                if (wo.totalVolume > 0) "${mass(wo.totalVolume)} lifted" else ""),
        )
        val gap = 10f
        val cardW = (cw - gap * 3) / 4
        val top = y; val bottom = y + 76f
        cards.forEachIndexed { i, k ->
            val x = m + i * (cardW + gap)
            round(x, top, x + cardW, bottom, 8f, fill(C.TILE))
            text(k.label, x + 10f, top + 16f, p(7.5f, C.FAINT, true))
            val vp = p(20f, C.TEXT, true)
            text(k.value, x + 10f, top + 40f, vp)
            if (k.unit.isNotEmpty()) text(k.unit, x + 13f + vp.measureText(k.value), top + 40f, p(8.5f, C.MUTED))
            val sp = p(7.8f, C.MUTED)
            text(ellipsize(k.line1, sp, cardW - 20f), x + 10f, top + 55f, sp)
            text(ellipsize(k.line2, sp, cardW - 20f), x + 10f, top + 66f, sp)
        }
        y = bottom + 26f
    }

    private fun caloriesChart(x: Float, top: Float, width: Float): Float {
        var yy = sectionTitle("Calories by day", x, top)
        val nu = r.nutrition
        val byDay = nu.days.associateBy { it.epochDay }
        val days = (r.from..r.to).toList()
        val chartTop = yy + 6f
        val chartH = 112f
        val base = chartTop + chartH
        val maxVal = max((nu.days.maxOfOrNull { it.kcal } ?: 0.0), (nu.calorieMax ?: 0).toDouble()).coerceAtLeast(500.0) * 1.12
        fun yOf(v: Double) = (base - (v / maxVal) * chartH).toFloat()

        // gridlines
        val step = listOf(250, 500, 1000, 2000).first { maxVal / it <= 5 }
        var g = step
        while (g < maxVal) {
            hline(x + 26f, x + width, yOf(g.toDouble()), 0xFFEDF1EF.toInt())
            text(n0(g), x + 22f, yOf(g.toDouble()) + 2.5f, p(6.5f, C.FAINT, align = Paint.Align.RIGHT))
            g += step
        }
        val plotL = x + 30f
        val plotW = width - 30f
        if (nu.calorieMin != null && nu.calorieMax != null) {
            cv.drawRect(plotL - 4f, yOf(nu.calorieMax.toDouble()), x + width, yOf(nu.calorieMin.toDouble()), fill(C.BAND))
        }
        hline(x + 26f, x + width, base, C.SLATE)
        val slot = plotW / days.size
        val barW = (slot * 0.56f).coerceAtMost(30f)
        val showValues = days.size <= 10
        val labelEvery = if (days.size <= 10) 1 else if (days.size <= 16) 2 else 4
        days.forEachIndexed { i, d ->
            val cx = plotL + slot * i + slot / 2
            val dn = byDay[d]
            if (dn != null && dn.kcal > 0) {
                val inRange = nu.calorieMin != null && nu.calorieMax != null && dn.kcal >= nu.calorieMin && dn.kcal <= nu.calorieMax
                round(cx - barW / 2, yOf(dn.kcal), cx + barW / 2, base, 2.5f, fill(if (inRange) C.GREEN else C.SLATE))
                cv.drawRect(cx - barW / 2, base - 3f, cx + barW / 2, base, fill(if (inRange) C.GREEN else C.SLATE))
                if (showValues) text(n0(dn.kcal), cx, yOf(dn.kcal) - 4f, p(7f, C.MUTED, true, Paint.Align.CENTER))
            } else if (showValues) {
                text("no log", cx, base - 4f, p(6.5f, C.FAINT, align = Paint.Align.CENTER))
            }
            if (i % labelEvery == 0) {
                val date = Dates.date(d)
                val lbl = if (days.size <= 10) date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()) else ""
                if (lbl.isNotEmpty()) text(lbl, cx, base + 11f, p(7f, C.MUTED, true, Paint.Align.CENTER))
                text(date.dayOfMonth.toString(), cx, base + (if (lbl.isNotEmpty()) 20f else 11f), p(7f, C.FAINT, align = Paint.Align.CENTER))
            }
        }
        yy = base + 32f
        // legend
        var lx = x
        if (nu.calorieMin != null && nu.calorieMax != null) {
            cv.drawRect(lx, yy - 6f, lx + 10f, yy + 1f, fill(C.BAND)); lx += 14f
            val t = "Target ${n0(nu.calorieMin)}–${n0(nu.calorieMax)} kcal"
            text(t, lx, yy, p(7f, C.MUTED)); lx += p(7f).measureText(t) + 12f
            round(lx, yy - 6f, lx + 7f, yy + 1f, 1.5f, fill(C.GREEN)); lx += 11f
            text("In range", lx, yy, p(7f, C.MUTED)); lx += p(7f).measureText("In range") + 12f
            round(lx, yy - 6f, lx + 7f, yy + 1f, 1.5f, fill(C.SLATE)); lx += 11f
            text("Outside range", lx, yy, p(7f, C.MUTED))
        } else text("Set a calorie target in the app to see your target range here.", lx, yy, p(7f, C.FAINT))
        return yy + 8f
    }

    private fun macroPanel(x: Float, top: Float, width: Float): Float {
        var yy = sectionTitle("Average macros", x, top)
        val nu = r.nutrition
        if (nu.daysLogged == 0) { text("No food logged in this period.", x, yy + 10f, p(9f, C.MUTED)); return yy + 20f }
        val pr = nu.avgProtein!!; val cb = nu.avgCarbs!!; val ft = nu.avgFat!!
        val kP = pr * 4; val kC = cb * 4; val kF = ft * 9
        val tot = (kP + kC + kF).coerceAtLeast(1.0)
        yy += 6f
        // stacked bar
        var bx = x
        val barH = 12f
        listOf(kP to C.TEAL, kC to C.CARBS, kF to C.FAT).forEach { (k, col) ->
            val segW = (k / tot * width).toFloat()
            cv.drawRect(bx, yy, bx + segW, yy + barH, fill(col)); bx += segW
        }
        yy += barH + 20f
        val rows = listOf(
            Triple("Protein", pr, C.TEAL) to "${(kP / tot * 100).roundToInt()}%",
            Triple("Carbs", cb, C.CARBS) to "${(kC / tot * 100).roundToInt()}%",
            Triple("Fat", ft, C.FAT) to "${(kF / tot * 100).roundToInt()}%",
            Triple("Fibre", nu.avgFibre!!, C.FIBRE) to "",
        )
        rows.forEach { (t, pct) ->
            cv.drawCircle(x + 4f, yy - 3f, 3.5f, fill(t.third))
            text(t.first, x + 14f, yy, p(9f, C.TEXT))
            text("${n0(t.second)} g", x + width - 40f, yy, p(9f, C.TEXT, true, Paint.Align.RIGHT))
            if (pct.isNotEmpty()) text(pct, x + width, yy, p(8.5f, C.FAINT, align = Paint.Align.RIGHT))
            yy += 6f; hline(x, x + width, yy); yy += 13f
        }
        text("Share of calories from protein, carbs and fat.", x, yy, p(7f, C.FAINT))
        return yy + 8f
    }

    private fun trainingPanel(x: Float, top: Float, width: Float): Float {
        var yy = sectionTitle("Training", x, top)
        val wo = r.workouts
        if (wo.sessions == 0) { text("No completed workouts in this period.", x, yy + 10f, p(9f, C.MUTED)); return yy + 20f }
        val stats = listOf(
            "Sessions" to n0(wo.sessions), "Active time" to "${wo.totalMinutes} min",
            "Volume" to mass(wo.totalVolume), "Personal records" to n0(wo.newRecords.size),
        )
        val colW = width / 2
        stats.forEachIndexed { i, (k, v) ->
            val cx = x + (i % 2) * colW
            val ry = yy + (i / 2) * 30f
            text(k.uppercase(), cx, ry + 6f, p(6.8f, C.FAINT, true))
            text(v, cx, ry + 20f, p(12f, C.TEXT, true))
        }
        yy += 70f
        if (wo.muscleSets.isNotEmpty()) {
            text("Working sets by muscle", x, yy, p(8f, C.MUTED, true)); yy += 12f
            val maxSets = wo.muscleSets.values.max().coerceAtLeast(1)
            val labelW = 70f
            wo.muscleSets.entries.sortedByDescending { it.value }.take(8).forEach { (muscle, sets) ->
                text(ellipsize(muscle, p(8.5f), labelW - 4f), x, yy + 7f, p(8.5f, C.TEXT))
                val barMax = width - labelW - 26f
                round(x + labelW, yy, x + labelW + barMax, yy + 9f, 2f, fill(C.TILE))
                round(x + labelW, yy, x + labelW + barMax * sets / maxSets, yy + 9f, 2f, fill(C.GREEN))
                text(n0(sets), x + width, yy + 7.5f, p(8.5f, C.TEXT, true, Paint.Align.RIGHT))
                yy += 15f
            }
        }
        return yy + 4f
    }

    private fun kvRows(x: Float, yStart: Float, width: Float, rows: List<Pair<String, String>>): Float {
        var yy = yStart
        rows.forEach { (k, v) ->
            text(k, x, yy, p(9f, C.MUTED))
            val vp = p(9f, if (v == "no data") C.FAINT else C.TEXT, v != "no data", Paint.Align.RIGHT)
            text(ellipsize(v, vp, width - 70f), x + width, yy, vp)
            yy += 6f; hline(x, x + width, yy); yy += 13f
        }
        return yy
    }

    private fun lifestylePanel(x: Float, top: Float, width: Float): Float {
        var yy = sectionTitle("Lifestyle", x, top) + 4f
        val l = r.lifestyle
        yy = kvRows(x, yy, width, listOf(
            "Water" to (l.avgWaterMl?.let { "${Units.fmtWater(it.toInt(), unitSys)}/day · ${l.waterDays} days" } ?: "no data"),
            "Sleep" to (l.avgSleepHours?.let { "${String.format(Locale.US, "%.1f", it)} h · quality ${String.format(Locale.US, "%.1f", l.avgSleepQuality ?: 0.0)}/5" } ?: "no data"),
            "Steps" to (l.totalSteps?.let { n0(it) + " total" } ?: "no data"),
            "Active minutes" to (l.activeMinutes?.let { "$it min" } ?: "no data"),
            "Recovery" to (l.avgRecovery?.let { "${String.format(Locale.US, "%.1f", it)}/5 · ${l.recoveryDays} check-ins" } ?: "no data"),
        ))
        yy += 10f
        yy = sectionTitle("Body", x, yy) + 4f
        val wt = r.weight
        val rows = mutableListOf<Pair<String, String>>()
        wt.start?.let { rows += "Starting weight" to "${weight(it.weightKg)} · ${Dates.fmtShort(it.epochDay)}" }
        wt.current?.let { rows += "Current weight" to "${weight(it.weightKg)} · ${Dates.fmtShort(it.epochDay)}" }
        wt.target?.let { rows += "Target weight" to weight(it) }
        if (wt.lowest != null && wt.highest != null) rows += "Range this period" to "${weight(wt.lowest.weightKg)} – ${weight(wt.highest.weightKg)}"
        wt.weeklyRate?.let { rows += "Trend" to "${Units.fmtSignedWeight(it, unitSys)}/week" }
        val lUnit = Units.lengthUnit(unitSys)
        r.measurements.take(6).forEach {
            val a = Units.cmToDisplay(it.first, unitSys); val b = Units.cmToDisplay(it.last, unitSys); val d = b - a
            rows += it.label to "${String.format(Locale.US, "%.1f", b)} $lUnit (${if (d > 0) "+" else ""}${String.format(Locale.US, "%.1f", d)})"
        }
        rows += "Progress photos" to "${r.photoCount} (kept on device)"
        yy = kvRows(x, yy, width, rows)
        if (r.measurements.isEmpty()) { text("Measurement changes show after two or more entries.", x, yy, p(7f, C.FAINT)); yy += 8f }
        return yy
    }

    // ---------- day-by-day ----------
    private class FoodRow(val name: String, val portion: String, val kcal: Double, val protein: Double, val estimate: Boolean)
    private class MealGroup(val label: String, val rows: List<FoodRow>, val totals: DailyLog.Macros)

    /** Merges meals that share a label (e.g. two "Supplements" entries) and folds repeated identical foods into one row with a count. */
    private fun groupMeals(day: DailyLog.Day): List<MealGroup> =
        day.meals.groupBy { it.label }.map { (label, meals) ->
            val foods = meals.flatMap { it.foods }
            val rows = foods.groupBy { it.name to it.serving }.map { (key, same) ->
                val serving = key.second.removePrefix("1 × ").trim()
                val portion = when {
                    same.size == 1 -> serving
                    serving.isBlank() -> "× ${same.size}"
                    else -> "${same.size} × $serving"
                }
                FoodRow(key.first, portion, same.sumOf { it.macros.kcal }, same.sumOf { it.macros.protein }, same.any { it.isEstimate })
            }
            MealGroup(label, rows, meals.fold(DailyLog.Macros.ZERO) { a, ml -> a + ml.totals })
        }

    // column positions for food rows
    private val colName = m + 10f
    private val colPortion = m + 268f
    private val colKcal = right - 62f
    private val colProt = right - 8f

    private fun dayHeader(d: DailyLog.Day, continued: Boolean) {
        round(m, y, right, y + 26f, 6f, fill(if (continued) C.TILE else C.STRIP))
        text(Dates.fmtDow(d.epochDay) + if (continued) " (continued)" else "", m + 10f, y + 17f, p(10.5f, C.TEXT, true))
        val summary = if (d.hasFood) {
            val t = d.totals
            "${n0(t.kcal)} kcal  ·  P ${n0(t.protein)} g  ·  C ${n0(t.carbs)} g  ·  F ${n0(t.fat)} g  ·  Fibre ${n0(t.fibre)} g"
        } else "No food logged"
        text(summary, right - 10f, y + 17f, p(8.5f, if (d.hasFood) C.MUTED else C.FAINT, d.hasFood, Paint.Align.RIGHT))
        y += 36f
    }

    private fun subHeader(label: String, rightText: String, rightText2: String? = null) {
        text(label, m + 2f, y, p(9f, C.GREEN, true))
        if (rightText2 != null) {
            text(rightText, colKcal, y, p(8.5f, C.TEXT, true, Paint.Align.RIGHT))
            text(rightText2, colProt, y, p(8.5f, C.TEXT, true, Paint.Align.RIGHT))
        } else text(rightText, colProt, y, p(8.5f, C.MUTED, true, Paint.Align.RIGHT))
        y += 5f; hline(m, right, y, C.SLATE); y += 11f
    }

    private fun dayBlock(d: DailyLog.Day) {
        ensure(90f)
        continuation = { dayHeader(d, continued = true) }
        dayHeader(d, continued = false)
        val meals = groupMeals(d)
        if (meals.isNotEmpty()) {
            text("FOOD", colName, y, p(6.5f, C.FAINT, true))
            text("PORTION", colPortion, y, p(6.5f, C.FAINT, true))
            text("KCAL", colKcal, y, p(6.5f, C.FAINT, true, Paint.Align.RIGHT))
            text("PROTEIN", colProt, y, p(6.5f, C.FAINT, true, Paint.Align.RIGHT))
            y += 12f
        }
        meals.forEach { mg ->
            ensure(16f + 13f * minOf(mg.rows.size, 2))
            subHeader(mg.label, n0(mg.totals.kcal), "${n0(mg.totals.protein)} g")
            mg.rows.forEach { f ->
                ensure(13f)
                val np = p(8.5f, C.TEXT)
                text(ellipsize(f.name, np, colPortion - colName - 10f), colName, y, np)
                val pp = p(8f, C.FAINT)
                text(ellipsize(f.portion, pp, colKcal - 40f - colPortion), colPortion, y, pp)
                text((if (f.estimate && f.kcal >= 0.5) "~" else "") + n0(f.kcal), colKcal, y, p(8.5f, C.TEXT, align = Paint.Align.RIGHT))
                text("${n0(f.protein)} g", colProt, y, p(8.5f, C.MUTED, align = Paint.Align.RIGHT))
                y += 13f
            }
            y += 5f
        }

        val exercises = d.workouts.flatMap { it.exercises }
        if (exercises.isNotEmpty()) {
            ensure(44f)
            val mins = d.workouts.sumOf { it.activeMinutes }
            val vol = d.workouts.sumOf { it.totalVolumeKg }
            val sessions = d.workouts.size
            val summary = listOfNotNull(
                "$sessions session${if (sessions == 1) "" else "s"}", "$mins min",
                vol.takeIf { it > 0 }?.let { "${mass(it)} volume" },
            ).joinToString("  ·  ")
            subHeader("Workout", summary)
            val cSets = right - 190f; val cReps = right - 135f; val cTop = right - 70f; val cVol = colProt
            text("EXERCISE", colName, y, p(6.5f, C.FAINT, true))
            text("SETS", cSets, y, p(6.5f, C.FAINT, true, Paint.Align.RIGHT))
            text("REPS", cReps, y, p(6.5f, C.FAINT, true, Paint.Align.RIGHT))
            text("TOP WEIGHT", cTop, y, p(6.5f, C.FAINT, true, Paint.Align.RIGHT))
            text("VOLUME", cVol, y, p(6.5f, C.FAINT, true, Paint.Align.RIGHT))
            y += 12f
            exercises.forEach { e ->
                ensure(13f)
                val np = p(8.5f, C.TEXT)
                val extra = listOfNotNull(
                    e.durationSec.takeIf { it > 0 }?.let { if (it >= 60) "${it / 60} min" else "$it s" },
                    e.distanceM.takeIf { it > 0 }?.let { if (it >= 1000) String.format(Locale.US, "%.1f km", it / 1000) else "${it.toInt()} m" },
                ).joinToString(" · ")
                val name = ellipsize(e.name, np, cSets - colName - 60f)
                text(name, colName, y, np)
                if (extra.isNotEmpty()) text(extra, colName + np.measureText(name) + 6f, y, p(8f, C.FAINT))
                text(n0(e.sets), cSets, y, p(8.5f, C.TEXT, align = Paint.Align.RIGHT))
                text(if (e.reps > 0) n0(e.reps) else "—", cReps, y, p(8.5f, C.TEXT, align = Paint.Align.RIGHT))
                text(e.topWeightKg?.let { liftWeight(it) } ?: "—", cTop, y, p(8.5f, C.TEXT, true, Paint.Align.RIGHT))
                text(if (e.volumeKg > 0) mass(e.volumeKg) else "—", cVol, y, p(8.5f, C.MUTED, align = Paint.Align.RIGHT))
                y += 13f
            }
            y += 5f
        }

        if (d.activities.isNotEmpty()) {
            ensure(30f)
            if (d.activities.size == 1) {
                subHeader("Activity", activityText(d.activities.first()))
            } else {
                subHeader("Activity", "")
                d.activities.forEach { a ->
                    ensure(13f)
                    text(a.type.replaceFirstChar { it.uppercase() }, colName, y, p(8.5f, C.TEXT))
                    text(activityText(a, withType = false), colProt, y, p(8.5f, C.MUTED, align = Paint.Align.RIGHT))
                    y += 13f
                }
                y += 3f
            }
        }
        continuation = null
        y += 12f
    }

    private fun activityText(a: DailyLog.ActivityLog, withType: Boolean = true): String = listOfNotNull(
        if (withType && !(a.steps != null && a.type.equals("steps", ignoreCase = true))) a.type.replaceFirstChar { it.uppercase() } else null,
        a.steps?.let { "${n0(it)} steps" },
        a.distanceKm?.let { Units.fmtDistance(it, unitSys) },
        a.durationMin?.let { "$it min" },
        a.activeKcal?.let { "${n0(it)} kcal burned" },
    ).joinToString("  ·  ")

    fun write(out: OutputStream) {
        newPage()
        header()
        kpiCards()
        val gap = 24f
        val leftW = cw * 0.58f
        val rightW = cw - leftW - gap
        val rowTop = y
        val a = caloriesChart(m, rowTop, leftW)
        val b = macroPanel(m + leftW + gap, rowTop, rightW)
        y = max(a, b) + 18f
        val row2 = y
        val c = trainingPanel(m, row2, leftW)
        val d = lifestylePanel(m + leftW + gap, row2, rightW)
        y = max(c, d)

        newPage()
        y = sectionTitle("Day-by-day log", m, y)
        text("Newest day first. ~ marks an estimated value. Repeated items are combined.", m, y, p(7.5f, C.FAINT))
        y += 18f
        if (r.daily.isEmpty()) text("No meals, workouts or activity logged in this period.", m, y, p(9f, C.MUTED))
        r.daily.forEach { dayBlock(it) }

        finishPage()
        doc.writeTo(out)
        doc.close()
    }
}
