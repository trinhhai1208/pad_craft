package com.personal.padcraft.domain.renderer

import com.personal.padcraft.data.model.AnalogClockSpec
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.ControlBubbleSpec
import com.personal.padcraft.data.model.CountdownSpec
import com.personal.padcraft.data.model.HabitCheckSpec
import com.personal.padcraft.data.model.MusicMoodSpec
import com.personal.padcraft.data.model.PolaroidPhotoSpec
import com.personal.padcraft.data.model.WeekScheduleSpec
import com.personal.padcraft.data.model.DecorPattern
import com.personal.padcraft.data.model.DigitalClockSpec
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.model.WidgetSpec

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
        ),
        // The 4 built-in theme packs (assets/themes/<id>/theme_pack.json, docs §6.1): card colors
        // match each pack's wallpaper, ink/accent come from themes_gallery.html.
        ThemeMoodPreset(
            id = "sky_meadow_chibi",
            title = "Bầu Trời Hoa Cỏ",
            bgStartHex = "#FFFFFDF8",
            bgEndHex = "#FFE8F6FF",
            borderHex = "#FFFFFFFF",
            textHex = "#FF3B5998",
            accentHex = "#FF0EA5E9"
        ),
        ThemeMoodPreset(
            id = "strawberry_picnic",
            title = "Dã Ngoại Dâu Tây",
            bgStartHex = "#FFFFFAF6",
            bgEndHex = "#FFFFE4EC",
            borderHex = "#FFFFFFFF",
            textHex = "#FF7F3B4A",
            accentHex = "#FFFB7185"
        ),
        ThemeMoodPreset(
            id = "starry_dream",
            title = "Đêm Sao Mộng Mơ",
            bgStartHex = "#FFF5F3FF",
            bgEndHex = "#FFE0E7FF",
            borderHex = "#FFFFFFFF",
            textHex = "#FF3730A3",
            accentHex = "#FF818CF8"
        ),
        ThemeMoodPreset(
            id = "sakura_breeze",
            title = "Gió Hoa Anh Đào",
            bgStartHex = "#FFFFF8FA",
            bgEndHex = "#FFFFE3EC",
            borderHex = "#FFFFFFFF",
            textHex = "#FF6D3B47",
            accentHex = "#FFF472B6"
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
            ),
            // Extended widgets (themes_gallery.html), one per built-in theme mood.
            fromMood(
                "tpl_countdown", "Countdown Đà Lạt", "sky_meadow_chibi", now,
                CountdownSpec(title = "Chuyến đi Đà Lạt 🌸", targetEpochMillis = ExtraWidgetMath.startOfDayIn(14, now)),
                decor = DecorPattern.CLOUDS_AND_SPARKLES
            ),
            fromMood(
                "tpl_habit_water", "Uống Nước Hôm Nay", "sky_meadow_chibi", now,
                HabitCheckSpec(habitTitle = "💧 Uống nước hôm nay", targetCount = 6, iconType = "water")
            ),
            fromMood("tpl_week", "Tuần Này", "strawberry_picnic", now, WeekScheduleSpec(), sticker = "builtin:picnic_bunny_cake"),
            fromMood(
                "tpl_music", "Music Mood", "sakura_breeze", now,
                MusicMoodSpec(trackTitle = "Sunny Day", artistSubtitle = "Lo-fi Pastel ♪"),
                decor = DecorPattern.LEAF_CORNERS
            ),
            fromMood(
                "tpl_polaroid", "Polaroid Kỷ Niệm", "sakura_breeze", now,
                PolaroidPhotoSpec(captionText = "Kỷ niệm nhỏ ♡"),
                sticker = "builtin:sakura_cat_matcha"
            ),
            fromMood(
                "tpl_bubbles", "Control Bubbles", "starry_dream", now,
                ControlBubbleSpec(toggles = listOf("wifi", "sound", "brightness", "night"))
            )
        )
    }

    /** Template whose card + spec colors are copied from [moodId] (Mood = copied colors, docs §4). */
    private fun fromMood(
        configId: String,
        name: String,
        moodId: String,
        now: Long,
        spec: WidgetSpec,
        decor: DecorPattern = DecorPattern.NONE,
        sticker: String? = null
    ): WidgetConfig {
        val mood = moods.first { it.id == moodId }
        return WidgetConfig(
            configId = configId,
            name = name,
            themeMoodId = mood.id,
            bgColorHex = mood.bgStartHex,
            bgGradientEndHex = mood.bgEndHex,
            borderColorHex = mood.borderHex,
            cornerRadiusDp = 26f,
            stickerRef = sticker,
            decorPattern = decor,
            spec = recolor(spec, mood),
            updatedAt = now
        )
    }

    /** Copies a mood's text/accent colors into any spec (used by Studio's Mood chips too). */
    fun recolor(spec: WidgetSpec, mood: ThemeMoodPreset): WidgetSpec = when (spec) {
        is DigitalClockSpec -> spec.copy(textColorHex = mood.textHex)
        is AnalogClockSpec -> spec.copy(handColorHex = mood.textHex, accentColorHex = mood.accentHex)
        is PhotoQuoteSpec -> spec.copy(textColorHex = mood.textHex)
        is WeatherSpec -> spec.copy(textColorHex = mood.textHex)
        is CalendarBatterySpec -> spec.copy(textColorHex = mood.textHex, accentColorHex = mood.accentHex)
        is CountdownSpec -> spec.copy(textColorHex = mood.textHex, accentColorHex = mood.accentHex)
        is HabitCheckSpec -> spec.copy(textColorHex = mood.textHex)
        is WeekScheduleSpec -> spec.copy(textColorHex = mood.textHex, accentColorHex = mood.accentHex)
        is MusicMoodSpec -> spec.copy(textColorHex = mood.textHex, vinylColorHex = mood.accentHex)
        is PolaroidPhotoSpec -> spec.copy(textColorHex = mood.textHex)
        is ControlBubbleSpec -> spec.copy(bubbleTintHex = mood.bgEndHex)
    }
}
