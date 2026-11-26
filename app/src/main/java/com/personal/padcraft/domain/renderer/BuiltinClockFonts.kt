package com.personal.padcraft.domain.renderer

import android.graphics.Typeface
import com.personal.padcraft.R

/**
 * The 6 built-in `TextClock` font choices. Each maps to exactly one RemoteViews layout because
 * `fontFamily` cannot be changed through RemoteViews. They use Android system font families
 * (0 KB APK, full Vietnamese diacritics) — see `docs/asset_credits.md`.
 *
 * [key] is what `DigitalClockSpec.builtInFontResName` stores. Older templates stored
 * font names from the original plan (`nunito_bold`, ...); [resolve] maps those aliases
 * to the layout they always rendered with, so existing widgets keep their look.
 */
data class BuiltinClockFont(
    val key: String,
    val label: String,
    val family: String,
    val layoutRes: Int
)

object BuiltinClockFonts {

    const val DEFAULT_KEY = "rounded"

    val all: List<BuiltinClockFont> = listOf(
        BuiltinClockFont("rounded", "Bo tròn", "sans-serif-rounded", R.layout.widget_clock_font_01),
        BuiltinClockFont("medium", "Hiện đại", "sans-serif-medium", R.layout.widget_clock_font_02),
        BuiltinClockFont("casual", "Thân thiện", "casual", R.layout.widget_clock_font_03),
        BuiltinClockFont("cursive", "Viết tay", "cursive", R.layout.widget_clock_font_04),
        BuiltinClockFont("serif", "Cổ điển", "serif", R.layout.widget_clock_font_05),
        BuiltinClockFont("condensed", "Gọn", "sans-serif-condensed-medium", R.layout.widget_clock_font_06)
    )

    private val legacyAliases = mapOf(
        "nunito_bold" to "rounded",
        "quicksand_bold" to "medium",
        "mali_semibold" to "casual",
        "patrick_hand" to "cursive",
        "baloo2_bold" to "serif",
        "comfortaa_bold" to "condensed"
    )

    fun resolve(key: String?): BuiltinClockFont {
        val normalized = legacyAliases[key] ?: key
        return all.firstOrNull { it.key == normalized } ?: all.first()
    }

    /** Same family as the RemoteViews layout, so the Studio preview matches the home-screen widget. */
    fun previewTypeface(key: String?, style: Int = Typeface.BOLD): Typeface =
        Typeface.create(resolve(key).family, style)
}
