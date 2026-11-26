package com.personal.padcraft

import com.personal.padcraft.domain.renderer.WallpaperCropEngine
import com.personal.padcraft.system.widget.PushedWidgetTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Review round 2: R2-P1-1 (redraw after reboot) and R2-P2-1 (wallpaper pan bounds). */
class Round2FixesTest {

    @Before
    fun reset() = PushedWidgetTracker.clearForTest()

    @Test
    fun freshProcessRedrawsEveryWidgetOnceThenOnlyBatteryOnes() {
        // After a reboot the process is new: render cache PNGs may exist on disk,
        // but nothing was pushed yet -> must redraw (else the placeholder sticks).
        assertTrue(PushedWidgetTracker.shouldRenderOnUpdate(42, needsPeriodicRefresh = false))
        PushedWidgetTracker.markPushed(42)
        assertFalse(PushedWidgetTracker.shouldRenderOnUpdate(42, needsPeriodicRefresh = false))
        assertTrue(PushedWidgetTracker.shouldRenderOnUpdate(42, needsPeriodicRefresh = true))
        // Removed widget id: a recycled id is treated as never pushed.
        PushedWidgetTracker.forget(42)
        assertTrue(PushedWidgetTracker.shouldRenderOnUpdate(42, needsPeriodicRefresh = false))
    }

    @Test
    fun panSlackIsZeroOnTheShortAxisAtZoomOne() {
        // 4000x3000 landscape photo in a 3000 px square: height fits exactly, width overflows.
        val (sx, sy) = WallpaperCropEngine.panSlackPx(4000, 3000, 3000, zoom = 1f)
        assertEquals(500f, sx, 0.01f)
        assertEquals(0f, sy, 0.01f)
    }

    @Test
    fun panSlackGrowsWithZoomAndNeverExceedsOverflow() {
        val (sx, sy) = WallpaperCropEngine.panSlackPx(3000, 3000, 3000, zoom = 1.2f)
        // 3600 px drawn in a 3000 px square -> 300 px overflow per side, not 0.35 * 3000 = 1050.
        assertEquals(300f, sx, 0.01f)
        assertEquals(300f, sy, 0.01f)
    }
}
