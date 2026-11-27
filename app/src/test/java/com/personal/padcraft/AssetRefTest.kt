package com.personal.padcraft

import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.DigitalClockSpec
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.storage.AssetRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AssetRefTest {

    @Test
    fun detectsBuiltinMediaAndFontRefs() {
        assertTrue(AssetRef.isBuiltin("builtin:chibi_cat_cloud"))
        assertEquals("chibi_cat_cloud", AssetRef.builtinName("builtin:chibi_cat_cloud"))
        assertFalse(AssetRef.isBuiltin("builtin:"))
        assertNull(AssetRef.builtinName("media/sticker.webp"))

        assertTrue(AssetRef.isMedia("media/sticker_1.webp"))
        assertFalse(AssetRef.isMedia("media/"))
        assertTrue(AssetRef.isFont("fonts/mali.ttf"))
        assertFalse(AssetRef.isFont("fonts/"))
    }

    @Test
    fun resolvesSafeFilesAndRejectsTraversal() {
        val root = File("build/tmp_asset_ref_test")
        val validMedia = AssetRef.toMediaFile(root, "media/bg_1.webp")
        assertNotNull(validMedia)
        assertEquals("bg_1.webp", validMedia!!.name)

        val validFont = AssetRef.toFontFile(root, "fonts/mali.ttf")
        assertNotNull(validFont)
        assertEquals("mali.ttf", validFont!!.name)

        assertNull(AssetRef.toMediaFile(root, "media/../evil.webp"))
        assertNull(AssetRef.toMediaFile(root, "media/sub/file.webp"))
        assertNull(AssetRef.toFontFile(root, "fonts/..\\evil.ttf"))
    }

    @Test
    fun collectsReferencedPathsFromWidgetsAndIconsForOrphanCleanup() {
        val widgets = listOf(
            WidgetConfig(
                configId = "w1",
                name = "Clock",
                stickerRef = "builtin:chibi_cat_cloud",
                bgImagePath = "media/bg_clock.webp",
                spec = DigitalClockSpec()
            ),
            WidgetConfig(
                configId = "w2",
                name = "Quote",
                stickerRef = "media/sticker_user.webp",
                spec = PhotoQuoteSpec(customFontPath = "fonts/quote.ttf")
            ),
            WidgetConfig(
                configId = "w3",
                name = "Weather",
                spec = WeatherSpec(customFontPath = "fonts/weather.otf")
            ),
            WidgetConfig(
                configId = "w4",
                name = "Cal",
                spec = CalendarBatterySpec(customFontPath = "fonts/cal.ttf")
            ),
            WidgetConfig(
                configId = "w5",
                name = "Polaroid",
                spec = com.personal.padcraft.data.model.PolaroidPhotoSpec(photoRef = "media/photo_1.webp")
            )
        )
        val icons = listOf(
            CustomIconConfig(
                iconId = "i1",
                targetPackage = "com.example.app",
                displayLabel = "App",
                imageRef = "media/icon_1.png",
                cornerBadgeRef = "builtin:badge_sakura"
            ),
            CustomIconConfig(
                iconId = "i2",
                targetPackage = "com.example.app2",
                displayLabel = "App2",
                imageRef = null,
                cornerBadgeRef = "media/badge_custom.webp"
            )
        )

        val refs = AssetRef.collectReferencedRelativePaths(widgets, icons)
        assertEquals(
            setOf(
                "media/bg_clock.webp",
                "media/sticker_user.webp",
                "fonts/quote.ttf",
                "fonts/weather.otf",
                "fonts/cal.ttf",
                "media/photo_1.webp",
                "media/icon_1.png",
                "media/badge_custom.webp"
            ),
            refs
        )
    }
}
