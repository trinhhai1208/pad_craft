package com.personal.padcraft.ui.components

import android.content.Context
import androidx.annotation.DrawableRes
import com.personal.padcraft.R

/**
 * Home-screen backgrounds of the 4 built-in theme packs (`assets/themes/<id>/`), keyed by the
 * same id as their [com.personal.padcraft.domain.renderer.ThemeMoodPreset], so picking a theme
 * sets both the widget card colors and the Live Canvas background.
 */
data class ThemeBackdrop(
    val themeId: String,
    val title: String,
    @DrawableRes val landscapeRes: Int,
    /** Only Sky Meadow ships a designed portrait art; others center-crop the landscape one. */
    @DrawableRes val portraitRes: Int? = null
) {
    @DrawableRes
    fun resFor(landscape: Boolean): Int = if (landscape) landscapeRes else portraitRes ?: landscapeRes
}

object ThemeBackdrops {
    const val DEFAULT_ID = "sky_meadow_chibi"

    val all: List<ThemeBackdrop> = listOf(
        ThemeBackdrop(
            themeId = DEFAULT_ID,
            title = "Bầu Trời Hoa Cỏ",
            landscapeRes = R.drawable.wallpaper_sky_meadow_land,
            portraitRes = R.drawable.wallpaper_sky_meadow_port
        ),
        ThemeBackdrop(
            themeId = "strawberry_picnic",
            title = "Dã Ngoại Dâu Tây",
            landscapeRes = R.drawable.wallpaper_strawberry_picnic_land
        ),
        ThemeBackdrop(
            themeId = "starry_dream",
            title = "Đêm Sao Mộng Mơ",
            landscapeRes = R.drawable.wallpaper_starry_dream_land
        ),
        ThemeBackdrop(
            themeId = "sakura_breeze",
            title = "Gió Hoa Anh Đào",
            landscapeRes = R.drawable.wallpaper_sakura_breeze_land
        )
    )

    fun isThemeId(id: String?): Boolean = all.any { it.themeId == id }

    fun byId(id: String?): ThemeBackdrop = all.firstOrNull { it.themeId == id } ?: all.first()

    private const val PREFS = "padcraft_ui"
    private const val KEY_STUDIO_THEME = "studio_theme_id"

    /** Theme last chosen for the studio canvases; survives app restarts. */
    fun loadStudioTheme(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_STUDIO_THEME, null)
            ?.takeIf { isThemeId(it) } ?: DEFAULT_ID

    fun saveStudioTheme(context: Context, themeId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_STUDIO_THEME, themeId).apply()
    }
}
