package com.fitdecoded.india

import com.fitdecoded.india.domain.PhotoFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Moving and zooming the profile photo inside its round frame. */
class PhotoFrameTest {
    private val wide = PhotoFrame.of(1600, 1000)

    @Test fun startsWithTheLargestSquareInTheMiddle() = assertEquals(PhotoFrame.Crop(300, 0, 1000), wide.crop())

    @Test fun draggingRightShowsWhatIsOnTheLeft() = assertEquals(PhotoFrame.Crop(200, 0, 1000), wide.panned(0.1f, 0f).crop())

    @Test fun neverLeavesThePhoto() {
        assertEquals(PhotoFrame.Crop(0, 0, 1000), wide.panned(9f, 9f).crop())
        assertEquals(PhotoFrame.Crop(600, 0, 1000), wide.panned(-9f, -9f).crop())
        val corner = wide.zoomed(4f).panned(-9f, -9f)
        assertEquals(PhotoFrame.Crop(1350, 750, 250), corner.crop())
        assertEquals(PhotoFrame.Crop(600, 0, 1000), corner.zoomed(1f).crop())
    }

    @Test fun zoomStaysInItsLimits() {
        assertEquals(1f, wide.zoomed(0.2f).zoom, 0f)
        assertEquals(PhotoFrame.MAX_ZOOM, wide.zoomed(50f).zoom, 0f)
    }

    @Test fun theSpotBetweenTheFingersStaysThere() {
        val before = wide.zoomed(2f)
        val after = before.zoomed(3f, fx = 0.25f, fy = -0.25f)
        assertEquals(before.cx + 0.25f * before.side, after.cx + 0.25f * after.side, 0.01f)
        assertEquals(before.cy - 0.25f * before.side, after.cy - 0.25f * after.side, 0.01f)
    }

    @Test fun oddAndTinyPhotosStillGiveASquareInside() {
        for ((w, h) in listOf(1 to 1, 3 to 1001, 999 to 7)) for (z in listOf(1f, 2.7f, 4f)) {
            val c = PhotoFrame.of(w, h).zoomed(z).panned(-3f, 3f).crop()
            assertTrue("$w x $h at $z gave $c", c.side >= 1 && c.x >= 0 && c.y >= 0 && c.x + c.side <= w && c.y + c.side <= h)
        }
    }
}
