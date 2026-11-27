package com.personal.padcraft

import com.personal.padcraft.data.model.AnalogClockSpec
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.ControlBubbleSpec
import com.personal.padcraft.data.model.CountdownSpec
import com.personal.padcraft.data.model.HabitCheckSpec
import com.personal.padcraft.data.model.MusicMoodSpec
import com.personal.padcraft.data.model.PolaroidPhotoSpec
import com.personal.padcraft.data.model.WeekScheduleSpec
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.DecorPattern
import com.personal.padcraft.data.model.DigitalClockSpec
import com.personal.padcraft.data.model.IconStyle
import com.personal.padcraft.data.model.PadCraftJson
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.model.ThemeManifest
import com.personal.padcraft.data.model.VersionedList
import com.personal.padcraft.data.model.WeatherCache
import com.personal.padcraft.data.model.WeatherEntry
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.model.weatherLocationKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSerializationTest {

    private val json = PadCraftJson.instance

    @Test
    fun roundTripAllWidgetSpecs() {
        val items = listOf(
            WidgetConfig(
                configId = "w_digital",
                name = "Cloud Clock",
                themeMoodId = "pastel_sky",
                decorPattern = DecorPattern.CLOUDS_AND_SPARKLES,
                stickerRef = "builtin:chibi_cat_cloud",
                spec = DigitalClockSpec(
                    use24Hour = true,
                    showDate = false,
                    builtInFontResName = "nunito_bold",
                    textColorHex = "#FF3B4D6B",
                    fontScale = 1.25f
                ),
                updatedAt = 100L
            ),
            WidgetConfig(
                configId = "w_analog",
                name = "Flower Clock",
                decorPattern = DecorPattern.LEAF_CORNERS,
                spec = AnalogClockSpec(
                    dialStyle = "petal",
                    dialColorHex = "#FFFFFBF4",
                    handColorHex = "#FF3B4D6B",
                    accentColorHex = "#FFF48FB1"
                )
            ),
            WidgetConfig(
                configId = "w_quote",
                name = "Polaroid Quote",
                bgImagePath = "media/bg_123.webp",
                decorPattern = DecorPattern.NONE,
                spec = PhotoQuoteSpec(
                    quoteText = "Have a lovely day!",
                    customFontPath = "fonts/mali.ttf",
                    textColorHex = "#FF1E3A5F",
                    textSizeSp = 15.5f
                )
            ),
            WidgetConfig(
                configId = "w_weather",
                name = "Hanoi Weather",
                decorPattern = DecorPattern.MEADOW_HILLS,
                spec = WeatherSpec(
                    cityName = "Hà Nội",
                    lat = 21.0285,
                    lon = 105.8542,
                    customFontPath = "fonts/nunito.ttf"
                )
            ),
            WidgetConfig(
                configId = "w_cal_bat",
                name = "Sprout Calendar",
                decorPattern = DecorPattern.MOON_AND_STARS,
                spec = CalendarBatterySpec(
                    mode = CalendarBatteryMode.COMBINED,
                    customFontPath = "fonts/patrick.ttf"
                )
            ),
            WidgetConfig(
                configId = "w_countdown",
                name = "Countdown",
                spec = CountdownSpec(title = "Đà Lạt", targetEpochMillis = 1_800_000_000_000L)
            ),
            WidgetConfig(
                configId = "w_habit",
                name = "Water",
                spec = HabitCheckSpec(habitTitle = "Uống nước", targetCount = 8, completedCount = 3, iconType = "water")
            ),
            WidgetConfig(configId = "w_week", name = "Week", spec = WeekScheduleSpec(highlightToday = false)),
            WidgetConfig(
                configId = "w_music",
                name = "Music",
                spec = MusicMoodSpec(trackTitle = "Sunny Day", artistSubtitle = "Lo-fi")
            ),
            WidgetConfig(
                configId = "w_polaroid",
                name = "Polaroid",
                spec = PolaroidPhotoSpec(photoRef = "media/photo_1.webp", captionText = "♡")
            ),
            WidgetConfig(
                configId = "w_bubbles",
                name = "Bubbles",
                spec = ControlBubbleSpec(toggles = listOf("wifi", "night"), bubbleTintHex = "#FFEDE9FE")
            )
        )

        val encoded = json.encodeToString(
            VersionedList.serializer(WidgetConfig.serializer()),
            VersionedList(schemaVersion = 1, items = items)
        )
        assertTrue(encoded.contains("\"type\":\"CLOCK_DIGITAL\""))
        assertTrue(encoded.contains("\"type\":\"CLOCK_ANALOG\""))
        assertTrue(encoded.contains("\"type\":\"PHOTO_QUOTE\""))
        assertTrue(encoded.contains("\"type\":\"WEATHER\""))
        assertTrue(encoded.contains("\"type\":\"CALENDAR_BATTERY\""))
        for (type in listOf("COUNTDOWN", "HABIT_CHECK", "WEEK_SCHEDULE", "MUSIC_MOOD", "POLAROID_PHOTO", "CONTROL_BUBBLE")) {
            assertTrue(type, encoded.contains("\"type\":\"$type\""))
        }

        val decoded = json.decodeFromString(
            VersionedList.serializer(WidgetConfig.serializer()),
            encoded
        )
        assertEquals(1, decoded.schemaVersion)
        assertEquals(items, decoded.items)
    }

    @Test
    fun forwardCompatibilityCoercesUnknownEnumsAndIgnoresUnknownKeys() {
        val futureJson = """
            {
              "schemaVersion": 2,
              "extraRootField": true,
              "items": [
                {
                  "configId": "w_future",
                  "name": "Future Widget",
                  "decorPattern": "FUTURE_RAINBOW_PATTERN",
                  "futureField": "ignored",
                  "spec": {
                    "type": "CALENDAR_BATTERY",
                    "mode": "FUTURE_SOLAR_MODE",
                    "unknownSpecField": 42
                  }
                }
              ]
            }
        """.trimIndent()

        val decoded = json.decodeFromString(
            VersionedList.serializer(WidgetConfig.serializer()),
            futureJson
        )
        assertEquals(2, decoded.schemaVersion)
        assertEquals(1, decoded.items.size)
        val item = decoded.items.first()
        assertEquals(DecorPattern.NONE, item.decorPattern)
        val spec = item.spec as CalendarBatterySpec
        assertEquals(CalendarBatteryMode.COMBINED, spec.mode)
    }

    @Test
    fun roundTripIconsPlacedWeatherAndManifest() {
        val icon = CustomIconConfig(
            iconId = "ic_1",
            targetPackage = "com.miui.notes",
            targetActivity = "com.miui.notes.Main",
            displayLabel = "Ghi chú",
            style = IconStyle.DIE_CUT_STICKER,
            imageRef = "media/icon_1.png",
            cornerBadgeRef = "builtin:badge_sakura"
        )
        val decodedIcon = json.decodeFromString(
            CustomIconConfig.serializer(),
            json.encodeToString(CustomIconConfig.serializer(), icon)
        )
        assertEquals(icon, decodedIcon)

        val placed = PlacedWidget(
            appWidgetId = 42,
            kind = PlacedKind.WIDGET,
            targetId = "w_digital",
            landWidthDp = 320,
            landHeightDp = 150,
            portWidthDp = 280,
            portHeightDp = 140
        )
        val decodedPlaced = json.decodeFromString(
            PlacedWidget.serializer(),
            json.encodeToString(PlacedWidget.serializer(), placed)
        )
        assertEquals(placed, decodedPlaced)

        val key = weatherLocationKey(21.0285, 105.8542)
        assertEquals("21.03,105.85", key)
        val cache = WeatherCache(
            schemaVersion = 1,
            entries = mapOf(key to WeatherEntry(temperatureC = 26.5, weatherCode = 2, updatedAt = 999L))
        )
        val decodedCache = json.decodeFromString(
            WeatherCache.serializer(),
            json.encodeToString(WeatherCache.serializer(), cache)
        )
        assertEquals(cache, decodedCache)

        val manifest = ThemeManifest(schemaVersion = 1, createdAt = 123456L)
        assertEquals(
            manifest,
            json.decodeFromString(
                ThemeManifest.serializer(),
                json.encodeToString(ThemeManifest.serializer(), manifest)
            )
        )
    }
}
