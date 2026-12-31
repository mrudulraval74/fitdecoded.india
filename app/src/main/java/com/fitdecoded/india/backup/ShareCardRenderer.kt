package com.fitdecoded.india.backup

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.fitdecoded.india.R
import com.fitdecoded.india.backup.ShareCard.Kind
import com.fitdecoded.india.backup.ShareCard.Stat
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot

/** Everything the user chose on the share page for one card. */
data class ShareDesign(
    val card: ShareCard,
    val look: ShareLook = ShareLook.DARK,
    val size: ShareSize = ShareSize.STORY,
    val quote: String? = null,
    /** Labels of the numbers the user switched off. */
    val hidden: Set<String> = emptySet(),
    /** The user's own background photo, how far it is zoomed in, and its offset in card pixels. */
    val photo: Bitmap? = null,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
)

/**
 * Draws the social cards. The preview and the shared file come from the same drawing code: the preview only passes a
 * smaller [render] scale. Every card is built from the bottom up (follow line, quote, numbers), so the picture above
 * takes whatever room is left and nothing overlaps when a name or a quote is long.
 */
class ShareCardRenderer(private val context: Context) {

    private val pictures = ConcurrentHashMap<Int, Bitmap>()
    private fun picture(res: Int): Bitmap = pictures.getOrPut(res) {
        BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inScaled = false })
    }

    /** Space Grotesk for numbers and headlines, Inter for small text: the app's own fonts, at fixed weights. */
    private val display by lazy { font(R.font.space_grotesk, 700) }
    private val displaySemi by lazy { font(R.font.space_grotesk, 600) }
    private val body by lazy { font(R.font.inter, 500) }

    private fun font(res: Int, weight: Int): Typeface {
        val p = Paint().apply { typeface = runCatching { ResourcesCompat.getFont(context, res) }.getOrNull() ?: Typeface.DEFAULT_BOLD }
        p.fontVariationSettings = "'wght' $weight"
        return p.typeface
    }

    fun render(d: ShareDesign, scale: Float = 1f): Bitmap {
        val onPhoto = d.photo != null
        // A sticker on the user's own photo is a finished post; without a photo it is a cut-out label.
        val h = if (d.size == ShareSize.STICKER && onPhoto) ShareSize.POST.h else d.size.h
        val bmp = Bitmap.createBitmap((d.size.w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        Page(c, d, d.size.w.toFloat(), h.toFloat()).draw()
        return bmp
    }

    /** Colours of one look: [bg] with an optional [glow], and [fade] is what the athlete's body melts into. */
    private class Skin(val bg: Int, val glow: Int?, val ink: Int, val accent: Int, val lowerInk: Int, val lowerAccent: Int, val fade: Int)

    private inner class Page(private val c: Canvas, private val d: ShareDesign, private val w: Float, private val h: Float) {
        private val card = d.card
        private val stats = card.stats.filter { it.label !in d.hidden }
        private val left = SIDE
        private val right = w - SIDE
        private val width = right - left
        private val top = d.size.top.toFloat()
        private val bottom = h - d.size.bottom
        private val square = d.size == ShareSize.SQUARE

        private val skin: Skin = when (d.look) {
            ShareLook.DARK -> Skin(NIGHT, 0xFF3A5A4C.toInt(), WHITE, LIME, WHITE, LIME, 0xFF0B1113.toInt())
            ShareLook.GREEN -> Skin(LIME, null, INK, INK, WHITE, LIME, INK)
            ShareLook.LIGHT -> Skin(PAPER, null, INK, INK, WHITE, LIME, INK)
        }

        fun draw() {
            when {
                d.size == ShareSize.STICKER -> sticker()
                card.kind == Kind.COMPARE -> compare()
                d.photo != null -> ownPhoto(d.photo)
                else -> when (card.kind) {
                    Kind.WORKOUT -> athlete(R.drawable.share_athlete_front)
                    Kind.RECORD -> athlete(R.drawable.share_athlete_back)
                    Kind.MEAL -> meal()
                    Kind.STREAK -> streak()
                    Kind.WEEK -> week()
                    else -> numbers()
                }
            }
        }

        // ---------- Cards ----------

        /** A huge word (workout) or number (record) with a person in front of it. */
        private fun athlete(person: Int) {
            background()
            val record = card.kind == Kind.RECORD
            // Measure the lower block first; the person fills the room above it.
            val under = followAndQuoteTop(bottom)
            val statsTop = if (stats.isEmpty()) under else under - STATS_H - GAP
            val pill = card.pill
            val head = if (record) fit(card.title, width, if (square) 150f else 250f, 128f, 2)
                else fit(card.bigWithUnit, width, 220f, if (square) 160f else 222f, 1)
            val lineH = if (pill != null) 76f else 44f
            val headTop = statsTop - GAP - lineH - 26f - head.below - head.height
            header(skin.ink)
            val wordTop = top + HEADER_H
            val room = headTop - wordTop
            val word = fit(if (record) card.big else card.title, w - 88f, room * (if (record) 0.72f else 0.62f), if (record) 640f else 480f, 2, tight = -0.075f)
            draw(word, w / 2, wordTop, skin.accent, Paint.Align.CENTER)
            // The face (or the back down to the shoulder blades) stays clear of the number, and the head covers part of the word.
            val img = picture(person)
            val visible = img.height * (if (record) 0.42f else 0.37f)
            val scale = (room * 0.70f / visible).coerceIn(0.55f, 1.3f)
            val iw = img.width * scale
            val headY = headTop - visible * scale - 16f
            val centre = if (record) 0.5f else FRONT_FACE_X
            bitmap(img, RectF(w / 2 - iw * centre, headY, w / 2 - iw * centre + iw, headY + img.height * scale))
            fade(headTop - (if (record) 190f else 110f) * minOf(1f, scale), headTop + 40f, skin.fade)

            draw(head, left, headTop, skin.lowerInk)
            val lineY = headTop + head.height + head.below + 26f
            text(card.label, left, lineY + lineH / 2 + 14f, body, 40f, skin.lowerInk, maxWidth = if (pill != null) width * 0.44f else width)
            if (pill != null) pill(pill, right, lineY)
            if (stats.isNotEmpty()) statsRow(statsTop, skin.lowerInk)
            quoteAndFollow(skin.lowerInk, skin.lowerAccent)
        }

        /** The dish on a warm background, with protein as the main number. */
        private fun meal() {
            val yellow = d.look == ShareLook.DARK
            val bg = if (yellow) MANGO else skin.bg
            c.drawColor(bg)
            header(INK)
            val under = followAndQuoteTop(bottom)
            val statsTop = under - STATS_H - GAP
            val titleTop = top + HEADER_H
            val titleH = (statsTop - titleTop) * (if (square) 0.52f else 0.46f)
            val title = fit(card.title, width * 0.62f, titleH, 168f, 3).takeIf { it.size >= 96f } ?: fit(card.title, width * 0.9f, titleH * 0.8f, 168f, 3)
            // The largest dish that clears every line of the title; it may run off the right edge a little.
            val lines = titleBoxes(title, left, titleTop)
            var size = 960f
            var cx: Float; var cy: Float
            do {
                size -= 10f
                cx = w - size * 0.36f; cy = statsTop - 26f - size / 2
            } while (size > 200f && (cy - size / 2 < top + HEADER_H - 20f || lines.any { box ->
                hypot(cx - cx.coerceIn(box.left, box.right), cy - cy.coerceIn(box.top, box.bottom)) < size / 2 + 22f
            }))
            shadow(cx, cy + 36f, size / 2 - 14f, if (yellow) 0x665A3B00 else 0x4D101719)
            val own = card.dishPhotoPath?.let { decodeFile(it, 1000) }
            if (own != null) roundPhoto(own, cx, cy, size / 2)
            else picture(R.drawable.share_bowl).let { b ->
                val bh = size * b.height / b.width
                bitmap(b, RectF(cx - size / 2, cy - bh / 2, cx + size / 2, cy + bh / 2))
            }
            draw(title, left, titleTop, INK)
            // Protein badge.
            val r = if (square) 122f else 168f
            val bx = left + r - 6f; val by = statsTop - 40f - r
            c.save(); c.rotate(-8f, bx, by)
            c.drawCircle(bx, by, r, fill(INK))
            val num = fit(card.bigWithUnit, r * 1.6f, r, r * 0.68f, 1)
            draw(num, bx, by - num.height + r * 0.14f, WHITE, Paint.Align.CENTER)
            text(card.label, bx, by + r * 0.52f, body, r * 0.25f, WHITE, Paint.Align.CENTER)
            c.restore()
            statsRow(statsTop, INK)
            quoteAndFollow(INK, INK)
        }

        /** The number of days, filled with a picture. */
        private fun streak() {
            background(glow = false)
            header(skin.ink)
            val under = followAndQuoteTop(bottom)
            val barsH = if (square) 64f else 112f
            val barsTop = under - barsH - GAP
            val words = fit(card.label, width, if (square) 190f else 330f, if (square) 104f else 152f, 2)
            val wordsTop = barsTop - words.height - words.below - 40f
            val numTop = top + HEADER_H
            val num = fit(card.big, w - 72f, wordsTop - numTop - 56f, 980f, 1, tight = -0.08f)
            val y = numTop + (wordsTop - 56f - numTop - num.height) / 2
            val tex = picture(R.drawable.share_texture)
            val shader = BitmapShader(tex, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
                val s = maxOf(w / tex.width, num.height / tex.height)
                setLocalMatrix(Matrix().apply { postScale(s, s); postTranslate(0f, y) })
            }
            // Lined up with the text on the left, minus the blank strip every big digit carries.
            draw(num, left - num.size * 0.03f, y, if (d.look == ShareLook.DARK) WHITE else INK, shader = shader.takeIf { d.look != ShareLook.GREEN })
            draw(words, left, wordsTop, skin.ink)
            val n = (card.big.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 30)
            val slot = width / 30f
            val bar = fill(if (d.look == ShareLook.DARK) LIME else INK)
            for (i in 0 until n) {
                val bh = barsH * (0.42f + 0.58f * i / 29f)
                c.drawRoundRect(left + i * slot, barsTop + barsH - bh, left + i * slot + slot * 0.7f, barsTop + barsH, 9f, 9f, bar)
            }
            quoteAndFollow(skin.ink, skin.accent)
        }

        /** Seven days in tiles: training days, protein, steps. */
        private fun week() {
            background(glow = false)
            header(skin.ink)
            val titleTop = top + HEADER_H
            val title = fit(card.title, width, if (square) 110f else 310f, 170f, 2)
            draw(title, left, titleTop, skin.ink)
            val t = titleTop + title.height + title.below + 36f
            val b = followAndQuoteTop(bottom) - GAP
            val gap = 26f
            val barsH = (b - t) * (if (square) 0.46f else 0.40f)
            val tileB = b - barsH - gap
            val split = if (stats.isEmpty()) right else left + width * 0.56f
            photoTile(R.drawable.hero_train_workout, RectF(left, t, split, tileB), 0.72f)
            val tileH = (tileB - t - gap * (stats.take(2).size - 1)) / stats.take(2).size.coerceAtLeast(1)
            stats.take(2).forEachIndexed { i, s ->
                val r = RectF(split + gap, t + i * (tileH + gap), right, t + i * (tileH + gap) + tileH)
                val dark = i == 1
                val fill = when { !dark -> MANGO; d.look == ShareLook.DARK -> SLATE; else -> INK }
                c.drawRoundRect(r, R_TILE, R_TILE, fill(fill))
                val ink = if (dark) LIME else INK
                val small = if (dark) WHITE else INK
                if (tileH < 150f) {
                    // A low tile has room for one line only.
                    val v = fit(s.value, r.width() * 0.45f, 40f, 58f, 1)
                    draw(v, r.left + 28f, r.centerY() - v.height / 2, ink)
                    val x = r.left + 28f + paint(display, v.size, ink, v.tight).measureText(s.value) + 16f
                    text(s.label, x, r.centerY() + v.height / 2, body, 32f, small, maxWidth = r.right - 20f - x)
                } else {
                    val v = fit(s.value, r.width() - 60f, tileH * 0.33f, 92f, 1)
                    val capt = (tileH * 0.2f).coerceIn(24f, 38f)
                    val base = r.centerY() + (v.height + capt * 1.6f) / 2 + 4f
                    draw(v, r.left + 30f, base - capt * 1.6f - v.height, ink)
                    text(s.label, r.left + 32f, base, body, capt, small, maxWidth = r.width() - 60f)
                }
            }
            val panel = RectF(left, b - barsH, right, b)
            val onLime = d.look != ShareLook.GREEN
            c.drawRoundRect(panel, R_TILE, R_TILE, fill(if (onLime) LIME else INK))
            val ink = if (onLime) INK else LIME
            val slot = (panel.width() - 72f) / 7f
            val base = panel.bottom - 74f
            card.week.take(7).forEachIndexed { i, (day, v) ->
                val x = panel.left + 36f + i * slot
                val bh = if (v <= 0f) 20f else (base - panel.top - 36f) * v.coerceIn(0.12f, 1f)
                c.drawRoundRect(x + 9f, base - bh, x + slot - 9f, base, 18f, 18f, fill(if (v <= 0f) (ink and 0xFFFFFF) or 0x38000000 else ink))
                text(day, x + slot / 2, base + 50f, displaySemi, 36f, ink, Paint.Align.CENTER)
            }
            quoteAndFollow(skin.ink, skin.accent)
        }

        /** Sleep, steps, fasting, a day, a level: one large number over a wide photo. */
        private fun numbers() {
            background(glow = false)
            header(skin.ink)
            val under = followAndQuoteTop(bottom)
            val statsTop = if (stats.isEmpty()) under else under - STATS_H - GAP
            val numTop = top + HEADER_H
            val num = fit(card.bigWithUnit, width, if (square) 190f else 300f, 420f, 1, tight = -0.065f)
            draw(num, left - num.size * 0.015f, numTop, skin.accent)
            val label = fit(card.label, width, if (square) 70f else 170f, 78f, if (square) 1 else 2)
            val labelTop = numTop + num.height + num.below + 38f
            draw(label, left, labelTop, skin.ink)
            val t = labelTop + label.height + label.below + 40f
            if (statsTop - GAP - t > 130f) photoTile(card.picture, RectF(left, t, right, statsTop - GAP), 0.76f, 1.3f)
            if (stats.isNotEmpty()) statsRow(statsTop, skin.ink)
            quoteAndFollow(skin.ink, skin.accent)
        }

        /** Two progress photos side by side. Only drawn after the user turns their photos on. */
        private fun compare() {
            background(glow = false)
            header(skin.ink)
            val title = fit(card.title, width, if (square) 120f else 200f, 190f, 1)
            draw(title, left, top + HEADER_H, skin.accent)
            val t = top + HEADER_H + title.height + title.below + 40f
            val b = followAndQuoteTop(bottom) - GAP
            val gap = 24f; val slot = (width - gap) / 2
            listOf("Before" to card.before, "After" to card.after).forEachIndexed { i, (name, p) ->
                val r = RectF(left + i * (slot + gap), t, left + i * (slot + gap) + slot, b)
                c.drawRoundRect(r, R_TILE, R_TILE, fill(SLATE))
                p?.let { decodeFile(it.first, 1200) }?.let { clippedCover(it, r, 0.5f) }
                val tag = "$name, ${p?.second ?: ""}"
                val paint = paint(displaySemi, 34f, if (i == 0) WHITE else INK)
                while (paint.measureText(tag) > slot - 88f) paint.textSize -= 1f
                val tw = paint.measureText(tag)
                c.drawRoundRect(r.left + 20f, r.bottom - 88f, r.left + 68f + tw, r.bottom - 20f, 34f, 34f, fill(if (i == 0) INK else LIME))
                c.drawText(tag, r.left + 44f, r.bottom - 42f, paint)
            }
            quoteAndFollow(skin.ink, skin.accent)
        }

        /** The user's own photo fills the card. The words sit on a dark layer or a solid panel, so any photo works. */
        private fun ownPhoto(photo: Bitmap) {
            coverWithPan(photo)
            val panel = d.look != ShareLook.DARK
            val ink = if (panel) INK else WHITE
            val low = if (panel) bottom - 20f else bottom
            val inset = if (panel) 24f else 0f
            val under = followAndQuoteTop(low)
            val statsTop = if (stats.isEmpty()) under else under - STATS_H - GAP
            val num = fit(card.bigWithUnit, width - inset, if (square) 150f else 230f, if (square) 210f else 300f, 1, tight = -0.065f)
            val name = when (card.kind) { Kind.RECORD -> card.title.removePrefix(card.unit).trim(); Kind.MEAL -> "protein in ${card.title}"; else -> card.label }
            val label = fit(name, width - inset, 120f, 56f, 2)
            val labelTop = statsTop - label.height - label.below - GAP
            val numTop = labelTop - num.height - num.below - 34f
            if (panel) c.drawRoundRect(36f, numTop - 56f, w - 36f, low + 40f, 56f, 56f, fill(skin.bg))
            else fade(numTop - 330f, numTop + 30f, 0xFF0B1113.toInt(), 0.92f)
            // The name and date stay readable on a bright sky too.
            val shadeEnd = top + 250f
            c.drawRect(0f, 0f, w, shadeEnd, Paint(Paint.DITHER_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, shadeEnd, intArrayOf(0xB80B1113.toInt(), 0xB80B1113.toInt(), 0x000B1113), floatArrayOf(0f, (top + 40f) / shadeEnd, 1f), Shader.TileMode.CLAMP)
            })
            header(WHITE)
            draw(num, left - num.size * 0.015f, numTop, if (panel) INK else LIME)
            draw(label, left, labelTop, ink)
            if (stats.isNotEmpty()) statsRow(statsTop, ink)
            quoteAndFollow(ink, if (panel) INK else LIME, low)
        }

        /** A tilted label: on a clear background, or placed on the user's photo. */
        private fun sticker() {
            if (d.photo != null) coverWithPan(d.photo)
            val (bg, ink) = when (d.look) { ShareLook.DARK -> INK to WHITE; ShareLook.GREEN -> LIME to INK; ShareLook.LIGHT -> WHITE to INK }
            val accent = if (d.look == ShareLook.DARK) LIME else ink
            val bw = 860f; val pad = 70f; val inner = bw - pad * 2
            val head = when (card.kind) { Kind.WORKOUT -> "${card.tab} done"; Kind.RECORD -> card.label; Kind.WEEK -> "My week"; else -> card.title }
            val line = when (card.kind) { Kind.RECORD -> card.title.removePrefix(card.unit).trim(); Kind.MEAL -> "protein"; else -> card.label }
            val title = fit(head, inner, 120f, 62f, 2)
            val num = fit(card.bigWithUnit, inner, 230f, 300f, 1, tight = -0.065f)
            val label = fit(line, inner, 100f, 50f, 2)
            val bh = pad * 2 + title.height + title.below + 36f + num.height + num.below + 32f + label.height + label.below + 44f + 28f
            val x = (w - bw) / 2; val y = if (d.photo != null) 150f else (h - bh) / 2
            c.save(); c.rotate(-5f, w / 2, y + bh / 2)
            if (d.photo != null) c.drawRoundRect(x, y + 26f, x + bw, y + bh + 26f, 80f, 80f, fill(0x73000000).apply { maskFilter = BlurMaskFilter(40f, BlurMaskFilter.Blur.NORMAL) })
            c.drawRoundRect(x, y, x + bw, y + bh, 80f, 80f, fill(bg))
            var ty = y + pad
            draw(title, x + pad, ty, ink); ty += title.height + title.below + 36f
            draw(num, x + pad - num.size * 0.015f, ty, accent); ty += num.height + num.below + 32f
            draw(label, x + pad, ty, ink)
            text("FitDecoded", x + pad, y + bh - pad, display, 38f, ink)
            text(ShareLinks.HANDLE, x + bw - pad, y + bh - pad, displaySemi, 34f, ink, Paint.Align.RIGHT)
            c.restore()
        }

        // ---------- Shared parts ----------

        private fun background(glow: Boolean = true) {
            c.drawColor(skin.bg)
            val g = skin.glow ?: return
            if (glow) c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply {
                shader = RadialGradient(w / 2, h * 0.40f, h * 0.56f, intArrayOf(g, 0xFF14221F.toInt(), skin.fade), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            })
        }

        private fun header(ink: Int) {
            text("FitDecoded", left, top + 36f, display, 50f, ink)
            text(card.date, right, top + 36f, displaySemi, 42f, ink, Paint.Align.RIGHT, maxWidth = width * 0.6f)
        }

        // Same value as LineBreaker.BREAK_STRATEGY_BALANCED, which needs Android 10.
        @android.annotation.SuppressLint("WrongConstant")
        private fun quoteLayout(ink: Int): StaticLayout? = d.quote?.let { q ->
            val size = if (square) 42f else 48f
            val p = TextPaint(paint(displaySemi, size, ink))
            val full = "“$q”"
            StaticLayout.Builder.obtain(full, 0, full.length, p, width.toInt())
                .setLineSpacing(0f, 1.02f).setIncludePad(false).setMaxLines(3).setEllipsize(TextUtils.TruncateAt.END)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).build()
        }

        /** Where the quote (or the follow line, without a quote) starts when the card ends at [low]. */
        private fun followAndQuoteTop(low: Float): Float = low - FOLLOW_H - (quoteLayout(INK)?.let { it.height + 42f } ?: 0f)

        private fun quoteAndFollow(ink: Int, accent: Int, low: Float = bottom) {
            quoteLayout(accent)?.let { q ->
                c.save(); c.translate(left, followAndQuoteTop(low)); q.draw(c); c.restore()
            }
            // Pictures can't hold links, so the card shows the names people can search for.
            val y = low - 4f; val size = 33f
            instagramMark(left, y - 28f, 34f, ink)
            text(ShareLinks.HANDLE, left + 46f, y, displaySemi, size, ink)
            val p = paint(displaySemi, size, ink)
            val tw = p.measureText(ShareLinks.PLAY_LINE)
            c.drawText(ShareLinks.PLAY_LINE, right - tw, y, p)
            playMark(right - tw - 38f, y - 26f, 28f, ink)
        }

        private fun instagramMark(x: Float, y: Float, s: Float, color: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = s * 0.1f }
            c.drawRoundRect(x + 2, y + 2, x + s - 2, y + s - 2, s * 0.28f, s * 0.28f, p)
            c.drawCircle(x + s / 2, y + s / 2, s * 0.2f, p)
            c.drawCircle(x + s * 0.72f, y + s * 0.28f, s * 0.055f, fill(color))
        }

        private fun playMark(x: Float, y: Float, s: Float, color: Int) {
            c.drawPath(Path().apply { moveTo(x + s * 0.1f, y); lineTo(x + s, y + s / 2); lineTo(x + s * 0.1f, y + s); close() },
                fill(color).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 3f; strokeJoin = Paint.Join.ROUND })
        }

        /** Up to four numbers in a row, [STATS_H] tall. Everything shrinks together when they don't fit. */
        private fun statsRow(y: Float, ink: Int) {
            val shown = stats.take(4)
            if (shown.isEmpty()) return
            val v = paint(display, 78f, ink, -0.03f); val l = paint(body, 38f, ink)
            fun widths() = shown.map { maxOf(v.measureText(it.value), l.measureText(it.label)) }
            while (widths().sum() + 36f * (shown.size - 1) > width && v.textSize > 34f) { v.textSize -= 2f; l.textSize = maxOf(26f, l.textSize - 0.7f) }
            val each = widths()
            val maxEach = (width - 36f * (shown.size - 1)) / shown.size
            val gap = if (shown.size == 1) 0f else ((width - each.sum()) / (shown.size - 1)).coerceIn(36f, 150f)
            var x = left
            shown.forEachIndexed { i, s ->
                val limit = if (each.sum() > width) maxEach else each[i] + 1f
                c.drawText(clip(s.value, v, limit), x, y + 56f, v)
                c.drawText(clip(s.label, l, limit), x, y + STATS_H - 10f, l)
                x += minOf(each[i], limit) + gap
            }
        }

        private fun pill(label: String, rightX: Float, y: Float) {
            val p = paint(display, 42f, INK)
            while (p.measureText(label) > width * 0.52f && p.textSize > 26f) p.textSize -= 1f
            val tw = p.measureText(label)
            c.drawRoundRect(rightX - tw - 72f, y, rightX, y + 76f, 38f, 38f, fill(LIME))
            c.drawText(label, rightX - tw - 36f, y + 38f + p.textSize * CAP / 2, p)
        }

        private fun photoTile(res: Int, r: RectF, focusX: Float, zoom: Float = 1f) = clippedCover(picture(res), r, focusX, zoom)

        private fun clippedCover(b: Bitmap, r: RectF, focusX: Float, zoom: Float = 1f) {
            c.save()
            c.clipPath(Path().apply { addRoundRect(r, R_TILE, R_TILE, Path.Direction.CW) })
            val s = maxOf(r.width() / b.width, r.height() / b.height) * zoom
            val bw = b.width * s; val bh = b.height * s
            val x = (r.centerX() - bw * focusX).coerceIn(r.right - bw, r.left)
            bitmap(b, RectF(x, r.centerY() - bh / 2, x + bw, r.centerY() + bh / 2))
            c.restore()
        }

        private fun roundPhoto(b: Bitmap, cx: Float, cy: Float, r: Float) {
            c.save()
            c.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
            val s = 2 * r / minOf(b.width, b.height)
            bitmap(b, RectF(cx - b.width * s / 2, cy - b.height * s / 2, cx + b.width * s / 2, cy + b.height * s / 2))
            c.restore()
            c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 14f; color = WHITE })
        }

        private fun coverWithPan(b: Bitmap) {
            val s = maxOf(w / b.width, h / b.height) * d.zoom.coerceIn(1f, MAX_ZOOM)
            val bw = b.width * s; val bh = b.height * s
            val x = ((w - bw) / 2 + d.panX).coerceIn(w - bw, 0f)
            val y = ((h - bh) / 2 + d.panY).coerceIn(h - bh, 0f)
            bitmap(b, RectF(x, y, x + bw, y + bh))
        }

        /** Clear at [from], full [color] at [to] and below. */
        private fun fade(from: Float, to: Float, color: Int, strength: Float = 1f) {
            val solid = (color and 0xFFFFFF) or ((255 * strength).toInt() shl 24)
            c.drawRect(0f, from, w, h, Paint(Paint.DITHER_FLAG).apply {
                shader = LinearGradient(0f, from, 0f, to, color and 0xFFFFFF, solid, Shader.TileMode.CLAMP)
            })
        }

        private fun shadow(cx: Float, cy: Float, r: Float, color: Int) =
            c.drawCircle(cx, cy, r, fill(color).apply { maskFilter = BlurMaskFilter(56f, BlurMaskFilter.Blur.NORMAL) })

        private fun bitmap(b: Bitmap, dst: RectF) = c.drawBitmap(b, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG))

        // ---------- Text ----------

        private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        private fun paint(face: Typeface, size: Float, color: Int, tight: Float = 0f) =
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face; textSize = size; this.color = color; letterSpacing = tight }

        private fun clip(s: String, p: Paint, max: Float): String =
            if (p.measureText(s) <= max) s else TextUtils.ellipsize(s, TextPaint(p), max, TextUtils.TruncateAt.END).toString()

        private fun text(s: String, x: Float, y: Float, face: Typeface, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, maxWidth: Float = width) {
            val p = paint(face, size, color).apply { textAlign = align }
            while (p.measureText(s) > maxWidth && p.textSize > size * 0.7f) p.textSize -= 1f
            c.drawText(clip(s, p, maxWidth), x, y, p)
        }

        /** Draws the lines of [f]; [y] is the top of the capitals of the first line. */
        private fun draw(f: Fit, x: Float, y: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, shader: Shader? = null) {
            val p = paint(display, f.size, color, f.tight).apply { textAlign = align; this.shader = shader }
            f.lines.forEachIndexed { i, line -> c.drawText(line, x, y + f.size * f.rise + i * f.size * f.lead, p) }
        }

        /** The area each line of [f] covers when it is drawn at [x], [y]. */
        private fun titleBoxes(f: Fit, x: Float, y: Float): List<RectF> {
            val p = paint(display, f.size, INK, f.tight)
            return f.lines.mapIndexed { i, line ->
                val base = y + f.size * f.rise + i * f.size * f.lead
                RectF(x, base - f.size * f.rise, x + p.measureText(line), base + if (hangs(line)) f.size * 0.2f else 0f)
            }
        }

        private fun hangs(line: String) = line.any { it in "gjpqy,;Q" || it.code >= 0x900 }

        /** The largest size up to [max] at which [s] fits in [maxW] × [maxH], on at most [maxLines] lines. */
        private fun fit(s: String, maxW: Float, maxH: Float, max: Float, maxLines: Int, tight: Float = -0.05f): Fit {
            val p = paint(display, 100f, INK, tight)
            // Hindi and other Indian scripts have signs above and below the letters, so they get taller lines.
            val latin = s.all { it.code < 0x900 }
            val rise = if (latin) CAP else 0.92f; val lead = if (latin) 0.95f else 1.25f
            val words = s.trim().split(Regex("\\s+"))
            var best: Fit? = null; var bestWide = 0f
            for (n in 1..minOf(maxLines, words.size)) for (lines in splits(words, n)) {
                val widest = lines.maxOf { p.measureText(it) } / 100f
                val tall = rise + (n - 1) * lead + (if (latin) 0f else 0.25f)
                val size = minOf(max, maxW / widest, maxH / tall)
                // Of two equally large ways to break the lines, the more even one looks better.
                val even = best != null && lines.size == best.lines.size && size > best.size - 0.5f && widest < bestWide
                if (best == null || size > best.size + 0.5f || even) { best = Fit(lines, size, tight, rise, lead, size * tall, if (latin && hangs(lines.last())) size * 0.2f else 0f); bestWide = widest }
            }
            val b = best!!
            if (b.size >= MIN_TITLE) return b
            // Far too long: keep it readable and cut the end off.
            p.textSize = MIN_TITLE
            val layout = StaticLayout.Builder.obtain(s, 0, s.length, TextPaint(p), maxW.toInt()).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
            val lines = (0 until minOf(layout.lineCount, maxLines)).map { i ->
                val raw = s.substring(layout.getLineStart(i), if (i == maxLines - 1) s.length else layout.getLineEnd(i)).trim()
                clip(raw, p, maxW)
            }
            return Fit(lines, MIN_TITLE, tight, rise, lead, MIN_TITLE * (rise + (lines.size - 1) * lead), MIN_TITLE * 0.2f)
        }

        /** Every way to break [words] into [n] lines (names are short, so there are only a few). */
        private fun splits(words: List<String>, n: Int): List<List<String>> =
            if (n == 1) listOf(listOf(words.joinToString(" ")))
            else (1..words.size - n + 1).flatMap { i -> splits(words.drop(i), n - 1).map { listOf(words.take(i).joinToString(" ")) + it } }
    }

    /** Text that was measured to fit. [height] runs from the first capitals to the last baseline; [below] is what hangs under it (g, y, comma). */
    private class Fit(val lines: List<String>, val size: Float, val tight: Float, val rise: Float, val lead: Float, val height: Float, val below: Float)

    private fun decodeFile(path: String, maxDim: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxDim) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    companion object {
        const val MAX_ZOOM = 4f
        private const val SIDE = 72f
        /** From the top of the card to the headline, past the FitDecoded name and the date. */
        private const val HEADER_H = 98f
        private const val GAP = 46f
        private const val STATS_H = 124f
        private const val FOLLOW_H = 34f
        private const val R_TILE = 52f
        private const val MIN_TITLE = 44f
        /** Height of a capital letter or digit in Space Grotesk, as a part of the text size. */
        private const val CAP = 0.70f
        /** Where the face of the front athlete is, from the left. */
        private const val FRONT_FACE_X = 0.545f

        private const val INK = 0xFF101719.toInt()
        private const val NIGHT = 0xFF0C1214.toInt()
        private const val SLATE = 0xFF1E2B2F.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val PAPER = 0xFFEEF2EA.toInt()
        private const val LIME = 0xFFB8F36B.toInt()
        private const val MANGO = 0xFFF6C453.toInt()
    }
}
