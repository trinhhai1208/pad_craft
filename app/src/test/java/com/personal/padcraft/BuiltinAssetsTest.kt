package com.personal.padcraft

import com.personal.padcraft.domain.renderer.BuiltinAssets
import org.junit.Assert.assertEquals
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
    fun suggestsSkyIconFromPackageOrLabel() {
        assertEquals("icon_sky_notes", BuiltinAssets.suggestIcon("com.miui.notes", null, "Ghi chú")?.name)
        assertEquals("icon_sky_youtube", BuiltinAssets.suggestIcon("com.google.android.youtube", null, "YouTube")?.name)
        assertEquals("icon_sky_facebook", BuiltinAssets.suggestIcon("com.facebook.katana", null, "Facebook")?.name)
        assertEquals("icon_sky_calculator", BuiltinAssets.suggestIcon("com.miui.calculator", null, "Máy tính")?.name)
        assertEquals("icon_sky_settings", BuiltinAssets.suggestIcon("com.android.settings", null, "Cài đặt")?.name)
        assertNull(BuiltinAssets.suggestIcon("com.example.unknown", null, "Foo"))
    }
}
