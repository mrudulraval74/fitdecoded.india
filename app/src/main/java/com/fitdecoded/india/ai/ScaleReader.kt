package com.fitdecoded.india.ai

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * On-device computer vision helpers for digital weighing scales:
 * 1) [createDilatedBwBitmap]: thresholds bright glowing LEDs (or dark LCDs) and bridges tiny
 *    gaps between 7-segment bars so ML Kit TextRecognition reads clean solid digits.
 * 2) [read]: standalone pixel-level 7-segment digit + decimal dot classifier requiring zero ML
 *    models, network, or cloud AI. Digits are found by comparing each pixel with its own surroundings,
 *    so pale digits on a glowing screen work as well as bright LEDs and black LCDs, and a number is
 *    returned only when every digit in the row was recognised.
 */
object SevenSegmentScaleReader {

    // bit0=a(top), bit1=b(top-right), bit2=c(bot-right), bit3=d(bot), bit4=e(bot-left), bit5=f(top-left), bit6=g(mid)
    private val CANONICAL = mapOf(
        0b0111111 to '0',
        0b0000110 to '1',
        0b1011011 to '2',
        0b1001111 to '3',
        0b1100110 to '4',
        0b1101101 to '5',
        0b1111101 to '6', 0b1111100 to '6',
        0b0000111 to '7', 0b0100111 to '7',
        0b1111111 to '8',
        0b1101111 to '9', 0b1100111 to '9',
    )

    /** Photo sizes (longest side) to try: the smaller one is less noisy, the larger one keeps small or thin digits. */
    private val SIZES = listOf(480, 960)

    /** Leans to try, as sideways shift per pixel of height: most displays slant their digits, and photos add tilt. */
    private val SLANTS = doubleArrayOf(0.0, 0.06, 0.12, 0.18, -0.06, -0.12)

    /** A reading at or above this confidence was seen the same way in several passes, with its decimal point. */
    const val SURE = 0.90

    private class Comp(val id: Int, val x0: Int, val y0: Int, val x1: Int, val y1: Int, val area: Int) {
        val w get() = x1 - x0 + 1
        val h get() = y1 - y0 + 1
        val cy get() = (y0 + y1) / 2.0
    }

    private class Labels(val ids: IntArray, val comps: List<Comp>)

    /** One pass's reading: the number as shown, how clear its segments were (0-1) and if the decimal point was seen. */
    private class Vote(val kg: Double, val text: String, val clarity: Double, val hasDot: Boolean)

    /**
     * Attempts to read a scale display from [bitmap]. The photo is also tried turned 90°, 180° and 270° when the
     * upright pass isn't sure, because people often shoot the scale sideways or from the far side.
     */
    fun read(bitmap: Bitmap): ScaleReading? = readGrids(gridsOf(bitmap))

    /** The number on a display that shows less than a person weighs, such as "0.0" before stepping on. Null when not sure. */
    fun readIdle(bitmap: Bitmap): Double? = idleOf(gridsOf(bitmap))

    internal fun readIdlePixels(pixels: IntArray, w: Int, h: Int): Double? = idleOf(listOf(Triple(pixels, w, h)))

    private fun idleOf(grids: List<Triple<IntArray, Int, Int>>): Double? {
        val votes = grids.flatMap { (p, w, h) -> listOf(false, true).flatMap { collectVotes(p, w, h, it, idle = true) } }
        val top = votes.groupBy { Math.round(it.kg * 100) }.values.maxByOrNull { it.size } ?: return null
        return if (top.size >= 3 && top.size * 3 >= votes.size * 2) top.first().kg else null
    }

    private fun gridsOf(bitmap: Bitmap): List<Triple<IntArray, Int, Int>> {
        val grids = SIZES.map { size ->
            val scaled = downscaleForVision(bitmap, size)
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            if (scaled !== bitmap) scaled.recycle()
            Triple(pixels, w, h)
        }.distinctBy { it.second to it.third }
        return grids
    }

    /** Reads [pixels] in all four orientations and keeps the most confident reading. */
    internal fun readPixels(pixels: IntArray, w: Int, h: Int): ScaleReading? = readGrids(listOf(Triple(pixels, w, h)))

