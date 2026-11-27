package com.personal.padcraft.domain.renderer

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Pure-Kotlin rules for the extended widgets (Countdown, Habit, Week, Control Bubble), shared by
 * the bitmap renderer, the widget provider and the Studio, and unit-testable without android.*.
 */
object ExtraWidgetMath {

    /** Highest number of habit marks / control bubbles a widget draws. */
    const val MAX_HABIT_TARGET = 12
    const val MAX_BUBBLES = 4

    /** Toggle keys a Control Bubble understands (anything else is dropped). */
    val BUBBLE_KEYS = listOf("wifi", "bluetooth", "sound", "brightness", "night", "internet")

    /** Habit icon shapes the renderer can draw. */
    val HABIT_ICONS = listOf("water", "star", "heart", "leaf")

    /** Calendar days from today to the target date (negative once it has passed). */
    fun daysUntil(nowMillis: Long, targetMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val target = Instant.ofEpochMilli(targetMillis).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, target)
    }

    /** "14 ngày" / "Hôm nay!" / "Đã qua 3 ngày" for the Countdown headline. */
    fun countdownHeadline(days: Long): String = when {
        days > 0 -> "$days ngày"
        days == 0L -> "Hôm nay!"
        else -> "Đã qua ${-days} ngày"
    }

    /** Start of the local day [daysAhead] days from now, used for new Countdown templates. */
    fun startOfDayIn(daysAhead: Long, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            .plusDays(daysAhead).atStartOfDay(zone).toInstant().toEpochMilli()

    fun clampTarget(target: Int): Int = target.coerceIn(1, MAX_HABIT_TARGET)

    /**
     * A habit's count only belongs to the day it was last changed (the template's `updatedAt`):
     * from the next day on it reads as 0, so it "resets" at midnight without any extra field.
     */
    fun effectiveHabitCount(
        completed: Int,
        target: Int,
        updatedAt: Long,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Int {
        if (updatedAt <= 0L || !sameDay(updatedAt, nowMillis, zone)) return 0
        return completed.coerceIn(0, clampTarget(target))
    }

    /** Next count after a "+1" tap: wraps back to 0 once the target was already reached. */
    fun nextHabitCount(current: Int, target: Int): Int {
        val t = clampTarget(target)
        return if (current >= t) 0 else current + 1
    }

    /**
     * Rows/columns for [count] equal marks in a [w] x [h] box, maximizing the mark size.
     * Returns (columns, rows).
     */
    fun habitGrid(count: Int, w: Float, h: Float): Pair<Int, Int> {
        val n = count.coerceAtLeast(1)
        var best = n to 1
        var bestSize = 0f
        for (rows in 1..n) {
            val cols = (n + rows - 1) / rows
            val size = minOf(w / cols, h / rows)
            if (size > bestSize + 0.01f) {
                bestSize = size
                best = cols to rows
            }
        }
        return best
    }

    /** Valid, de-duplicated bubbles to draw (at most [MAX_BUBBLES]; never empty). */
    fun bubbles(toggles: List<String>): List<String> =
        toggles.map { it.trim().lowercase() }.filter { it in BUBBLE_KEYS }.distinct().take(MAX_BUBBLES)
            .ifEmpty { listOf("wifi") }

    /** Monday-first dates of the week containing [nowMillis], plus today's column (0..6). */
    fun currentWeek(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<List<LocalDate>, Int> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val col = today.dayOfWeek.value - 1 // MONDAY = 1
        val monday = today.minusDays(col.toLong())
        return (0..6).map { monday.plusDays(it.toLong()) } to col
    }

    private fun sameDay(a: Long, b: Long, zone: ZoneId): Boolean =
        Instant.ofEpochMilli(a).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
}
