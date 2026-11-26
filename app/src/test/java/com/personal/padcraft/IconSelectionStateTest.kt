package com.personal.padcraft

import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.ui.studio.icon.IconSelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconSelectionStateTest {

    private fun appConfig(id: String, pkg: String, label: String, img: String? = null) =
        CustomIconConfig(
            iconId = id,
            targetPackage = pkg,
            targetActivity = "$pkg.MainActivity",
            displayLabel = label,
            imageRef = img
        )

    @Test
    fun selectingSecondAppReplacesFirstAppCompletely() {
        val fb = appConfig("ic_fb", "com.facebook.katana", "Facebook")
        val yt = appConfig("ic_yt", "com.google.android.youtube", "YouTube")
        var templates = emptyList<CustomIconConfig>()
        var state = IconSelectionState()

        assertNull(state.selectedIcon)

        // 1. User selects Facebook and sets Facebook icon
        state = state.selectApp(fb, templates)
        assertEquals("com.facebook.katana", state.selectedIcon?.targetPackage)

        val fbCustomized = state.selectedIcon!!.copy(imageRef = "builtin:icon_sky_facebook")
        state = state.updateSelected(fbCustomized)
        templates = listOf(fbCustomized)

        // 2. User selects YouTube -> active app switches exclusively to YouTube
        state = state.selectApp(yt, templates)
        assertEquals("com.google.android.youtube", state.selectedIcon?.targetPackage)
        assertNull(state.selectedIcon?.imageRef)

        // 3. Choosing YouTube icon mutates YouTube only; saved Facebook template stays intact
        val ytCustomized = state.selectedIcon!!.copy(imageRef = "builtin:icon_sky_youtube")
        state = state.updateSelected(ytCustomized)
        templates = templates + ytCustomized

        assertEquals("com.google.android.youtube", state.selectedIcon?.targetPackage)
        assertEquals("builtin:icon_sky_youtube", state.selectedIcon?.imageRef)
        assertEquals("builtin:icon_sky_facebook", templates.first { it.iconId == "ic_fb" }.imageRef)
    }

    @Test
    fun reselectingPreviouslyCustomizedAppRestoresItsSavedConfig() {
        val fbSaved = appConfig("ic_fb", "com.facebook.katana", "Facebook", img = "builtin:icon_sky_facebook")
        val fbFreshRow = appConfig("ic_fb", "com.facebook.katana", "Facebook", img = null)
        val state = IconSelectionState().selectApp(fbFreshRow, listOf(fbSaved))

        assertEquals("builtin:icon_sky_facebook", state.selectedIcon?.imageRef)
    }

    @Test
    fun deletingSelectedTemplateClearsSelectionCleanly() {
        val fb = appConfig("ic_fb", "com.facebook.katana", "Facebook")
        val yt = appConfig("ic_yt", "com.google.android.youtube", "YouTube")
        val state = IconSelectionState(selectedIcon = fb)
            .afterDeleteTemplate("ic_fb", listOf(yt))

        assertNull(state.selectedIcon)
    }
}
