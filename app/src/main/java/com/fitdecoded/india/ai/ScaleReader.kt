package com.fitdecoded.india.ai

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * On-device computer vision helpers for digital weighing scales:
 * 1) [createDilatedBwBitmap]: thresholds bright glowing LEDs (or dark LCDs) and bridges tiny
 *    gaps between 7-segment bars so ML Kit TextRecognition reads clean solid digits.
 * 2) [SevenSegmentScaleReader]: standalone pixel-level 7-segment digit + decimal dot classifier
 *    requiring zero ML models, network, or cloud AI (supports bright LED & dark LCD displays,
 *    including hooked 4-segment '7' digits common on Indian digital scales).
 */
object SevenSegmentScaleReader {

    // bit0=a(top), bit1=b(top-right), bit2=c(bot-right), bit3=d(bot), bit4=e(bot-left), bit5=f(top-left), bit6=g(mid)
    private val CANONICAL = listOf(
        0b0111111 to '0',
        0b0000110 to '1', 0b0110000 to '1',
        0b1011011 to '2',
        0b1001111 to '3',
        0b1100110 to '4',
        0b1101101 to '5',
        0b1111101 to '6', 0b1111100 to '6',
        0b0000111 to '7', 0b0100111 to '7',
        0b1111111 to '8',
        0b1101111 to '9', 0b1100111 to '9',
    )

    private data class Comp(var x0: Int, var y0: Int, var x1: Int, var y1: Int, var area: Int) {
        val w get() = x1 - x0 + 1
        val h get() = y1 - y0 + 1
    }

    /**
     * Attempts to read a scale reading from [bitmap] across bright-LED, center-ROI, and dark-LCD passes.
     * The photo is also tried turned 90°, 180° and 270°, because people often shoot the scale sideways
     * or from the far side (upside down), and an upside-down "76.8" otherwise reads as junk like "89".
     */
    fun read(bitmap: Bitmap): ScaleReading? {
        val scaled = downscaleForVision(bitmap, 480)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()
        return readPixels(pixels, w, h)
    }

    /** Reads [pixels] in all four orientations and keeps the most confident reading. */
    internal fun readPixels(pixels: IntArray, w: Int, h: Int): ScaleReading? {
        var best: ScaleReading? = null
        for (turns in 0..3) {
            val (p, rw, rh) = if (turns == 0) Triple(pixels, w, h) else rotatePixels(pixels, w, h, turns)
            val r = readUpright(p, rw, rh) ?: continue
            // The photo as taken gets a small edge, so a turned pass wins only with a clearly better read.
            val adj = if (turns == 0) r else r.copy(confidence = r.confidence - 0.02, rawText = "${r.rawText} (turned ${turns * 90}°)")
            if (best == null || adj.confidence > best.confidence) best = adj
        }
        return best
    }

