package com.personal.padcraft.domain.renderer

import com.personal.padcraft.data.model.AnalogClockSpec
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.DecorPattern
import com.personal.padcraft.data.model.DigitalClockSpec
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig

data class ThemeMoodPreset(
    val id: String,
    val title: String,
    val bgStartHex: String,
    val bgEndHex: String,
    val borderHex: String,
    val textHex: String,
    val accentHex: String
)

object ThemePresets {
    val moods: List<ThemeMoodPreset> = listOf(
        ThemeMoodPreset(
            id = "pastel_sky",
            title = "Ban mai Pastel Sky",
            bgStartHex = "#FFBCE3FA",
            bgEndHex = "#FFFFFDF7",
            borderHex = "#CCFFFFFF",
            textHex = "#FF3B4D6B",
            accentHex = "#FF7BC96F"
        ),
        ThemeMoodPreset(
            id = "peach_sunset",
            title = "Hoàng hôn Peach",
            bgStartHex = "#FFFFD1C1",
            bgEndHex = "#FFD8C7FF",
            borderHex = "#CCFFFFFF",
            textHex = "#FF4A3531",
            accentHex = "#FFF48FB1"
        ),
        ThemeMoodPreset(
            id = "botanical_sage",
            title = "Vườn Matcha",
            bgStartHex = "#FFDCEAD3",
            bgEndHex = "#FFFAF6EB",
            borderHex = "#CCFFFFFF",
            textHex = "#FF3E5641",
            accentHex = "#FFF7B2C4"
        ),
        ThemeMoodPreset(
            id = "dreamy_night",
            title = "Đêm Đầy sao",
            bgStartHex = "#FF1E2749",
            bgEndHex = "#FF2F365F",
            borderHex = "#99FFEAA7",
            textHex = "#FFFFF9E6",
            accentHex = "#FFFFEAA7"
        )
    )

    /**
     * A new blank template (Digital Clock) carrying the FULL "pastel_sky" palette, so its colors
     * match the Mood chip it is labelled with (Mood = copied colors, see docs §4).
     */
    fun newTemplate(configId: String, name: String, moodId: String = "pastel_sky"): WidgetConfig {
        val mood = moods.firstOrNull { it.id == moodId } ?: moods.first()
        return WidgetConfig(
            configId = configId,
            name = name,
            themeMoodId = mood.id,
            bgColorHex = mood.bgStartHex,
            bgGradientEndHex = mood.bgEndHex,
            borderColorHex = mood.borderHex,
            spec = DigitalClockSpec(textColorHex = mood.textHex),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun defaultWidgetTemplates(): List<WidgetConfig> {
        val now = System.currentTimeMillis()
        return listOf(
            WidgetConfig(
                configId = "tpl_cloud_clock",
                name = "Cloud Clock",
                themeMoodId = "pastel_sky",
                bgColorHex = "#FFBCE3FA",
                bgGradientEndHex = "#FFFFFDF7",
                borderColorHex = "#CCFFFFFF",
                cornerRadiusDp = 26f,
                stickerRef = "builtin:chibi_cat_cloud",
                decorPattern = DecorPattern.CLOUDS_AND_SPARKLES,
                spec = DigitalClockSpec(
                    use24Hour = true,
                    showDate = true,
                    builtInFontResName = "rounded",
                    textColorHex = "#FF3B4D6B",
                    fontScale = 1.0f
                ),
                updatedAt = now
            ),
            WidgetConfig(
                configId = "tpl_flower_analog",
                name = "Flower Analog Clock",
                themeMoodId = "peach_sunset",
                bgColorHex = "#FFFFD1C1",
                bgGradientEndHex = "#FFD8C7FF",
                borderColorHex = "#CCFFFFFF",
                cornerRadiusDp = 28f,
                stickerRef = null,
                decorPattern = DecorPattern.LEAF_CORNERS,
                spec = AnalogClockSpec(
                    dialStyle = "flower",
                    dialColorHex = "#FFFFFBF4",
                    handColorHex = "#FF4A3531",
                    accentColorHex = "#FFF48FB1"
                ),
                updatedAt = now
            ),
            WidgetConfig(
                configId = "tpl_polaroid_quote",
                name = "Chibi Polaroid Quote",
                themeMoodId = "pastel_sky",
                bgColorHex = "#FFFFFDF7",
                bgGradientEndHex = "#FFFCE7F3",
                borderColorHex = "#E6FFFFFF",
                cornerRadiusDp = 24f,
                stickerRef = "builtin:chibi_bunny_daisy",
                decorPattern = DecorPattern.LEAF_CORNERS,
                spec = PhotoQuoteSpec(
                    quoteText = "Every day may not be good, but there is something good in every day.",
                    textColorHex = "#FF1E3A5F",
                    textSizeSp = 15f
                ),
                updatedAt = now
            ),
            WidgetConfig(
                configId = "tpl_sky_weather",
                name = "Sky Mood Weather",
                themeMoodId = "pastel_sky",
                bgColorHex = "#FFE0F2FE",
                bgGradientEndHex = "#FFECFDF5",
                borderColorHex = "#CCFFFFFF",
                cornerRadiusDp = 26f,
                stickerRef = null,
                decorPattern = DecorPattern.MEADOW_HILLS,
                spec = WeatherSpec(
                    cityName = "Hà Nội",
                    lat = 21.0285,
                    lon = 105.8542,
                    textColorHex = "#FF0C4A6E"
                ),
                updatedAt = now
            ),
            WidgetConfig(
                configId = "tpl_sprout_cal_bat",
                name = "Sprout Battery & Petal Calendar",
                themeMoodId = "botanical_sage",
                bgColorHex = "#FFDCEAD3",
                bgGradientEndHex = "#FFFAF6EB",
                borderColorHex = "#CCFFFFFF",
                cornerRadiusDp = 24f,
                stickerRef = "builtin:chibi_duckling_meadow",
                decorPattern = DecorPattern.MEADOW_HILLS,
                spec = CalendarBatterySpec(
                    mode = CalendarBatteryMode.COMBINED,
                    textColorHex = "#FF3E5641",
                    accentColorHex = "#FF7BC96F"
                ),
                updatedAt = now
            )
        )
    }
}
