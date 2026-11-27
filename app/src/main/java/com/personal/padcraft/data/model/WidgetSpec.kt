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

/** "Đếm ngược": số ngày còn lại tới [targetEpochMillis] (tính theo ngày lịch, giờ địa phương). */
@Serializable
@SerialName("COUNTDOWN")
data class CountdownSpec(
    val title: String = "Chuyến đi Đà Lạt",
    val targetEpochMillis: Long = 0L,
    val textColorHex: String = "#FF3B5998",
    val accentColorHex: String = "#FF0284C7"
) : WidgetSpec

/** "Thói quen hôm nay": hàng biểu tượng (giọt nước, sao...) tô dần tới [targetCount]; reset lúc nửa đêm. */
@Serializable
@SerialName("HABIT_CHECK")
data class HabitCheckSpec(
    val habitTitle: String = "Uống nước hôm nay",
    val targetCount: Int = 6,
    val completedCount: Int = 0,
    val iconType: String = "water",
    val textColorHex: String = "#FF3B5998",
    val lastTickAt: Long = 0L
) : WidgetSpec

/** "Tuần này": 7 viên T2..CN, ngày hôm nay được tô [accentColorHex] khi [highlightToday]. */
@Serializable
@SerialName("WEEK_SCHEDULE")
data class WeekScheduleSpec(
    val highlightToday: Boolean = true,
    val accentColorHex: String = "#FF0EA5E9",
    val textColorHex: String = "#FF3B5998"
) : WidgetSpec

/** "Nhạc mood": đĩa vinyl pastel + tên bài / nghệ sĩ (tĩnh, không đọc MediaSession). */
@Serializable
@SerialName("MUSIC_MOOD")
data class MusicMoodSpec(
    val trackTitle: String = "Sunny Day",
    val artistSubtitle: String = "Lo-fi Pastel ♪",
    val vinylColorHex: String = "#FFF9A8D4",
    val textColorHex: String = "#FF3B5998"
) : WidgetSpec

/** Khung Polaroid: ảnh cá nhân (`media/...`) hoặc sticker builtin, kèm dòng chú thích. */
@Serializable
@SerialName("POLAROID_PHOTO")
data class PolaroidPhotoSpec(
    val photoRef: String? = null,
    val captionText: String = "Kỷ niệm nhỏ ♡",
    val textColorHex: String = "#FF3B5998"
) : WidgetSpec

/** Hàng bong bóng phím tắt (tối đa 4): mỗi bong bóng mở trang Cài đặt tương ứng. */
@Serializable
@SerialName("CONTROL_BUBBLE")
data class ControlBubbleSpec(
    val toggles: List<String> = listOf("wifi", "sound", "brightness", "night"),
    val bubbleTintHex: String = "#FFE0F2FE"
) : WidgetSpec