    private fun readGrids(grids: List<Triple<IntArray, Int, Int>>): ScaleReading? {
        var best: ScaleReading? = null
        for (turns in 0..3) {
            val votes = mutableListOf<Vote>()
            var r: ScaleReading? = null
            for ((p, w, h) in grids) {
                val (tp, tw, th) = if (turns == 0) Triple(p, w, h) else rotatePixels(p, w, h, turns)
                for (bright in listOf(false, true)) {
                    votes += collectVotes(tp, tw, th, bright)
                    r = elect(votes)
                    if (r != null && r.confidence >= SURE) break
                }
                if (r != null && r.confidence >= SURE) break // Certain: no need to study the larger copy.
            }
            if (r == null) continue
            // The photo as taken gets a small edge, so a turned pass wins only with a clearly better read.
            val adj = if (turns == 0) r else r.copy(confidence = r.confidence - 0.02, rawText = "${r.rawText} (turned ${turns * 90}°)")
            if (best == null || adj.confidence > best.confidence) best = adj
            if (best.confidence >= SURE - 0.02) break
        }
        return best
    }

    /** Turns an ARGB pixel grid clockwise by [quarterTurns] × 90°. Returns the new pixels, width and height. */
    internal fun rotatePixels(src: IntArray, w: Int, h: Int, quarterTurns: Int): Triple<IntArray, Int, Int> {
        val t = ((quarterTurns % 4) + 4) % 4
        if (t == 0) return Triple(src.copyOf(), w, h)
        val nw = if (t == 2) w else h
        val nh = if (t == 2) h else w
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = when (t) {
                    1 -> x * nw + (h - 1 - y)
                    2 -> (h - 1 - y) * nw + (w - 1 - x)
                    else -> (w - 1 - x) * nw + y
                }
                dst[i] = src[row + x]
            }
        }
        return Triple(dst, nw, nh)
    }

    /** Creates high-contrast dark-digits-on-white bitmap with morphological closing for ML Kit. */
    fun createDilatedBwBitmap(bitmap: Bitmap, brightForeground: Boolean = true): Bitmap {
        val scaled = downscaleForVision(bitmap, 720)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        // Pale digits on a glowing screen are brighter than the photo's average, so dark digits need the local comparison.
        val mask = if (brightForeground) brightMask(pixels) else strokeMask(channel(pixels, brightForeground = false), w, h, max(w, h) / 40, 0.12, brightForeground = false)
        val r = max(1, min(w, h) / 140)
        val dil = morphMax(mask, w, h, r)
        val closed = morphMin(dil, w, h, max(1, r - 1))

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            outPixels[i] = if (closed[i].toInt() == 1) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    internal fun decodePixels(pixels: IntArray, w: Int, h: Int, brightForeground: Boolean): ScaleReading? =
        elect(collectVotes(pixels, w, h, brightForeground))

    /** Picks the number most passes agree on. Confidence falls when passes disagree or no decimal point was seen. */
    private fun elect(votes: List<Vote>): ScaleReading? {
        if (votes.isEmpty()) return null
        fun weight(v: Vote) = v.clarity * v.clarity * (if (v.hasDot) 1.0 else 0.3)
        val groups = votes.groupBy { Math.round(it.kg * 100) }.values
        val win = groups.maxBy { g -> g.sumOf(::weight) }
        val share = win.sumOf(::weight) / votes.sumOf(::weight)
        val top = win.maxBy(::weight)
        val dotted = win.count { it.hasDot }
        val conf = when {
            dotted == 0 -> 0.50 // "86" on a scale that shows 78.4: never trust a number without its decimal point.
            dotted == 1 -> 0.70
            dotted == 2 -> 0.82
            else -> 0.95
        } - (1 - share) * 0.5
        return ScaleReading(top.kg, conf.coerceIn(0.1, 0.95), top.text, "7seg")
    }

    /** Reads the display with several stroke widths, contrasts and gap widths; each success is one vote. */
    private fun collectVotes(pixels: IntArray, w: Int, h: Int, brightForeground: Boolean, idle: Boolean = false): List<Vote> {
        if (w < 24 || h < 16 || pixels.size < w * h) return emptyList()
        val lum = channel(pixels, brightForeground)
        val dim = max(w, h)
        val votes = mutableListOf<Vote>()
        for (radius in listOf(dim / 80, dim / 40, dim / 20)) for (cut in listOf(0.08, 0.16)) {
            val raw = strokeMask(lum, w, h, max(3, radius), cut, brightForeground)
            // Take square specks out first: joined to a digit, the decimal point would distort its shape.
            val specks = label(raw, w, h).let { l ->
                val dots = l.comps.filter { it.w <= dim * 0.05 && it.h <= dim * 0.05 && it.w <= it.h * 2 && it.h <= it.w * 2 }
                val drop = BooleanArray(l.comps.size + 1)
                dots.forEach { drop[it.id] = true }
                for (i in raw.indices) if (drop[l.ids[i]]) raw[i] = 0
                dots.filter { it.area >= 4 && it.area >= it.w * it.h * 0.5 }
            }
            for (reach in listOf(1, 2)) {
                decodeRows(raw, label(raw, w, h, morphMax(raw, w, h, reach)), specks, lum, w, h, brightForeground, idle)?.let { votes += it }
            }
        }
        return votes
    }

    /** Finds rows of same-height shapes and returns the clearest row in which every shape is a digit. */
    private fun decodeRows(raw: ByteArray, labels: Labels, specks: List<Comp>, lum: IntArray, w: Int, h: Int, brightForeground: Boolean, idle: Boolean): Vote? {
        val shapes = labels.comps
            .filter { it.h >= 14 && it.h <= h * 0.85 && it.w <= it.h * 0.95 && it.w >= it.h * 0.05 }
            .sortedBy { it.x0 }
        val used = mutableSetOf<Int>()
        var best: Vote? = null
        for (first in shapes) {
            if (first.id in used) continue
            val row = mutableListOf(first)
            while (true) {
                val last = row.last()
                val next = shapes.firstOrNull {
                    it.x0 > last.x0 && it.x0 - last.x1 in -(last.h / 10)..last.h &&
                        min(it.h, last.h) >= max(it.h, last.h) * 0.78 && abs(it.cy - last.cy) <= last.h * 0.18
                } ?: break
                row += next
            }
            row.forEach { used += it.id }
            if (row.size !in 2..5) continue
            // A digit-sized shape right beside the row is most likely a digit that came out broken: the number isn't whole.
            val a = row.first()
            val z = row.last()
            val cut = labels.comps.any {
                it !in row && it.h >= a.h * 0.4 && it.h <= a.h * 1.3 && it.w <= a.h * 0.95 && abs(it.cy - a.cy) <= a.h * 0.35 &&
                    (it.x0 - z.x1 in 0..a.h * 45 / 100 || a.x0 - it.x1 in 0..a.h * 45 / 100)
            }
            if (cut) continue
            val vote = decodeRow(row, raw, labels, specks, lum, w, h, brightForeground, idle) ?: continue
            if (best == null || vote.hasDot && !best.hasDot || vote.hasDot == best.hasDot && vote.clarity > best.clarity) best = vote
        }
        return best
    }

    private fun decodeRow(row: List<Comp>, raw: ByteArray, labels: Labels, specks: List<Comp>, lum: IntArray, w: Int, h: Int, brightForeground: Boolean, idle: Boolean): Vote? {
        var chars: String? = null
        var clarity = 0.0
        for (slant in SLANTS) {
            val boxes = row.map { uprightBox(it, raw, labels, w, slant) ?: return null }
            // A lone vertical bar is far narrower than any other digit, whatever the display's proportions.
            val wide = boxes.filter { it.width >= it.height * 0.24 }.map { it.width }.sorted()
            val cell = if (wide.isEmpty()) boxes.maxOf { it.height } * 0.45 else wide[wide.size / 2]
            var sum = 0.0
            val sb = StringBuilder()
            for (b in boxes) {
                val (ch, clear) = classify(if (b.width < cell * 0.55) b.widenLeft(cell) else b, raw, lum, w, h, slant, brightForeground) ?: break
                sb.append(ch)
                sum += clear
            }
            // One unreadable digit spoils the number: skipping it is how 78.4 turns into a two-digit weight.
            if (sb.length == row.size && sum / row.size > clarity) {
                chars = sb.toString()
                clarity = sum / row.size
            }
        }
        val text = chars ?: return null

        // The decimal point sits on the baseline between two digits.
        val dotAfter = (0 until row.size - 1).filter { i ->
            val a = row[i]
            val b = row[i + 1]
            val base = max(a.y1, b.y1)
            specks.any { d ->
                val cx = (d.x0 + d.x1) / 2.0
                d.h <= a.h * 0.2 && d.w <= a.h * 0.2 && d.h >= a.h * 0.025 &&
                    d.cy in (base - a.h * 0.2)..(base + a.h * 0.08) && cx >= a.x1 - a.h * 0.08 && cx <= b.x0 + b.w * 0.5
            }
        }
        if (dotAfter.size == 1) {
            val shown = text.substring(0, dotAfter[0] + 1) + "." + text.substring(dotAfter[0] + 1)
            val kg = shown.toDouble()
            val fits = if (idle) kg < 25.0 else kg in 25.0..300.0
            return if (fits && text.length - dotAfter[0] - 1 in 1..2) Vote(kg, shown, clarity, true) else null
        }
        if (idle) return null
        // Missed the tiny point: "784" can only be 78.4 and "7665" 76.65, but keep these as weak votes.
        val whole = text.toInt()
        val kg = when {
            whole in 25..300 -> whole.toDouble()
            text.length == 3 -> whole / 10.0
            text.length == 4 -> whole / 100.0
            else -> return null
        }
        return if (kg in 25.0..300.0) Vote(kg, if (kg == whole.toDouble()) text else "$text->$kg", clarity, false) else null
    }

    /** A digit's box after its lean is taken out: a pixel's upright x is x + slant * (y - mid). */
    private class Box(val x0: Double, val x1: Double, val y0: Int, val y1: Int) {
        val width get() = x1 - x0 + 1
        val height get() = y1 - y0 + 1
        val mid get() = (y0 + y1) / 2.0
        fun widenLeft(cell: Double) = Box(x1 - cell + 1, x1, y0, y1)
    }

    private fun uprightBox(c: Comp, raw: ByteArray, labels: Labels, w: Int, slant: Double): Box? {
        var lo = Double.MAX_VALUE
        var hi = -Double.MAX_VALUE
        val mid = (c.y0 + c.y1) / 2.0
        for (y in c.y0..c.y1) for (x in c.x0..c.x1) {
            val i = y * w + x
            if (labels.ids[i] != c.id || raw[i].toInt() == 0) continue
            val ux = x + slant * (y - mid)
            if (ux < lo) lo = ux
            if (ux > hi) hi = ux
        }
        return if (hi < lo) null else Box(lo, hi, c.y0, c.y1)
    }

    /** Reads the seven segments of one digit. Null when any segment is in doubt or the pattern isn't a digit. */
    private fun classify(b: Box, raw: ByteArray, lum: IntArray, w: Int, h: Int, slant: Double, brightForeground: Boolean): Pair<Char, Double>? {
        fun index(fx: Double, fy: Double): Int {
            val y = (b.y0 + fy * (b.height - 1)).toInt().coerceIn(0, h - 1)
            val x = Math.round(b.x0 + fx * (b.width - 1) - slant * (y - b.mid)).toInt().coerceIn(0, w - 1)
            return y * w + x
        }
        val n = 12
        /** Share of the lines across a segment's area that meet a lit pixel; the bar's thickness doesn't matter. */
        fun cover(x0: Double, x1: Double, y0: Double, y1: Double, vertical: Boolean): Double {
            var hit = 0
            for (i in 0 until n) {
                val along = (i + 0.5) / n
                if ((0..n).any { j ->
                        val across = j.toDouble() / n
                        val fx = x0 + (x1 - x0) * (if (vertical) across else along)
                        val fy = y0 + (y1 - y0) * (if (vertical) along else across)
                        raw[index(fx, fy)].toInt() == 1
                    }) hit++
            }
            return hit.toDouble() / n
        }
        // The two holes must be mostly empty, or this is a blob and not a digit.
        for ((y0, y1) in listOf(0.24 to 0.36, 0.64 to 0.76)) {
            val filled = (0..n).sumOf { i -> (0..n).count { j -> raw[index(0.42 + 0.16 * i / n, y0 + (y1 - y0) * j / n)].toInt() == 1 } }
            if (filled > (n + 1) * (n + 1) * 0.3) return null
        }
        val areas = listOf(
            doubleArrayOf(0.35, 0.65, 0.00, 0.17), // a
            doubleArrayOf(0.68, 1.00, 0.18, 0.40), // b
            doubleArrayOf(0.68, 1.00, 0.60, 0.82), // c
            doubleArrayOf(0.35, 0.65, 0.83, 1.00), // d
            doubleArrayOf(0.00, 0.32, 0.60, 0.82), // e
            doubleArrayOf(0.00, 0.32, 0.18, 0.40), // f
            doubleArrayOf(0.35, 0.65, 0.41, 0.59), // g
        )
        val zones = areas.mapIndexed { i, (x0, x1, y0, y1) -> cover(x0, x1, y0, y1, vertical = i in setOf(1, 2, 4, 5)) }
        if (zones.any { it > 0.3 && it < 0.7 }) return null
        var bits = 0
        for (i in zones.indices) if (zones[i] >= 0.7) bits = bits or (1 shl i)
        val ch = CANONICAL[bits] ?: return null

        // A faint bar changes the digit: a 7 without its top is a 1 (78.7 read as 78.1), an 8 without its middle is a 0.
        // So a segment counts as off only when the photo shows no trace of a bar there.
        fun samples(x0: Double, x1: Double, y0: Double, y1: Double): List<Int> =
            (0..n).flatMap { i -> (0..n).map { j -> lum[index(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * j / n)] } }.sorted()
        val empty = (samples(0.42, 0.58, 0.24, 0.36) + samples(0.42, 0.58, 0.64, 0.76)).sorted().let { it[it.size / 2] }
        fun contrast(a: DoubleArray): Int = samples(a[0], a[1], a[2], a[3]).let {
            if (brightForeground) it[it.size * 4 / 5] - empty else empty - it[it.size / 5]
        }
        val lit = areas.filterIndexed { i, _ -> zones[i] >= 0.7 }.map(::contrast).sorted().let { it[it.size / 2] }
        if (areas.filterIndexed { i, _ -> zones[i] <= 0.3 }.any { contrast(it) > lit * 0.35 }) return null
        return ch to zones.map { abs(it - 0.5) * 2 }.average()
    }

    /**
     * The colour channel in which the digits stand out most: the darkest one for dark digits (pale blue on an overexposed
     * white screen is nearly as bright as the screen, but lacks red) and the brightest one for glowing digits (a red LED).
     */
    private fun channel(pixels: IntArray, brightForeground: Boolean): IntArray = IntArray(pixels.size) {
        val c = pixels[it]
        val r = (c ushr 16) and 0xFF
        val g = (c ushr 8) and 0xFF
        val b = c and 0xFF
        if (brightForeground) max(r, max(g, b)) else min(r, min(g, b))
    }

    private fun luminance(pixels: IntArray): IntArray = IntArray(pixels.size) {
        val c = pixels[it]
        (299 * ((c ushr 16) and 0xFF) + 587 * ((c ushr 8) and 0xFF) + 114 * (c and 0xFF)) / 1000
    }

    /**
     * Marks strokes thinner than about 2 x [radius] that stand out from what is right around them. The background is
     * the photo with such strokes painted over, so a bar next to the display's dark frame is kept whole; comparing with
     * a plain local average loses those bars and turns a 7 into a 1. [cut] is the contrast needed, as a share of the light level.
     */
    private fun strokeMask(lum: IntArray, w: Int, h: Int, radius: Int, cut: Double, brightForeground: Boolean): ByteArray {
        // Bright strokes are dark strokes in the negative.
        val src = if (brightForeground) IntArray(lum.size) { 255 - lum[it] } else lum
        val grown = extreme(extreme(src, w, h, radius, 1, w, 1), w, h, radius, w, h, 1)
        val background = extreme(extreme(grown, w, h, radius, 1, w, -1), w, h, radius, w, h, -1)
        return ByteArray(lum.size) {
            val need = if (brightForeground) max(20.0, lum[it] * cut * 2) else max(8.0, background[it] * cut)
            if (background[it] - src[it] > need) 1 else 0
        }
    }

    /**
     * Largest ([sign] = 1) or smallest ([sign] = -1) value within [r] along each line of [len] pixels, [step] apart.
     * Keeps a queue of the values that can still win, so the time doesn't depend on [r].
     */
    private fun extreme(src: IntArray, w: Int, h: Int, r: Int, step: Int, len: Int, sign: Int): IntArray {
        val out = IntArray(w * h)
        val queue = IntArray(len)
        val lineStep = if (step == 1) w else 1
        for (line in 0 until w * h / len) {
            val start = line * lineStep
            var head = 0
            var tail = 0
            for (k in 0 until len + r) {
                if (k < len) {
                    val v = src[start + k * step] * sign
                    while (tail > head && src[start + queue[tail - 1] * step] * sign <= v) tail--
                    queue[tail++] = k
                }
                val at = k - r
                if (at < 0) continue
                while (queue[head] < at - r) head++
                out[start + at * step] = src[start + queue[head] * step]
            }
        }
        return out
    }

    /**
     * Groups the marked pixels of [mask]. Pixels belong together when they touch in [linked], a thickened copy that
     * bridges the small gaps between a digit's bars; sizes still come from [mask]. Ids start at 1; 0 is background.
     */
    private fun label(mask: ByteArray, w: Int, h: Int, linked: ByteArray = mask): Labels {
        val ids = IntArray(w * h)
        val comps = mutableListOf<Comp>()
        val stack = IntArray(w * h)
        for (i in linked.indices) {
            if (linked[i].toInt() != 1 || ids[i] != 0) continue
            val id = comps.size + 1
            ids[i] = id
            var sp = 0
            stack[sp++] = i
            var x0 = w; var x1 = -1
            var y0 = h; var y1 = -1
            var area = 0
            while (sp > 0) {
                val p = stack[--sp]
                val px = p % w
                val py = p / w
                if (mask[p].toInt() == 1) {
                    area++
                    x0 = min(x0, px); x1 = max(x1, px)
                    y0 = min(y0, py); y1 = max(y1, py)
                }
                if (px > 0 && linked[p - 1].toInt() == 1 && ids[p - 1] == 0) { ids[p - 1] = id; stack[sp++] = p - 1 }
                if (px + 1 < w && linked[p + 1].toInt() == 1 && ids[p + 1] == 0) { ids[p + 1] = id; stack[sp++] = p + 1 }
                if (py > 0 && linked[p - w].toInt() == 1 && ids[p - w] == 0) { ids[p - w] = id; stack[sp++] = p - w }
                if (py + 1 < h && linked[p + w].toInt() == 1 && ids[p + w] == 0) { ids[p + w] = id; stack[sp++] = p + w }
            }
            comps += Comp(id, x0, y0, x1, y1, area)
        }
        return Labels(ids, comps)
    }

    /** Pixels close to the brightest in the photo (a glowing LED). */
    private fun brightMask(pixels: IntArray): ByteArray {
        val lum = luminance(pixels)
        val thresh = max(145, ((lum.maxOrNull() ?: 0) * 0.66).toInt())
        return ByteArray(lum.size) { if (lum[it] >= thresh) 1 else 0 }
    }

    private fun morphMax(src: ByteArray, w: Int, h: Int, r: Int): ByteArray = boxPass(boxPass(src, w, h, r, 1, w, 1), w, h, r, w, h, 1)

    private fun morphMin(src: ByteArray, w: Int, h: Int, r: Int): ByteArray = boxPass(boxPass(src, w, h, r, 1, w, 0), w, h, r, w, h, 0)

    /**
     * One direction of a square max ([wanted] = 1) or min ([wanted] = 0) filter: a pixel becomes [wanted] when any pixel
     * within [r] along its line is. Lines have [len] pixels, [step] apart. A running count keeps it fast at any radius.
     */
    private fun boxPass(src: ByteArray, w: Int, h: Int, r: Int, step: Int, len: Int, wanted: Int): ByteArray {
        val out = ByteArray(w * h)
        val lineStep = if (step == 1) w else 1
        for (line in 0 until w * h / len) {
            val start = line * lineStep
            var count = 0
            for (k in 0 until min(r, len)) if (src[start + k * step].toInt() == wanted) count++
            for (k in 0 until len) {
                if (k + r < len && src[start + (k + r) * step].toInt() == wanted) count++
                if (k - r - 1 >= 0 && src[start + (k - r - 1) * step].toInt() == wanted) count--
                out[start + k * step] = (if (count > 0) wanted else 1 - wanted).toByte()
            }
        }
        return out
    }

    private fun downscaleForVision(bmp: Bitmap, maxDim: Int): Bitmap {
        val m = max(bmp.width, bmp.height)
        if (m <= maxDim) return bmp
        val s = maxDim.toFloat() / m
        return Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * s).toInt()), max(1, (bmp.height * s).toInt()), true)
    }
}