    private fun readUpright(pixels: IntArray, w: Int, h: Int): ScaleReading? {
        val candidates = buildList {
            decodePixels(pixels, w, h, brightForeground = true)?.let { add(it) }
            // Center 70% ROI avoids bright tiles/windows/toes near frame borders.
            cropPixels(pixels, w, h, 0.12f, 0.12f, 0.88f, 0.88f)?.let { (cp, cw, ch) ->
                decodePixels(cp, cw, ch, brightForeground = true)?.let { add(it) }
                decodePixels(cp, cw, ch, brightForeground = false)?.let { add(it) }
            }
            decodePixels(pixels, w, h, brightForeground = false)?.let { add(it) }
        }
        return candidates.maxByOrNull { it.confidence }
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

        val mask = buildBinaryMask(pixels, w, h, brightForeground)
        val r = max(1, min(w, h) / 140)
        val dil = morphMax(mask, w, h, r)
        val closed = morphMin(dil, w, h, max(1, r - 1))

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            outPixels[i] = if (closed[i].toInt() == 1) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    internal fun decodePixels(pixels: IntArray, w: Int, h: Int, brightForeground: Boolean): ScaleReading? {
        if (w < 24 || h < 16 || pixels.size < w * h) return null
        val mask = buildBinaryMask(pixels, w, h, brightForeground)
        val comps = connectedComponents(mask, w, h)
            .filter { it.w < w * 0.50 && it.h < h * 0.72 && it.area >= 4 }
        if (comps.size < 2) return null

        val hist = IntArray(h)
        for (c in comps) {
            if (c.h in max(6, h / 28)..(h * 0.72).toInt() && c.w <= h * 0.9) {
                for (yy in c.y0..c.y1) hist[yy] += c.w
            }
        }

        // Evaluate up to 2 strongest horizontal bands in case reflections/labels create a second band.
        var bestReading: ScaleReading? = null
        val suppressed = BooleanArray(h)
        repeat(2) {
            var bestY = -1
            var peak = 0
            for (y in 0 until h) {
                if (!suppressed[y] && hist[y] > peak) {
                    peak = hist[y]
                    bestY = y
                }
            }
            if (bestY < 0 || peak <= 0) return@repeat
            val gapBridge = max(5, h / 18)
            var yLo = bestY
            while (yLo > 0) {
                val next = ((yLo - 1) downTo max(0, yLo - gapBridge)).firstOrNull { !suppressed[it] && hist[it] >= peak * 0.12 }
                if (next != null) yLo = next else break
            }
            var yHi = bestY
            while (yHi < h - 1) {
                val next = ((yHi + 1)..min(h - 1, yHi + gapBridge)).firstOrNull { !suppressed[it] && hist[it] >= peak * 0.12 }
                if (next != null) yHi = next else break
            }
            for (y in yLo..yHi) suppressed[y] = true

            val reading = decodeRowBand(mask, w, h, comps, yLo, yHi)
            if (reading != null && (bestReading == null || reading.confidence > bestReading!!.confidence)) {
                bestReading = reading
            }
        }
        return bestReading
    }

    private fun decodeRowBand(
        mask: ByteArray,
        w: Int,
        h: Int,
        comps: List<Comp>,
        yLo: Int,
        yHi: Int,
    ): ScaleReading? {
        val bandH = yHi - yLo + 1
        if (bandH < 10) return null
        val yPad = max(4, bandH / 10)
        val rowComps = comps.filter { it.y0 >= yLo - yPad && it.y1 <= yHi + yPad }.sortedBy { it.x0 }
        if (rowComps.isEmpty()) return null

        val dots = rowComps.filter {
            it.w <= bandH * 0.25 && it.h <= bandH * 0.25 && it.y0 >= yLo + bandH * 0.58
        }
        val dotSet = dots.toSet()
        val segs = rowComps.filter { it !in dotSet && it.w >= 2 && it.h >= 2 }

        val digits = mutableListOf<Comp>()
        val maxGap = max(3, (bandH * 0.11).toInt())
        for (c in segs) {
            val prev = digits.lastOrNull()
            if (prev == null) {
                digits += c.copy()
            } else {
                val gap = c.x0 - prev.x1
                val newW = max(prev.x1, c.x1) - min(prev.x0, c.x0) + 1
                if (gap <= maxGap && newW <= bandH * 0.88) {
                    prev.x0 = min(prev.x0, c.x0)
                    prev.y0 = min(prev.y0, c.y0)
                    prev.x1 = max(prev.x1, c.x1)
                    prev.y1 = max(prev.y1, c.y1)
                    prev.area += c.area
                } else {
                    digits += c.copy()
                }
            }
        }

        val recognized = mutableListOf<Triple<Int, Int, Char>>()
        var exactMatches = 0
        var totalDigits = 0
        for (d in digits) {
            if (d.h < bandH * 0.60) continue
            if (d.w < d.h * 0.34) {
                recognized += Triple(d.x0, d.x1, '1')
                exactMatches++
                totalDigits++
                continue
            }
            val (ch, dist) = classifyDigitBox(mask, w, h, d.x0, d.y0, d.x1, d.y1)
            if (ch != null) {
                recognized += Triple(d.x0, d.x1, ch)
                if (dist == 0) exactMatches++
                totalDigits++
            }
        }
        if (totalDigits < 2) return null

        val dotTol = max(4, (bandH * 0.10).toInt())
        val sb = StringBuilder()
        var hasDot = false
        for (i in recognized.indices) {
            val (x0, _, ch) = recognized[i]
            if (i > 0) {
                val px1 = recognized[i - 1].second
                val dotBetween = dots.any { dot ->
                    val cx = (dot.x0 + dot.x1) / 2.0
                    cx >= px1 - dotTol && cx <= x0 + dotTol
                }
                if (dotBetween && !hasDot) {
                    sb.append('.')
                    hasDot = true
                }
            }
            sb.append(ch)
        }
        val rawStr = sb.toString()
        val parsed = parseScaleValue(rawStr, hasDot, exactMatches, totalDigits) ?: return null
        return parsed
    }

    private fun parseScaleValue(
        rawStr: String,
        hasDot: Boolean,
        exactMatches: Int,
        totalDigits: Int,
    ): ScaleReading? {
        val exactRatio = exactMatches.toDouble() / totalDigits.coerceAtLeast(1)
        val direct = rawStr.toDoubleOrNull()
        if (direct != null && direct in 25.0..300.0 && (hasDot || rawStr.length in 2..3)) {
            val conf = (0.72 + (if (hasDot) 0.16 else 0.0) + exactRatio * 0.08).coerceIn(0.4, 0.96)
            return ScaleReading(direct, conf, rawStr, "7seg")
        }
        // Handle missed tiny decimal dot on 4-digit displays (e.g. "7665" -> 76.65).
        if (!hasDot && rawStr.length == 4 && rawStr.all { it.isDigit() }) {
            val implied = rawStr.substring(0, 2).toInt() + rawStr.substring(2).toInt() / 100.0
            if (implied in 25.0..99.99) {
                val conf = (0.58 + exactRatio * 0.14).coerceIn(0.4, 0.78)
                return ScaleReading(implied, conf, "$rawStr->$implied", "7seg")
            }
        }
        return null
    }

    private fun classifyDigitBox(mask: ByteArray, w: Int, h: Int, dx0: Int, dy0: Int, dx1: Int, dy1: Int): Pair<Char?, Int> {
        val dw = dx1 - dx0 + 1
        val dh = dy1 - dy0 + 1
        fun frac(rx0: Double, ry0: Double, rx1: Double, ry1: Double): Double {
            val xA = (dx0 + (rx0 * dw).toInt()).coerceIn(0, w - 1)
            val xB = (dx0 + (rx1 * dw).toInt()).coerceIn(xA, w - 1)
            val yA = (dy0 + (ry0 * dh).toInt()).coerceIn(0, h - 1)
            val yB = (dy0 + (ry1 * dh).toInt()).coerceIn(yA, h - 1)
            var cnt = 0
            val tot = max(1, (xB - xA + 1) * (yB - yA + 1))
            for (y in yA..yB) {
                val row = y * w
                for (x in xA..xB) if (mask[row + x].toInt() == 1) cnt++
            }
            return cnt.toDouble() / tot
        }
        val zones = doubleArrayOf(
            frac(0.22, 0.00, 0.78, 0.20), // a
            frac(0.74, 0.12, 1.00, 0.45), // b
            frac(0.74, 0.55, 1.00, 0.88), // c
            frac(0.22, 0.80, 0.78, 1.00), // d
            frac(0.00, 0.55, 0.26, 0.88), // e
            frac(0.00, 0.12, 0.26, 0.45), // f
            frac(0.22, 0.41, 0.78, 0.59), // g
        )
        var bits = 0
        for (i in zones.indices) if (zones[i] > 0.24) bits = bits or (1 shl i)
        CANONICAL.firstOrNull { it.first == bits }?.let { return it.second to 0 }
        val near = CANONICAL.filter { (it.first xor bits).countOneBits() == 1 }.map { it.second }.distinct()
        return if (near.size == 1) near.single() to 1 else null to 9
    }

    private fun buildBinaryMask(pixels: IntArray, w: Int, h: Int, brightForeground: Boolean): ByteArray {
        val lum = IntArray(w * h)
        var maxLum = 0
        var sumLum = 0L
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val l = (299 * r + 587 * g + 114 * b) / 1000
            lum[i] = l
            if (l > maxLum) maxLum = l
            sumLum += l
        }
        val meanLum = (sumLum / max(1, lum.size)).toInt()
        val mask = ByteArray(w * h)
        if (brightForeground) {
            val thresh = max(145, (maxLum * 0.66).toInt())
            for (i in lum.indices) if (lum[i] >= thresh) mask[i] = 1
        } else {
            val thresh = max(25, meanLum - 35)
            for (i in lum.indices) if (lum[i] <= thresh) mask[i] = 1
        }
        return mask
    }

