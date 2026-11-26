package com.personal.padcraft

import com.personal.padcraft.domain.renderer.WidgetSizeResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizeResolverTest {

    @Test
    fun mapsMinMaxToLandscapeAndPortrait() {
        val dims = WidgetSizeResolver.resolveDp(
            minWidthDp = 240,
            minHeightDp = 120,
            maxWidthDp = 360,
            maxHeightDp = 200
        )
        assertEquals(360, dims.landWidthDp)
        assertEquals(120, dims.landHeightDp)
        assertEquals(240, dims.portWidthDp)
        assertEquals(200, dims.portHeightDp)
    }

    @Test
    fun prefersExplicitSizesListWhenProvided() {
        val dims = WidgetSizeResolver.resolveDp(
            minWidthDp = 100,
            minHeightDp = 100,
            maxWidthDp = 100,
            maxHeightDp = 100,
            sizesDp = listOf(220 to 260, 380 to 150)
        )
        assertEquals(380, dims.landWidthDp)
        assertEquals(150, dims.landHeightDp)
        assertEquals(220, dims.portWidthDp)
        assertEquals(260, dims.portHeightDp)
    }

    @Test
    fun clampsPxToScreenMaxSide() {
        assertEquals(1080, WidgetSizeResolver.dpToPx(600, 3.0f, 1080))
        assertEquals(48, WidgetSizeResolver.dpToPx(10, 1.0f, 1080))
    }
}
