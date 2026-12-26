package com.fitdecoded.india

import com.fitdecoded.india.ui.components.FIGURE_ASPECT
import com.fitdecoded.india.ui.components.figureFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleFigureTest {
    @Test
    fun figureKeepsItsShapeAndStaysCentredOnEveryScreen() {
        // Half-widths and heights of the picture: small phone, phone, tablet portrait, tablet landscape
        listOf(110f to 236f, 150f to 236f, 320f to 356f, 600f to 356f).forEach { (w, h) ->
            listOf(0f, w).forEach { left ->
                val f = figureFrame(left, w, h)
                assertEquals(FIGURE_ASPECT, f.width / f.height, 0.001f)
                assertEquals(left + w / 2f, f.center.x, 0.01f)
                assertEquals(h / 2f, f.center.y, 0.01f)
                assertTrue(f.left >= left - 0.01f && f.right <= left + w + 0.01f)
                assertTrue(f.top >= -0.01f && f.bottom <= h + 0.01f)
            }
        }
    }
}
