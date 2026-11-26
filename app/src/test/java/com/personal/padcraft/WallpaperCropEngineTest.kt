package com.personal.padcraft

import com.personal.padcraft.domain.renderer.WallpaperCropEngine
import com.personal.padcraft.domain.renderer.WallpaperCropEngine.WallpaperFitMode
import com.personal.padcraft.domain.renderer.WallpaperCropEngine.WallpaperFrameMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperCropEngineTest {

    @Test
    fun landscapeFitFullKeepsEntire1376x768ArtworkInsideLandscapeViewport() {
        // Xiaomi Pad 6S Pro resolution: 3048 x 2032 (shortRatio = 2/3)
        val shortRatio = 2032f / 3048f
        val p = WallpaperCropEngine.computePlacement(
            srcW = 1376,
            srcH = 768,
            sidePx = 3048f,
            frameMode = WallpaperFrameMode.LANDSCAPE,
            fitMode = WallpaperFitMode.FIT_FULL,
            shortRatio = shortRatio,
            zoom = 1.0f,
            offsetXFraction = 0f,
            offsetYFraction = 1f // Bottom-anchored meadow
        )

        // Viewport matches exact Landscape screen (3048 x 2032 centered vertically in 3048x3048)
        assertEquals(0f, p.vpLeft, 0.5f)
        assertEquals(508f, p.vpTop, 0.5f)
        assertEquals(3048f, p.vpWidth, 0.5f)
        assertEquals(2032f, p.vpHeight, 0.5f)

        // Full width of 1376x768 fits 1:1 into 3048px without cropping a single pixel horizontally
        assertEquals(3048f, p.drawWidth, 0.5f)
        assertTrue(p.drawHeight <= p.vpHeight)
        assertEquals(0f, p.drawLeft, 0.5f)

        // With offsetY = +1f, bottom of the meadow sits right on the bottom of the Landscape screen
        assertEquals(p.vpTop + p.vpHeight, p.drawTop + p.drawHeight, 0.5f)
        assertTrue(p.drawTop >= p.vpTop)
    }

    @Test
    fun portraitFitFullKeepsEntire768x1376ArtworkInsidePortraitViewport() {
        val shortRatio = 2032f / 3048f
        val p = WallpaperCropEngine.computePlacement(
            srcW = 768,
            srcH = 1376,
            sidePx = 3048f,
            frameMode = WallpaperFrameMode.PORTRAIT,
            fitMode = WallpaperFitMode.FIT_FULL,
            shortRatio = shortRatio,
            zoom = 1.0f,
            offsetXFraction = 0f,
            offsetYFraction = 0f
        )

        // Viewport matches exact Portrait screen (2032 x 3048 centered horizontally in 3048x3048)
        assertEquals(508f, p.vpLeft, 0.5f)
        assertEquals(0f, p.vpTop, 0.5f)
        assertEquals(2032f, p.vpWidth, 0.5f)
        assertEquals(3048f, p.vpHeight, 0.5f)

        // Full height (top quote + bottom animals) fits 1:1 into 3048px without cropping
        assertEquals(3048f, p.drawHeight, 0.5f)
        assertTrue(p.drawWidth <= p.vpWidth)
        assertEquals(0f, p.drawTop, 0.5f)
        assertTrue(p.drawLeft >= p.vpLeft)
        assertTrue(p.drawLeft + p.drawWidth <= p.vpLeft + p.vpWidth + 0.5f)
    }

    @Test
    fun zoomOutBelowOneAddsInsetMarginForHyperOsLauncherZoom() {
        val shortRatio = 1800f / 2880f // 16:10 Xiaomi Pad 6
        val p = WallpaperCropEngine.computePlacement(
            srcW = 1376,
            srcH = 768,
            sidePx = 2880f,
            frameMode = WallpaperFrameMode.LANDSCAPE,
            fitMode = WallpaperFitMode.FIT_FULL,
            shortRatio = shortRatio,
            zoom = 0.93f,
            offsetXFraction = 0f,
            offsetYFraction = 0f
        )

        assertEquals(2880f * 0.93f, p.drawWidth, 1f)
        assertTrue(p.drawLeft > p.vpLeft)
        assertTrue(p.drawTop > p.vpTop)
    }
}