    private fun morphMax(src: ByteArray, w: Int, h: Int, r: Int): ByteArray {
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var on = 0
                val y0 = max(0, y - r); val y1 = min(h - 1, y + r)
                val x0 = max(0, x - r); val x1 = min(w - 1, x + r)
                loop@ for (yy in y0..y1) {
                    val row = yy * w
                    for (xx in x0..x1) if (src[row + xx].toInt() == 1) { on = 1; break@loop }
                }
                out[y * w + x] = on.toByte()
            }
        }
        return out
    }

    private fun morphMin(src: ByteArray, w: Int, h: Int, r: Int): ByteArray {
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var on = 1
                val y0 = max(0, y - r); val y1 = min(h - 1, y + r)
                val x0 = max(0, x - r); val x1 = min(w - 1, x + r)
                loop@ for (yy in y0..y1) {
                    val row = yy * w
                    for (xx in x0..x1) if (src[row + xx].toInt() == 0) { on = 0; break@loop }
                }
                out[y * w + x] = on.toByte()
            }
        }
        return out
    }

    private fun connectedComponents(mask: ByteArray, w: Int, h: Int): List<Comp> {
        val seen = ByteArray(w * h)
        val comps = mutableListOf<Comp>()
        val stack = IntArray(w * h)
        for (i in mask.indices) {
            if (mask[i].toInt() != 1 || seen[i].toInt() == 1) continue
            seen[i] = 1
            var sp = 0
            stack[sp++] = i
            var x0 = i % w; var x1 = x0
            var y0 = i / w; var y1 = y0
            var area = 0
            while (sp > 0) {
                val p = stack[--sp]
                area++
                val px = p % w
                val py = p / w
                if (px < x0) x0 = px else if (px > x1) x1 = px
                if (py < y0) y0 = py else if (py > y1) y1 = py
                if (px > 0 && mask[p - 1].toInt() == 1 && seen[p - 1].toInt() == 0) { seen[p - 1] = 1; stack[sp++] = p - 1 }
                if (px + 1 < w && mask[p + 1].toInt() == 1 && seen[p + 1].toInt() == 0) { seen[p + 1] = 1; stack[sp++] = p + 1 }
                if (py > 0 && mask[p - w].toInt() == 1 && seen[p - w].toInt() == 0) { seen[p - w] = 1; stack[sp++] = p - w }
                if (py + 1 < h && mask[p + w].toInt() == 1 && seen[p + w].toInt() == 0) { seen[p + w] = 1; stack[sp++] = p + w }
            }
            comps += Comp(x0, y0, x1, y1, area)
        }
        return comps
    }

    private fun cropPixels(src: IntArray, w: Int, h: Int, lx: Float, ty: Float, rx: Float, by: Float): Triple<IntArray, Int, Int>? {
        val x0 = (w * lx).toInt().coerceIn(0, w - 1)
        val x1 = (w * rx).toInt().coerceIn(x0 + 1, w)
        val y0 = (h * ty).toInt().coerceIn(0, h - 1)
        val y1 = (h * by).toInt().coerceIn(y0 + 1, h)
        val cw = x1 - x0; val ch = y1 - y0
        if (cw < 24 || ch < 16) return null
        val dst = IntArray(cw * ch)
        for (y in 0 until ch) System.arraycopy(src, (y0 + y) * w + x0, dst, y * cw, cw)
        return Triple(dst, cw, ch)
    }

    private fun downscaleForVision(bmp: Bitmap, maxDim: Int): Bitmap {
        val m = max(bmp.width, bmp.height)
        if (m <= maxDim) return bmp
        val s = maxDim.toFloat() / m
        return Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * s).toInt()), max(1, (bmp.height * s).toInt()), true)
    }
}
