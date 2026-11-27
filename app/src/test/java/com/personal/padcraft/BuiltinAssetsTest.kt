package com.personal.padcraft

import com.personal.padcraft.domain.renderer.BuiltinAssets
import com.personal.padcraft.domain.renderer.BuiltinDrawables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuiltinAssetsTest {

    @Test
    fun legacyPlaceholderStickersResolveToHandDrawnOnes() {
        assertEquals("chibi_bear_star", BuiltinAssets.resolve("chibi_bear_tea"))
        assertEquals("chibi_cat_cloud", BuiltinAssets.resolve("chibi_cat_cloud"))
        assertEquals("badge_sakura", BuiltinAssets.resolve("badge_sakura"))
        assertNull(BuiltinAssets.resolve("ic_launcher_foreground"))
        assertNull(BuiltinAssets.resolve("../etc"))
    }

    @Test
    fun everyThemePackHasSixResolvableStickers() {
        assertEquals(
            listOf("sky_meadow_chibi", "strawberry_picnic", "starry_dream", "sakura_breeze"),
            BuiltinAssets.STICKER_PACKS.keys.toList()
        )
        BuiltinAssets.STICKER_PACKS.values.forEach { assertEquals(6, it.size) }
        assertEquals(24, BuiltinAssets.STICKERS.toSet().size)
        assertEquals("sakura_shiba", BuiltinAssets.resolve("sakura_shiba"))
        // Every sticker has its cut WebP in res/drawable-nodpi (tools/slice_theme_assets.py).
        val dir = java.io.File("src/main/res/drawable-nodpi")
        BuiltinAssets.STICKERS.forEach { name ->
            org.junit.Assert.assertTrue(name, java.io.File(dir, "$name.webp").exists())
        }
        // Every allowed builtin asset maps to a compile-time R.drawable ID (no reflection gap).
        BuiltinAssets.ACCEPTED_ON_IMPORT.forEach { name ->
            assertNotEquals("Missing BuiltinDrawables mapping for $name", 0, BuiltinDrawables.resIdOf(name))
        }
        assertEquals(0, BuiltinDrawables.resIdOf("ic_launcher_foreground"))
    }

    @Test
    fun suggestsSkyIconFromPackageOrLabel() {
        assertEquals("icon_sky_notes", BuiltinAssets.suggestIcon("com.miui.notes", null, "Ghi chú")?.name)
        assertEquals("icon_sky_youtube", BuiltinAssets.suggestIcon("com.google.android.youtube", null, "YouTube")?.name)
        assertEquals("icon_sky_facebook", BuiltinAssets.suggestIcon("com.facebook.katana", null, "Facebook")?.name)
        assertEquals("icon_sky_calculator", BuiltinAssets.suggestIcon("com.miui.calculator", null, "Máy tính")?.name)
        assertEquals("icon_sky_settings", BuiltinAssets.suggestIcon("com.android.settings", null, "Cài đặt")?.name)
        assertNull(BuiltinAssets.suggestIcon("com.example.unknown", null, "Foo"))
    }
}
