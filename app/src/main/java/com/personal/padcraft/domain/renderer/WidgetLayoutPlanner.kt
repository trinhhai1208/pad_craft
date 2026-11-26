package com.personal.padcraft.domain.renderer

import kotlin.math.min

/**
 * Pure-Kotlin layout rules shared by the widget bitmap renderer, the TextClock RemoteViews and
 * the Studio preview, so stickers never sit on top of text (unit-testable, no android.*).
 *
 * All values are pixels of the widget bitmap.
 */
object WidgetLayoutPlanner {

    enum class Kind {
        /** Text is centered (digital clock, quote) or top-left (weather). */
        TEXT,
        ANALOG,
        CALENDAR,
        BATTERY,
        COMBINED
    }

    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }

    /**
     * @param sticker where to draw the sticker (null = no sticker for this layout)
     * @param contentInsets space (left, top, right, bottom) the text content must keep free
     */
    data class Plan(val sticker: Box?, val contentInsets: Box)

    private val NO_INSETS = Box(0f, 0f, 0f, 0f)

    /** Width/height ratio from which a widget counts as "wide" (side-by-side text + sticker). */
    const val WIDE_RATIO = 1.4f

    fun isWide(w: Int, h: Int): Boolean = w >= h * WIDE_RATIO

    /** Space kept free in the top-right corner for the 56dp tap-to-refresh hotspot (↻). */
    fun refreshReservePx(density: Float): Float = 48f * density

    fun plan(kind: Kind, w: Int, h: Int, hasSticker: Boolean): Plan {
        if (!hasSticker || kind == Kind.COMBINED) return Plan(null, NO_INSETS)
        val minSide = min(w, h).toFloat()
        val pad = minSide * 0.07f
        return when (kind) {
            Kind.TEXT -> if (isWide(w, h)) {
                // Sticker in its own right-hand column; text is laid out/centered left of it.
                val s = min(h * 0.52f, w * 0.30f)
                Plan(Box(w - pad - s, h - pad - s, w - pad, h - pad), Box(0f, 0f, s + pad, 0f))
            } else {
                // Narrow / square: smaller sticker in the bottom-right, text keeps above it.
                val s = minSide * 0.34f
                Plan(Box(w - pad - s, h - pad - s, w - pad, h - pad), Box(0f, 0f, 0f, s * 0.85f))
            }
            Kind.ANALOG -> {
                // The dial is centered; a small corner sticker only shows on wide widgets.
                if (!isWide(w, h)) return Plan(null, NO_INSETS)
                val s = minSide * 0.34f
                Plan(Box(w - pad - s, h - pad - s, w - pad, h - pad), NO_INSETS)
            }
            Kind.CALENDAR -> {
                // Tucked into the header row, right of the month title.
                // Sized to the title row so it never reaches the weekday header (T2..CN).
                val s = min(h * 0.17f, w * 0.20f)
                Plan(Box(w - pad - s, pad * 0.6f, w - pad, pad * 0.6f + s), Box(0f, 0f, s + pad, 0f))
            }
            Kind.BATTERY -> {
                // Top-left: the sprout grows in the middle, ↻ lives top-right, % at the bottom.
                val s = minSide * 0.30f
                Plan(Box(pad, pad, pad + s, pad + s), NO_INSETS)
            }
            Kind.COMBINED -> Plan(null, NO_INSETS)
        }
    }

    /**
     * Digital clock text sizes (dp) that fit BOTH the height and the available width
     * (TextClock does not shrink by itself and would wrap "07:00" onto two lines).
     */
    fun digitalClockSizesDp(
        availWidthDp: Float,
        availHeightDp: Float,
        fontScale: Float,
        use24Hour: Boolean,
        showDate: Boolean
    ): Pair<Float, Float> {
        val byHeight = availHeightDp * (if (showDate) 0.40f else 0.55f)
        // Bold digits are ~0.62em wide: "HH:mm" ≈ 3.1em, "hh:mm AM" ≈ 4.6em (+10% margin).
        val ems = if (use24Hour) 3.1f else 4.6f
        val byWidth = availWidthDp * 0.90f / ems
        val clock = (min(byHeight, byWidth) * fontScale).coerceIn(14f, 96f)
        val date = (clock * 0.28f).coerceIn(9f, 24f)
        return clock to date
    }
}
