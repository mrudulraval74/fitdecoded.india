package com.fitdecoded.india.domain

import kotlin.math.roundToInt

/**
 * The square of a photo that shows inside the round frame while adjusting the profile photo. [cx] and [cy] are its
 * middle in photo pixels. The square always stays inside the photo, so the frame never shows an empty edge.
 */
data class PhotoFrame(val width: Int, val height: Int, val cx: Float, val cy: Float, val zoom: Float) {
    /** Side of the visible square in photo pixels. */
    val side: Float get() = minOf(width, height) / zoom
    val left: Float get() = cx - side / 2
    val top: Float get() = cy - side / 2

    /** The finger moved by [dx], [dy], as a part of the frame's size: the photo follows it. */
    fun panned(dx: Float, dy: Float) = copy(cx = cx - dx * side, cy = cy - dy * side).kept()

    /** Zooms to [to]. The spot at [fx], [fy] (from the middle, as a part of the frame's size) stays under the fingers. */
    fun zoomed(to: Float, fx: Float = 0f, fy: Float = 0f): PhotoFrame {
        val next = copy(zoom = to.coerceIn(1f, MAX_ZOOM))
        val gone = side - next.side
        return next.copy(cx = cx + fx * gone, cy = cy + fy * gone).kept()
    }

    /** The square to cut out, in whole pixels that are all inside the photo. */
    fun crop(): Crop {
        val s = side.roundToInt().coerceIn(1, minOf(width, height))
        return Crop(left.roundToInt().coerceIn(0, width - s), top.roundToInt().coerceIn(0, height - s), s)
    }

    private fun kept(): PhotoFrame {
        val half = side / 2
        return copy(cx = cx.coerceIn(half, maxOf(half, width - half)), cy = cy.coerceIn(half, maxOf(half, height - half)))
    }

    data class Crop(val x: Int, val y: Int, val side: Int)

    companion object {
        const val MAX_ZOOM = 4f
        /** The largest square in the middle of the photo. */
        fun of(width: Int, height: Int) = PhotoFrame(width, height, width / 2f, height / 2f, 1f)
    }
}
