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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draws the progress report as an easy-to-read A4 PDF:
 *  - page 1: headline cards, a plain-language "at a glance" checklist, calories-by-day chart and macro split;
 *  - then training, lifestyle and body panels, followed by a day-by-day log laid out as large, striped tables.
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
        const val MUTED = 0xFF2B3634.toInt()
        const val FAINT = 0xFF4C5A57.toInt()
        const val BORDER = 0xFFC7D3CE.toInt()
        const val TILE = 0xFFF1F5F3.toInt()
        const val ZEBRA = 0xFFF6F8F7.toInt()
        const val MEAL_BG = 0xFFE7F3DA.toInt()
        const val BAND = 0xFFDFF5C4.toInt()
        const val SLATE = 0xFF8A9995.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val HEADER_SUB = 0xFFD6E0DE.toInt()
        const val GOOD = 0xFF266E12.toInt()
        const val GOOD_BG = 0xFFEAF5E2.toInt()
        const val WARN = 0xFFB54708.toInt()
        const val WARN_BG = 0xFFFDF0E3.toInt()
        const val INFO = 0xFF0E6BA3.toInt()
        const val INFO_BG = 0xFFE6F1F8.toInt()
    }

    private enum class Status(val fg: Int, val bg: Int) { GOOD(C.GOOD, C.GOOD_BG), WARN(C.WARN, C.WARN_BG), INFO(C.INFO, C.INFO_BG) }

    private val w = 595
    private val h = 842
    private val m = 32f
    private val right = w - m
    private val cw = w - 2 * m
    private val bottomLimit = h - 44f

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
    private fun stroke(color: Int, width: Float = 0.7f) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = width }

    private val periodText = "${Dates.fmtDay(r.from)} – ${Dates.fmtDay(r.to)}"
    private val periodDays = (r.to - r.from + 1).toInt().coerceAtLeast(1)
    private val wUnit = Units.weightUnit(unitSys)

    // ---------- formatting helpers ----------
    private fun n0(v: Double) = String.format(Locale.US, "%,d", v.roundToInt())
    private fun n0(v: Int) = String.format(Locale.US, "%,d", v)
    private fun f1(v: Double) = String.format(Locale.US, "%.1f", v)
    private fun weight(kg: Double) = Units.fmtWeight(kg, unitSys)
    private fun mass(kg: Double) = "${n0(Units.kgToDisplay(kg, unitSys))} $wUnit"
    private fun liftWeight(kg: Double): String {
        val v = Units.kgToDisplay(kg, unitSys)
        val s = if (v % 1.0 == 0.0) v.toLong().toString() else f1(v)
        return "$s $wUnit"
    }
    private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

    private fun ellipsize(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var t = text
        while (t.isNotEmpty() && paint.measureText("$t…") > maxW) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }

    /** Splits text into lines that fit [maxW]. */
    private fun wrap(text: String, paint: Paint, maxW: Float): List<String> {
        val lines = mutableListOf<String>()
        var cur = ""
        text.split(" ").forEach { word ->
            val next = if (cur.isEmpty()) word else "$cur $word"
            if (paint.measureText(next) <= maxW || cur.isEmpty()) cur = next else { lines += cur; cur = word }
        }
        if (cur.isNotEmpty()) lines += cur
        return lines
    }

    private fun text(s: String, x: Float, yy: Float, paint: Paint) = cv.drawText(s, x, yy, paint)
    private fun hline(x1: Float, x2: Float, yy: Float, color: Int = C.BORDER) = cv.drawLine(x1, yy, x2, yy, stroke(color))
    private fun round(l: Float, t: Float, rr: Float, b: Float, radius: Float, paint: Paint) = cv.drawRoundRect(RectF(l, t, rr, b), radius, radius, paint)

    /** A filled status badge: a tick for good, "!" for needs attention, "i" for info. Drawn with lines so it needs no special font glyphs. */
    private fun badge(cx: Float, cy: Float, s: Status, radius: Float = 8f) {
        cv.drawCircle(cx, cy, radius, fill(s.fg))
        when (s) {
            Status.GOOD -> {
                val pen = stroke(C.WHITE, radius * 0.24f)
                cv.drawLine(cx - radius * 0.42f, cy + radius * 0.02f, cx - radius * 0.1f, cy + radius * 0.36f, pen)
                cv.drawLine(cx - radius * 0.1f, cy + radius * 0.36f, cx + radius * 0.45f, cy - radius * 0.32f, pen)
            }
            Status.WARN -> text("!", cx, cy + radius * 0.45f, p(radius * 1.35f, C.WHITE, true, Paint.Align.CENTER))
            Status.INFO -> text("i", cx, cy + radius * 0.45f, p(radius * 1.3f, C.WHITE, true, Paint.Align.CENTER))
        }
    }

    // ---------- pages ----------
    private fun finishPage() {
        page?.let { pg ->
            val c = pg.canvas
            c.drawLine(m, h - 30f, right, h - 30f, stroke(C.BORDER))
            c.drawText("FITDECODED · Developed by VERIQON TECHNOLOGIES", m, h - 17f, p(8f, C.FAINT))
            c.drawText("Page $pageNo", right, h - 17f, p(8f, C.FAINT, align = Paint.Align.RIGHT))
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
            text("FITDECODED", m, 28f, p(9f, C.TEXT, true))
            text("$title · $periodText", m + 66f, 28f, p(9f, C.FAINT))
            hline(m, right, 36f)
            y = 60f
            continuation?.invoke()
        }
    }

    private fun ensure(space: Float) { if (y + space > bottomLimit) newPage() }

    private fun sectionTitle(label: String, x: Float = m, yy: Float = y): Float {
        cv.drawRect(x, yy - 12f, x + 4f, yy + 2f, fill(C.GREEN))
        text(label, x + 11f, yy, p(14f, C.TEXT, true))
        return yy + 20f
    }

    // ---------- page 1 ----------
    private fun header() {
        cv.drawRect(0f, 0f, w.toFloat(), 96f, fill(C.CHARCOAL))
        cv.drawRect(0f, 96f, w.toFloat(), 100f, fill(C.LIME))
        text("FIT", m, 42f, p(24f, C.LIME, true))
        text("DECODED", m + p(24f, isBold = true).measureText("FIT"), 42f, p(24f, C.WHITE, true))
        text(title, m, 63f, p(12f, C.HEADER_SUB))
        text(periodText, right, 42f, p(14f, C.WHITE, true, Paint.Align.RIGHT))
        text("Generated ${Dates.fmtDay(Dates.today())}", right, 62f, p(9.5f, C.HEADER_SUB, align = Paint.Align.RIGHT))
        text("Based on your recorded data. Nutrition values may include estimates. Not medical advice.", m, 84f, p(8.5f, C.HEADER_SUB))
        y = 122f
    }

    private class Kpi(val label: String, val value: String, val unit: String, val line1: String, val line2: String, val status: Status?)

    private fun kpiCards() {
        val wt = r.weight; val nu = r.nutrition; val wo = r.workouts
        val toGo = if (wt.current != null && wt.target != null) {
            val d = Units.kgToDisplay(wt.target - wt.current.weightKg, unitSys)
            if (abs(d) < 0.05) "Target reached" else "${f1(abs(d))} $wUnit to target"
        } else wt.target?.let { "Target ${weight(it)}" } ?: "No target set"
        val calOk = nu.calorieMin != null && nu.daysLogged > 0
        val protOk = nu.proteinTarget != null && nu.daysLogged > 0
        val cards = listOf(
            Kpi("WEIGHT", wt.current?.let { Units.fmtWeight(it.weightKg, unitSys, withUnit = false) } ?: "—", if (wt.current != null) wUnit else "",
                wt.netChange?.let { "${Units.fmtSignedWeight(it, unitSys)} this period" } ?: "Not enough entries", toGo, null),
            Kpi("CALORIES / DAY", nu.avgKcal?.let { n0(it) } ?: "—", if (nu.avgKcal != null) "kcal" else "",
                if (nu.calorieMin != null) "Target ${n0(nu.calorieMin)}–${n0(nu.calorieMax ?: nu.calorieMin)}" else plural(nu.daysLogged, "day") + " logged",
                if (calOk) "On target ${nu.calorieTargetDays} of ${nu.daysLogged} days" else "",
                if (calOk) (if (nu.calorieTargetDays * 2 >= nu.daysLogged) Status.GOOD else Status.WARN) else null),
            Kpi("PROTEIN / DAY", nu.avgProtein?.let { n0(it) } ?: "—", if (nu.avgProtein != null) "g" else "",
                nu.proteinTarget?.let { "Target $it g" } ?: "",
                if (protOk) "On target ${nu.proteinTargetDays} of ${nu.daysLogged} days" else "",
                if (protOk) (if (nu.proteinTargetDays * 2 >= nu.daysLogged) Status.GOOD else Status.WARN) else null),
            Kpi("WORKOUTS", n0(wo.sessions), if (wo.sessions == 1) "session" else "sessions",
                if (wo.sessions > 0) "${n0(wo.totalSets)} sets · ${n0(wo.totalReps)} reps" else "No workouts",
                if (wo.totalVolume > 0) "${mass(wo.totalVolume)} lifted" else "", null),
        )
        val gap = 8f
        val cardW = (cw - gap * 3) / 4
        val top = y; val bottom = y + 88f
        cards.forEachIndexed { i, k ->
            val x = m + i * (cardW + gap)
            round(x, top, x + cardW, bottom, 8f, fill(C.TILE))
            text(k.label, x + 10f, top + 17f, p(8.5f, C.MUTED, true))
            val vp = p(25f, C.TEXT, true)
            text(k.value, x + 10f, top + 46f, vp)
            if (k.unit.isNotEmpty()) text(k.unit, x + 13f + vp.measureText(k.value), top + 46f, p(10f, C.MUTED))
            val sp = p(9f, C.MUTED)
            text(ellipsize(k.line1, sp, cardW - 20f), x + 10f, top + 63f, sp)
            val sp2 = p(9f, k.status?.fg ?: C.MUTED, k.status != null)
            text(ellipsize(k.line2, sp2, cardW - 20f), x + 10f, top + 77f, sp2)
        }
        y = bottom + 24f
    }

    /** Plain-language findings, each with a coloured badge, so the week can be understood without reading the numbers. */
    private fun glance() {
        val nu = r.nutrition; val wo = r.workouts; val wt = r.weight; val l = r.lifestyle
        val items = mutableListOf<Pair<Status, String>>()

        if (nu.daysLogged == 0) items += Status.WARN to "No food was logged this period, so calories and protein can't be checked."
        else {
            if (nu.daysLogged < periodDays) items += Status.INFO to "Food logged on ${nu.daysLogged} of $periodDays days. Log every day for a complete picture."
            else items += Status.GOOD to "Food logged on all $periodDays days. Great consistency."
            val avg = nu.avgKcal!!
            if (nu.calorieMin != null && nu.calorieMax != null) {
                items += when {
                    avg < nu.calorieMin -> Status.WARN to "Calories are low: you averaged ${n0(avg)} kcal a day, about ${n0(nu.calorieMin - avg)} below your ${n0(nu.calorieMin)}–${n0(nu.calorieMax)} target."
                    avg > nu.calorieMax -> Status.WARN to "Calories are high: you averaged ${n0(avg)} kcal a day, about ${n0(avg - nu.calorieMax)} above your ${n0(nu.calorieMin)}–${n0(nu.calorieMax)} target."
                    else -> Status.GOOD to "Calories on track: you averaged ${n0(avg)} kcal a day, inside your ${n0(nu.calorieMin)}–${n0(nu.calorieMax)} target."
                }
            }
            if (nu.proteinTarget != null) {
                val pr = nu.avgProtein!!
                val pct = (pr / nu.proteinTarget * 100).roundToInt()
                items += if (pr >= nu.proteinTarget * 0.95) Status.GOOD to "Protein on track: ${n0(pr)} g a day against your ${nu.proteinTarget} g goal."
                else Status.WARN to "Protein is low: ${n0(pr)} g a day, $pct% of your ${nu.proteinTarget} g goal. Add about ${n0(nu.proteinTarget - pr)} g a day."
            }
        }
        val trainDays = r.daily.count { it.workouts.isNotEmpty() }
        items += if (wo.sessions == 0) Status.WARN to "No workouts were completed this period."
        else Status.GOOD to "Trained on ${plural(trainDays.coerceAtLeast(1), "day")}: ${plural(wo.sessions, "session")}, ${n0(wo.totalSets)} working sets" +
            (if (wo.newRecords.isNotEmpty()) ", ${plural(wo.newRecords.size, "personal record")}." else ".")
        if (wt.netChange != null && wt.current != null && wt.target != null) {
            val wantUp = wt.target > wt.current.weightKg
            val movingRight = (wantUp && wt.netChange > 0) || (!wantUp && wt.netChange < 0)
            val dir = if (wt.netChange > 0) "up" else if (wt.netChange < 0) "down" else "unchanged"
            val change = if (wt.netChange == 0.0) "" else " by ${Units.fmtSignedWeight(abs(wt.netChange), unitSys).removePrefix("+")}"
            items += (if (movingRight) Status.GOOD else Status.INFO) to "Weight $dir$change. ${f1(abs(Units.kgToDisplay(wt.target - wt.current.weightKg, unitSys)))} $wUnit left to reach ${weight(wt.target)}."
        }
        l.totalSteps?.let { steps ->
            val perDay = steps / periodDays
            items += (if (perDay >= 7000) Status.GOOD else Status.INFO) to "About ${n0(perDay)} steps a day." + (if (perDay < 7000) " A short daily walk would lift this." else "")
        }
        if (items.isEmpty()) return

        y = sectionTitle(when {
            periodDays == 1 -> "Your day at a glance"
            periodDays <= 7 -> "Your week at a glance"
            periodDays <= 31 -> "Your month at a glance"
            periodDays <= 366 -> "Your year at a glance"
            else -> "At a glance"
        }, m, y)
        val tp = p(10.5f, C.TEXT)
        val textX = m + 30f
        val maxW = right - 12f - textX
        val rows = items.map { (s, t) -> s to wrap(t, tp, maxW) }
        val boxH = rows.sumOf { (_, lines) -> (lines.size * 14f + 12f).toDouble() }.toFloat() + 6f
        round(m, y - 4f, right, y - 4f + boxH, 8f, fill(C.TILE))
        var yy = y + 6f
        rows.forEachIndexed { i, (s, lines) ->
            badge(m + 16f, yy + 4f, s)
            lines.forEachIndexed { j, line -> text(line, textX, yy + 8f + j * 14f, tp) }
            yy += lines.size * 14f + 12f
            if (i < rows.size - 1) hline(textX, right - 12f, yy - 6f)
        }
        y = y - 4f + boxH + 26f
    }

    /** One chart bar: average kcal over the logged days in it (null = nothing logged), with axis labels. */
    private class Bucket(val unit: String, val top: String, val bottom: String, val kcal: Double?)

    /**
     * Bars for the calorie chart: one per day up to a month, then per week, per month (up to two years)
     * or per year, so long reports stay readable.
     */
    private fun calorieBuckets(): List<Bucket> {
        val logged = r.nutrition.days.filter { it.kcal > 0 }.associate { it.epochDay to it.kcal }
        val days = (r.from..r.to).toList()
        fun avg(ds: List<Long>) = ds.mapNotNull { logged[it] }.takeIf { it.isNotEmpty() }?.average()
        val short = java.time.format.TextStyle.SHORT
        val loc = Locale.getDefault()
        val months = days.groupBy { Dates.date(it).let { d -> d.year * 12 + d.monthValue } }
        val multiYear = Dates.date(r.from).year != Dates.date(r.to).year
        return when {
            days.size <= 31 -> days.map { d ->
                val date = Dates.date(d)
                Bucket("day", if (days.size <= 10) date.dayOfWeek.getDisplayName(short, loc) else "", date.dayOfMonth.toString(), avg(listOf(d)))
            }
            days.size <= 190 -> days.chunked(7).map { w ->
                val date = Dates.date(w.first())
                Bucket("week", "", "${date.dayOfMonth} ${date.month.getDisplayName(short, loc)}", avg(w))
            }
            months.size <= 24 -> months.values.map { ds ->
                val date = Dates.date(ds.first())
                Bucket("month", "", date.month.getDisplayName(short, loc) + if (multiYear) " ${date.year % 100}" else "", avg(ds))
            }
            else -> days.groupBy { Dates.date(it).year }.map { (year, ds) -> Bucket("year", "", year.toString(), avg(ds)) }
        }
    }

    private fun caloriesChart(x: Float, top: Float, width: Float): Float {
        val nu = r.nutrition
        val buckets = calorieBuckets()
        val perDay = buckets.size == periodDays
        var yy = sectionTitle(if (perDay) "Calories by day" else "Average calories by ${buckets.firstOrNull()?.unit ?: "day"}", x, top)
        val chartTop = yy + 8f
        val chartH = 118f
        val base = chartTop + chartH
        val maxVal = max((buckets.mapNotNull { it.kcal }.maxOrNull() ?: 0.0), (nu.calorieMax ?: 0).toDouble()).coerceAtLeast(500.0) * 1.12
        fun yOf(v: Double) = (base - (v / maxVal) * chartH).toFloat()

        // Gridline spacing that gives at most ~5 lines, however high a logged day goes.
        var step = 250
        while (maxVal / step > 5) step *= 2
        var g = step
        while (g < maxVal) {
            hline(x + 30f, x + width, yOf(g.toDouble()), 0xFFE3E9E6.toInt())
            text(n0(g), x + 26f, yOf(g.toDouble()) + 3f, p(8f, C.FAINT, align = Paint.Align.RIGHT))
            g += step
        }
        val plotL = x + 34f
        val plotW = width - 34f
        if (nu.calorieMin != null && nu.calorieMax != null) {
            cv.drawRect(plotL - 4f, yOf(nu.calorieMax.toDouble()), x + width, yOf(nu.calorieMin.toDouble()), fill(C.BAND))
        }
        hline(x + 30f, x + width, base, C.SLATE)
        val slot = plotW / buckets.size
        val barW = (slot * 0.6f).coerceAtMost(34f)
        val showValues = buckets.size <= 10
        // At most ~12 axis labels so they never overlap.
        val labelEvery = ((buckets.size + 11) / 12).coerceAtLeast(1)
        buckets.forEachIndexed { i, b ->
            val cx = plotL + slot * i + slot / 2
            val kcal = b.kcal
            if (kcal != null) {
                val inRange = nu.calorieMin != null && nu.calorieMax != null && kcal >= nu.calorieMin && kcal <= nu.calorieMax
                val col = if (inRange) C.GREEN else C.SLATE
                round(cx - barW / 2, yOf(kcal), cx + barW / 2, base, minOf(3f, barW / 2), fill(col))
                cv.drawRect(cx - barW / 2, base - 3f, cx + barW / 2, base, fill(col))
                if (showValues) text(n0(kcal), cx, yOf(kcal) - 5f, p(9f, C.TEXT, true, Paint.Align.CENTER))
            } else if (showValues) {
                text("no log", cx, base - 5f, p(8f, C.FAINT, align = Paint.Align.CENTER))
            }
            if (i % labelEvery == 0) {
                if (b.top.isNotEmpty()) text(b.top, cx, base + 13f, p(9f, C.TEXT, true, Paint.Align.CENTER))
                text(b.bottom, cx, base + (if (b.top.isNotEmpty()) 24f else 13f), p(8.5f, C.FAINT, align = Paint.Align.CENTER))
            }
        }
        yy = base + 40f
        var lx = x
        val lp = p(8.5f, C.MUTED)
        if (nu.calorieMin != null && nu.calorieMax != null) {
            cv.drawRect(lx, yy - 8f, lx + 12f, yy + 1f, fill(C.BAND)); lx += 16f
            val t = "Target ${n0(nu.calorieMin)}–${n0(nu.calorieMax)}"
            text(t, lx, yy, lp); lx += lp.measureText(t) + 12f
            round(lx, yy - 8f, lx + 9f, yy + 1f, 2f, fill(C.GREEN)); lx += 13f
            text("In range", lx, yy, lp); lx += lp.measureText("In range") + 12f
            round(lx, yy - 8f, lx + 9f, yy + 1f, 2f, fill(C.SLATE)); lx += 13f
            text("Outside", lx, yy, lp)
        } else text("Set a calorie target in the app to see it here.", lx, yy, lp)
        return yy + 8f
    }

    private fun macroPanel(x: Float, top: Float, width: Float): Float {
        var yy = sectionTitle("Average macros", x, top)
        val nu = r.nutrition
        if (nu.daysLogged == 0) { text("No food logged.", x, yy + 12f, p(10.5f, C.MUTED)); return yy + 24f }
        val pr = nu.avgProtein!!; val cb = nu.avgCarbs!!; val ft = nu.avgFat!!
        val kP = pr * 4; val kC = cb * 4; val kF = ft * 9
        val tot = (kP + kC + kF).coerceAtLeast(1.0)
        yy += 8f
        var bx = x
        val barH = 16f
        listOf(kP to C.TEAL, kC to C.CARBS, kF to C.FAT).forEach { (k, col) ->
            val segW = (k / tot * width).toFloat()
            cv.drawRect(bx, yy, bx + segW, yy + barH, fill(col)); bx += segW
        }
        yy += barH + 24f
        val rows = listOf(
            Triple("Protein", pr, C.TEAL) to "${(kP / tot * 100).roundToInt()}%",
            Triple("Carbs", cb, C.CARBS) to "${(kC / tot * 100).roundToInt()}%",
            Triple("Fat", ft, C.FAT) to "${(kF / tot * 100).roundToInt()}%",
            Triple("Fibre", nu.avgFibre!!, C.FIBRE) to "",
        )
        rows.forEach { (t, pct) ->
            cv.drawCircle(x + 5f, yy - 4f, 5f, fill(t.third))
            text(t.first, x + 16f, yy, p(11f, C.TEXT))
            text("${n0(t.second)} g", x + width - 44f, yy, p(11f, C.TEXT, true, Paint.Align.RIGHT))
            if (pct.isNotEmpty()) text(pct, x + width, yy, p(10f, C.MUTED, align = Paint.Align.RIGHT))
            yy += 8f; hline(x, x + width, yy); yy += 16f
        }
        text("% = share of daily calories", x, yy, p(8.5f, C.FAINT))
        return yy + 8f
    }

    // ---------- page 2 panels ----------
    private fun trainingPanel(x: Float, top: Float, width: Float): Float {
        var yy = sectionTitle("Training", x, top)
        val wo = r.workouts
        if (wo.sessions == 0) { text("No completed workouts in this period.", x, yy + 12f, p(10.5f, C.MUTED)); return yy + 24f }
        val stats = listOf(
            "SESSIONS" to n0(wo.sessions), "ACTIVE TIME" to "${wo.totalMinutes} min",
            "VOLUME" to mass(wo.totalVolume), "PERSONAL RECORDS" to n0(wo.newRecords.size),
        )
        val colW = width / 2
        stats.forEachIndexed { i, (k, v) ->
            val cx = x + (i % 2) * colW
            val ry = yy + (i / 2) * 36f
            text(k, cx, ry + 8f, p(8f, C.MUTED, true))
            text(v, cx, ry + 25f, p(15f, C.TEXT, true))
        }
        yy += 82f
        if (wo.muscleSets.isNotEmpty()) {
            text("Working sets by muscle", x, yy, p(10f, C.TEXT, true)); yy += 12f
            val maxSets = wo.muscleSets.values.max().coerceAtLeast(1)
            val labelW = 78f
            wo.muscleSets.entries.sortedByDescending { it.value }.take(8).forEach { (muscle, sets) ->
                text(ellipsize(muscle, p(10f), labelW - 4f), x, yy + 9f, p(10f, C.TEXT))
                val barMax = width - labelW - 28f
                round(x + labelW, yy, x + labelW + barMax, yy + 11f, 2.5f, fill(C.TILE))
                round(x + labelW, yy, x + labelW + barMax * sets / maxSets, yy + 11f, 2.5f, fill(C.GREEN))
                text(n0(sets), x + width, yy + 9.5f, p(10f, C.TEXT, true, Paint.Align.RIGHT))
                yy += 18f
            }
        }
        return yy + 4f
    }

    private fun kvRows(x: Float, yStart: Float, width: Float, rows: List<Pair<String, String>>): Float {
        var yy = yStart
        rows.forEach { (k, v) ->
            text(k, x, yy, p(10.5f, C.MUTED))
            val vp = p(10.5f, if (v == "no data") C.FAINT else C.TEXT, v != "no data", Paint.Align.RIGHT)
            text(ellipsize(v, vp, width - 80f), x + width, yy, vp)
            yy += 7f; hline(x, x + width, yy); yy += 15f
        }
        return yy
    }

    private fun lifestylePanel(x: Float, top: Float, width: Float): Float {
        var yy = sectionTitle("Lifestyle", x, top) + 4f
        val l = r.lifestyle
        yy = kvRows(x, yy, width, listOf(
            "Water" to (l.avgWaterMl?.let { "${Units.fmtWater(it.toInt(), unitSys)} a day" } ?: "no data"),
            "Sleep" to (l.avgSleepHours?.let { "${f1(it)} h a night" } ?: "no data"),
            "Steps" to (l.totalSteps?.let { "${n0(it / periodDays)} a day" } ?: "no data"),
            "Active minutes" to (l.activeMinutes?.let { "$it min" } ?: "no data"),
            "Recovery" to (l.avgRecovery?.let { "${f1(it)} / 5" } ?: "no data"),
        ))
        yy += 12f
        yy = sectionTitle("Body", x, yy) + 4f
        val wt = r.weight
        val rows = mutableListOf<Pair<String, String>>()
        wt.start?.let { rows += "Starting weight" to weight(it.weightKg) }
        wt.current?.let { rows += "Current weight" to weight(it.weightKg) }
        wt.target?.let { rows += "Target weight" to weight(it) }
        if (wt.lowest != null && wt.highest != null) rows += "This period" to "${f1(Units.kgToDisplay(wt.lowest.weightKg, unitSys))} – ${weight(wt.highest.weightKg)}"
        wt.weeklyRate?.let { rows += "Trend" to "${Units.fmtSignedWeight(it, unitSys)}/week" }
        val lUnit = Units.lengthUnit(unitSys)
        r.measurements.take(6).forEach {
            val a = Units.cmToDisplay(it.first, unitSys); val b = Units.cmToDisplay(it.last, unitSys); val d = b - a
            rows += it.label to "${f1(b)} $lUnit (${if (d > 0) "+" else ""}${f1(d)})"
        }
        rows += "Progress photos" to r.photoCount.toString()
        return kvRows(x, yy, width, rows)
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

    private val colName = m + 10f
    private val colPortion = m + 262f
    private val colKcal = right - 72f
    private val colProt = right - 10f
    private val rowH = 17f

    private fun dayHeader(d: DailyLog.Day, continued: Boolean) {
        round(m, y, right, y + 32f, 7f, fill(C.CHARCOAL))
        text(Dates.fmtDow(d.epochDay) + if (continued) " (continued)" else "", m + 12f, y + 21f, p(13f, C.WHITE, true))
        if (d.hasFood) {
            val t = d.totals
            val kp = p(13f, C.LIME, true, Paint.Align.RIGHT)
            val macros = "P ${n0(t.protein)} g · C ${n0(t.carbs)} g · F ${n0(t.fat)} g"
            val mp = p(10f, C.HEADER_SUB, align = Paint.Align.RIGHT)
            text(macros, right - 12f, y + 21f, mp)
            text("${n0(t.kcal)} kcal", right - 24f - mp.measureText(macros), y + 21f, kp)
        } else text("No food logged", right - 12f, y + 21f, p(10.5f, C.HEADER_SUB, align = Paint.Align.RIGHT))
        y += 46f
    }

    /** A tinted bar naming a meal, workout or activity, with its totals on the right. */
    private fun groupBar(label: String, kcal: String? = null, protein: String? = null, summary: String? = null) {
        round(m, y - 13f, right, y + 6f, 4f, fill(C.MEAL_BG))
        text(label, m + 10f, y + 1f, p(11f, C.GREEN, true))
        if (kcal != null) text(kcal, colKcal, y + 1f, p(11f, C.TEXT, true, Paint.Align.RIGHT))
        if (protein != null) text(protein, colProt, y + 1f, p(11f, C.TEXT, true, Paint.Align.RIGHT))
        if (summary != null) text(summary, colProt, y + 1f, p(10f, C.TEXT, true, Paint.Align.RIGHT))
        y += 22f
    }

    private fun stripe(i: Int) { if (i % 2 == 1) cv.drawRect(m, y - 12f, right, y + 5f, fill(C.ZEBRA)) }

    private fun dayBlock(d: DailyLog.Day) {
        ensure(110f)
        continuation = { dayHeader(d, continued = true) }
        dayHeader(d, continued = false)
        val meals = groupMeals(d)
        if (meals.isNotEmpty()) {
            val hp = p(8f, C.MUTED, true)
            text("FOOD", colName, y - 4f, hp)
            text("PORTION", colPortion, y - 4f, hp)
            text("KCAL", colKcal, y - 4f, p(8f, C.MUTED, true, Paint.Align.RIGHT))
            text("PROTEIN", colProt, y - 4f, p(8f, C.MUTED, true, Paint.Align.RIGHT))
            y += 14f
        }
        meals.forEach { mg ->
            ensure(22f + rowH * (if (mg.rows.size <= 12) mg.rows.size else 2))
            groupBar(mg.label, n0(mg.totals.kcal), "${n0(mg.totals.protein)} g")
            mg.rows.forEachIndexed { i, f ->
                ensure(rowH)
                stripe(i)
                val np = p(10.5f, C.TEXT)
                text(ellipsize(f.name, np, colPortion - colName - 10f), colName, y, np)
                val pp = p(9.5f, C.FAINT)
                text(ellipsize(f.portion, pp, colKcal - 44f - colPortion), colPortion, y, pp)
                text((if (f.estimate && f.kcal >= 0.5) "~" else "") + n0(f.kcal), colKcal, y, p(10.5f, C.TEXT, align = Paint.Align.RIGHT))
                text("${n0(f.protein)} g", colProt, y, p(10.5f, C.TEXT, align = Paint.Align.RIGHT))
                y += rowH
            }
            y += 8f
        }

        val exercises = d.workouts.flatMap { it.exercises }
        if (exercises.isNotEmpty()) {
            ensure(40f + rowH * (if (exercises.size <= 12) exercises.size else 2))
            val mins = d.workouts.sumOf { it.activeMinutes }
            val vol = d.workouts.sumOf { it.totalVolumeKg }
            val summary = listOfNotNull(
                plural(exercises.size, "exercise"), "$mins min",
                vol.takeIf { it > 0 }?.let { "${mass(it)} lifted" },
            ).joinToString("  ·  ")
            groupBar("Workout", summary = summary)
            val cSets = right - 205f; val cReps = right - 150f; val cTop = right - 80f; val cVol = colProt
            val hp = p(8f, C.MUTED, true, Paint.Align.RIGHT)
            text("EXERCISE", colName, y - 4f, p(8f, C.MUTED, true))
            text("SETS", cSets, y - 4f, hp); text("REPS", cReps, y - 4f, hp)
            text("TOP WEIGHT", cTop, y - 4f, hp); text("VOLUME", cVol, y - 4f, hp)
            y += 14f
            exercises.forEachIndexed { i, e ->
                ensure(rowH)
                stripe(i)
                val np = p(10.5f, C.TEXT)
                val extra = listOfNotNull(
                    e.durationSec.takeIf { it > 0 }?.let { if (it >= 60) "${it / 60} min" else "$it s" },
                    e.distanceM.takeIf { it > 0 }?.let { if (it >= 1000) String.format(Locale.US, "%.1f km", it / 1000) else "${it.toInt()} m" },
                ).joinToString(" · ")
                val name = ellipsize(e.name, np, cSets - colName - 50f)
                text(name, colName, y, np)
                if (extra.isNotEmpty()) text(extra, colName + np.measureText(name) + 6f, y, p(9.5f, C.FAINT))
                text(n0(e.sets), cSets, y, p(10.5f, C.TEXT, align = Paint.Align.RIGHT))
                text(if (e.reps > 0) n0(e.reps) else "—", cReps, y, p(10.5f, C.TEXT, align = Paint.Align.RIGHT))
                text(e.topWeightKg?.let { liftWeight(it) } ?: "—", cTop, y, p(10.5f, C.TEXT, true, Paint.Align.RIGHT))
                text(if (e.volumeKg > 0) mass(e.volumeKg) else "—", cVol, y, p(10.5f, C.TEXT, align = Paint.Align.RIGHT))
                y += rowH
            }
            y += 8f
        }

        if (d.activities.isNotEmpty()) {
            ensure(22f + if (d.activities.size == 1) 0f else rowH * d.activities.size)
            if (d.activities.size == 1) groupBar("Activity", summary = activityText(d.activities.first()))
            else {
                groupBar("Activity")
                d.activities.forEachIndexed { i, a ->
                    ensure(rowH)
                    stripe(i)
                    text(a.type.replaceFirstChar { it.uppercase() }, colName, y, p(10.5f, C.TEXT))
                    text(activityText(a, withType = false), colProt, y, p(10.5f, C.TEXT, align = Paint.Align.RIGHT))
                    y += rowH
                }
                y += 4f
            }
        }
        continuation = null
        y += 18f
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
        glance()
        val gap = 24f
        val leftW = cw * 0.58f
        val rightW = cw - leftW - gap
        if (y + 230f > bottomLimit) newPage()
        val rowTop = y
        val a = caloriesChart(m, rowTop, leftW)
        val b = macroPanel(m + leftW + gap, rowTop, rightW)
        y = max(a, b)

        newPage()
        val row2 = y
        val c = trainingPanel(m, row2, leftW)
        val d = lifestylePanel(m + leftW + gap, row2, rightW)
        y = max(c, d) + 22f

        ensure(160f)
        y = sectionTitle("Day by day", m, y)
        text("Newest day first.  ~ = estimated value.  Repeated foods are combined into one row.", m, y, p(9f, C.FAINT))
        y += 26f
        if (r.daily.isEmpty()) text("No meals, workouts or activity logged in this period.", m, y, p(10.5f, C.MUTED))
        r.daily.forEach { dayBlock(it) }

        finishPage()
        doc.writeTo(out)
        doc.close()
    }
}
