package com.personal.padcraft

import com.personal.padcraft.domain.renderer.WidgetLayoutPlanner
import com.personal.padcraft.domain.renderer.WidgetLayoutPlanner.Kind
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutPlannerTest {

    @Test
    fun wideTextWidgetsKeepTextLeftOfTheSticker() {
        val w = 640; val h = 320
        val plan = WidgetLayoutPlanner.plan(Kind.TEXT, w, h, hasSticker = true)
        val sticker = plan.sticker!!
        // Text box right edge (w - insets.right) must not reach into the sticker.
        assertTrue(w - plan.contentInsets.right <= sticker.left + 0.5f)
    }

    @Test
    fun squareTextWidgetsKeepTextAboveTheSticker() {
        val plan = WidgetLayoutPlanner.plan(Kind.TEXT, 300, 300, hasSticker = true)
        val sticker = plan.sticker!!
        assertTrue(plan.contentInsets.bottom > 0f)
        assertTrue(sticker.width <= 300 * 0.35f)
    }

    @Test
    fun combinedLayoutHasNoStickerAndNoStickerMeansNoInsets() {
        assertNull(WidgetLayoutPlanner.plan(Kind.COMBINED, 640, 320, hasSticker = true).sticker)
        val none = WidgetLayoutPlanner.plan(Kind.TEXT, 640, 320, hasSticker = false)
        assertNull(none.sticker)
        assertTrue(none.contentInsets.right == 0f && none.contentInsets.bottom == 0f)
    }

    @Test
    fun clockFitsNarrowWidthOnOneLine() {
        // 2x2 (~150dp): height alone would give ~50sp, but "HH:mm" must also fit the width.
        val (clock, _) = WidgetLayoutPlanner.digitalClockSizesDp(126f, 126f, 1f, use24Hour = true, showDate = true)
        assertTrue("clock=$clock", clock * 3.1f <= 126f)
        val (clock12, _) = WidgetLayoutPlanner.digitalClockSizesDp(126f, 126f, 1f, use24Hour = false, showDate = true)
        assertTrue(clock12 < clock)
    }
}
