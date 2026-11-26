package com.personal.padcraft.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class CalendarBatteryMode {
    @SerialName("CALENDAR")
    CALENDAR,

    @SerialName("BATTERY")
    BATTERY,

    @SerialName("COMBINED")
    COMBINED
}

@Serializable
sealed interface WidgetSpec

@Serializable
@SerialName("CLOCK_DIGITAL")
data class DigitalClockSpec(
    val use24Hour: Boolean = true,
    val showDate: Boolean = true,
    val builtInFontResName: String = "rounded",
    val textColorHex: String = "#FF3B4D6B",
    val fontScale: Float = 1.0f
) : WidgetSpec

@Serializable
@SerialName("CLOCK_ANALOG")
data class AnalogClockSpec(
    val dialStyle: String = "flower",
    val dialColorHex: String = "#FFFFFBF4",
    val handColorHex: String = "#FF3B4D6B",
    val accentColorHex: String = "#FFF48FB1"
) : WidgetSpec

@Serializable
@SerialName("PHOTO_QUOTE")
data class PhotoQuoteSpec(
    val quoteText: String = "",
    val customFontPath: String? = null,
    val textColorHex: String = "#FF1E3A5F",
    val textSizeSp: Float = 14.0f
) : WidgetSpec

@Serializable
@SerialName("WEATHER")
data class WeatherSpec(
    val cityName: String = "Hà Nội",
    val lat: Double = 21.0285,
    val lon: Double = 105.8542,
    val customFontPath: String? = null,
    val textColorHex: String = "#FF0C4A6E"
) : WidgetSpec

@Serializable
@SerialName("CALENDAR_BATTERY")
data class CalendarBatterySpec(
    val mode: CalendarBatteryMode = CalendarBatteryMode.COMBINED,
    val customFontPath: String? = null,
    val textColorHex: String = "#FF3E5641",
    val accentColorHex: String = "#FF8CE08F"
) : WidgetSpec
