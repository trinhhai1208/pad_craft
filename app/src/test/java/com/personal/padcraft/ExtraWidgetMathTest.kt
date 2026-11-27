package com.personal.padcraft

import com.personal.padcraft.domain.renderer.ExtraWidgetMath
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ExtraWidgetMathTest {

    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0): Long =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun countdownCountsCalendarDaysNotHours() {
        // 23:59 -> 00:01 next day is already "1 day" away.
        assertEquals(1L, ExtraWidgetMath.daysUntil(at(2026, 11, 26, 23, 59), at(2026, 11, 27, 0, 1), zone))
        assertEquals(14L, ExtraWidgetMath.daysUntil(at(2026, 11, 26, 8), at(2026, 12, 10, 0), zone))
        assertEquals(0L, ExtraWidgetMath.daysUntil(at(2026, 11, 26, 1), at(2026, 11, 26, 23), zone))
        assertEquals(-3L, ExtraWidgetMath.daysUntil(at(2026, 11, 26), at(2026, 11, 23), zone))
    }

    @Test
    fun countdownHeadlines() {
        assertEquals("14 ngày", ExtraWidgetMath.countdownHeadline(14))
        assertEquals("Hôm nay!", ExtraWidgetMath.countdownHeadline(0))
        assertEquals("Đã qua 3 ngày", ExtraWidgetMath.countdownHeadline(-3))
    }

    @Test
    fun startOfDayInIsLocalMidnight() {
        val t = ExtraWidgetMath.startOfDayIn(14, at(2026, 11, 26, 15), zone)
        assertEquals(LocalDate.of(2026, 12, 10).atStartOfDay(zone).toInstant().toEpochMilli(), t)
    }

    @Test
    fun habitCountResetsOnANewDay() {
        val now = at(2026, 11, 26, 9)
        assertEquals(3, ExtraWidgetMath.effectiveHabitCount(3, 6, at(2026, 11, 26, 7), now, zone))
        assertEquals(0, ExtraWidgetMath.effectiveHabitCount(3, 6, at(2026, 11, 25, 22), now, zone))
        assertEquals(0, ExtraWidgetMath.effectiveHabitCount(3, 6, 0L, now, zone))
        // Count above the (lowered) target is clamped.
        assertEquals(4, ExtraWidgetMath.effectiveHabitCount(9, 4, now, now, zone))
    }

    @Test
    fun habitTickWrapsAfterTarget() {
        assertEquals(1, ExtraWidgetMath.nextHabitCount(0, 6))
        assertEquals(6, ExtraWidgetMath.nextHabitCount(5, 6))
        assertEquals(0, ExtraWidgetMath.nextHabitCount(6, 6))
        assertEquals(1, ExtraWidgetMath.nextHabitCount(0, 0)) // target clamped to >= 1
    }

    @Test
    fun habitGridPrefersLargestMarks() {
        assertEquals(6 to 1, ExtraWidgetMath.habitGrid(6, 600f, 100f)) // wide: one row
        assertEquals(3 to 2, ExtraWidgetMath.habitGrid(6, 300f, 200f)) // squarer: two rows
        assertEquals(1 to 1, ExtraWidgetMath.habitGrid(0, 100f, 100f))
    }

    @Test
    fun bubblesAreFilteredDedupedAndCapped() {
        assertEquals(
            listOf("wifi", "sound", "night", "bluetooth"),
            ExtraWidgetMath.bubbles(listOf("WiFi", "sound", "wifi", "bogus", "night", "bluetooth", "brightness"))
        )
        assertEquals(listOf("wifi"), ExtraWidgetMath.bubbles(emptyList()))
    }

    @Test
    fun currentWeekIsMondayFirst() {
        // 2026-11-26 is a Thursday.
        val (week, todayCol) = ExtraWidgetMath.currentWeek(at(2026, 11, 26), zone)
        assertEquals(3, todayCol)
        assertEquals(LocalDate.of(2026, 11, 23), week.first())
        assertEquals(LocalDate.of(2026, 11, 29), week.last())
    }
}
