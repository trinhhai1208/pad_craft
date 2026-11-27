package com.personal.padcraft.domain.renderer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import com.personal.padcraft.data.model.ControlBubbleSpec
import com.personal.padcraft.data.model.CountdownSpec
import com.personal.padcraft.data.model.HabitCheckSpec
import com.personal.padcraft.data.model.MusicMoodSpec
import com.personal.padcraft.data.model.PolaroidPhotoSpec
import com.personal.padcraft.data.model.WeekScheduleSpec
import com.personal.padcraft.data.storage.AssetRef
import com.personal.padcraft.data.storage.ColorHexParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Canvas drawing for the extended widgets: Countdown, Habit Check, Week Schedule, Music Mood,
 * Polaroid Photo and Control Bubble, in the soft "puffy sticker" style of `themes_gallery.html`
 * (rounded faces, dashed doodle border, soft shadows, small playful details). Every function
 * draws inside the box the sticker leaves free (`insets`, see [WidgetLayoutPlanner]) and shrinks
 * its text instead of overflowing the card.
 */
internal object ExtraWidgetDrawer {

    private val VI = Locale("vi", "VN")

    // Rounded "kawaii" faces (system families: 0 KB, full Vietnamese diacritics).
    private val BOLD: Typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
    private val REGULAR: Typeface = Typeface.create("sans-serif-rounded", Typeface.NORMAL)
    private val CURSIVE: Typeface = Typeface.create("cursive", Typeface.BOLD)
    private val HANDWRITTEN_FALLBACK: Typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD_ITALIC)

    /**
     * Android's system `cursive` font (`DancingScript-Regular.ttf`) only covers Basic Latin +
     * Latin-1 (`<= U+00FF`) and lacks Vietnamese Extended Latin (`đ, ă, ơ, ư, U+1EA0..U+1EFF`),
     * while `Paint.hasGlyph` still returns true via the Roboto fallback chain — producing mixed
     * ransom-note glyphs. Use uniform rounded bold-italic whenever non-Latin-1 letters appear.
     */
    private fun captionTypefaceFor(text: String): Typeface {
        val hasExtendedLetters = text.any { Character.isLetter(it) && it.code > 0x00FF }
        return if (hasExtendedLetters) HANDWRITTEN_FALLBACK else CURSIVE
    }

    private fun contentBox(
        w: Int,
        h: Int,
        padY: Float,
        insets: WidgetLayoutPlanner.Box,
        outlineRadiusPx: Float = 0f
    ): RectF {
        val padX = maxOf(padY, outlineRadiusPx * 0.42f)
        return RectF(padX + insets.left, padY + insets.top, w - padX - insets.right, h - padY - insets.bottom)
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    private fun blend(a: Int, b: Int, t: Float): Int = Color.argb(
        255,
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    private fun isDark(color: Int): Boolean =
        (Color.red(color) * 0.299 + Color.green(color) * 0.587 + Color.blue(color) * 0.114) < 140

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Soft, slightly offset drop shadow (software canvas: setShadowLayer works on shapes). */
    private fun softShadow(paint: Paint, density: Float, radiusDp: Float = 4f, alpha: Int = 0x26) = paint.apply {
        setShadowLayer(radiusDp * density, 0f, radiusDp * 0.45f * density, alpha shl 24)
    }

    /** Glossy highlight in the upper-left of a round shape ("puffy" sticker look). */
    private fun drawShine(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        canvas.drawOval(RectF(cx - r * 0.62f, cy - r * 0.72f, cx - r * 0.08f, cy - r * 0.38f), fill(0x66FFFFFF))
    }

    /**
     * Hand-drawn dashed inner border (the gallery's `doodle-dash`), inset from the card edge so it
     * follows the rounded outline.
     */
    fun drawDoodleFrame(canvas: Canvas, w: Int, h: Int, density: Float, cornerRadiusDp: Float, ink: Int) {
        val inset = 7f * density
        val r = (cornerRadiusDp - 6f).coerceAtLeast(8f) * density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 60)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            strokeCap = Paint.Cap.ROUND
            pathEffect = DashPathEffect(floatArrayOf(5f * density, 4.5f * density), 0f)
        }
        canvas.drawRoundRect(RectF(inset, inset, w - inset, h - inset), r, r, paint)
    }

    /** Tiny four-point sparkle. */
    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx, cy, cx + r, cy)
            quadTo(cx, cy, cx, cy + r)
            quadTo(cx, cy, cx - r, cy)
            quadTo(cx, cy, cx, cy - r)
            close()
        }
        canvas.drawPath(p, fill(color))
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val p = Path().apply {
            moveTo(cx, cy + s * 0.85f)
            cubicTo(cx - s * 1.3f, cy - s * 0.1f, cx - s * 0.6f, cy - s * 1.05f, cx, cy - s * 0.4f)
            cubicTo(cx + s * 0.6f, cy - s * 1.05f, cx + s * 1.3f, cy - s * 0.1f, cx, cy + s * 0.85f)
            close()
        }
        canvas.drawPath(p, fill(color))
    }

    private fun fitText(paint: Paint, text: String, maxW: Float) {
        val tw = paint.measureText(text)
        if (tw > maxW && tw > 0f) paint.textSize *= maxW / tw
    }

    /** Shrinks the text down to 75% first, then cuts it with "…" if it still does not fit. */
    private fun ellipsize(paint: Paint, text: String, maxW: Float): String {
        if (maxW <= 0f) return ""
        val tw = paint.measureText(text)
        if (tw <= maxW) return text
        val minSize = paint.textSize * 0.75f
        paint.textSize = maxOf(minSize, paint.textSize * (maxW / tw) * 0.98f)
        while (paint.measureText(text) > maxW && paint.textSize > minSize) {
            paint.textSize = maxOf(minSize, paint.textSize * 0.96f)
        }
        if (paint.measureText(text) <= maxW) return text
        val dots = "…"
        val n = paint.breakText(text, true, (maxW - paint.measureText(dots)).coerceAtLeast(0f), null)
        return if (n <= 0) dots else text.substring(0, n).trimEnd() + dots
    }

    // ---------------------------------------------------------------- Countdown

    fun drawCountdown(
        canvas: Canvas, w: Int, h: Int, density: Float, outlineRadiusPx: Float,
        spec: CountdownSpec, insets: WidgetLayoutPlanner.Box
    ) {
        val pad = min(w, h) * 0.12f
        var box = contentBox(w, h, pad, insets, outlineRadiusPx)
        val textColor = ColorHexParser.parse(spec.textColorHex, 0xFF3B5998.toInt())
        val accent = ColorHexParser.parse(spec.accentColorHex, 0xFF0284C7.toInt())

        val hasTarget = spec.targetEpochMillis > 0L
        val days = if (hasTarget) ExtraWidgetMath.daysUntil(System.currentTimeMillis(), spec.targetEpochMillis) else null
        val title = spec.title.ifBlank { "Sự kiện" }
        val dateLine = if (hasTarget) SimpleDateFormat("EEEE, dd/MM", VI).format(Date(spec.targetEpochMillis)) else "Chưa chọn ngày"

        // Tear-off calendar page on the right (only when there is room and no sticker there).
        if (hasTarget && insets.right == 0f && box.width() > box.height() * 1.5f) {
            val side = min(box.height() * 0.80f, box.width() * 0.32f)
            val cal = RectF(box.right - side, box.centerY() - side / 2f, box.right, box.centerY() + side / 2f)
            drawCalendarPage(canvas, cal, density, accent, textColor, spec.targetEpochMillis)
            box = RectF(box.left, box.top, cal.left - pad * 0.4f, box.bottom)
        }

        // Headline: big number + small unit ("14" "ngày nữa"), or a short phrase.
        val number: String
        val unit: String
        when {
            days == null -> { number = "--"; unit = "ngày" }
            days > 0 -> { number = days.toString(); unit = "ngày nữa" }
            days == 0L -> { number = "Hôm nay"; unit = "!" }
            else -> { number = (-days).toString(); unit = "ngày trước" }
        }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent; typeface = BOLD
            textSize = (box.height() * 0.13f).coerceIn(9f * density, 15f * density)
            letterSpacing = 0.04f
        }
        val bigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor; typeface = BOLD
            textSize = (box.height() * 0.40f).coerceIn(18f * density, 60f * density)
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent; typeface = BOLD
            textSize = bigPaint.textSize * 0.36f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor; typeface = BOLD
            textSize = (box.height() * 0.13f).coerceIn(10f * density, 18f * density)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(textColor, 165); typeface = REGULAR
            textSize = (box.height() * 0.10f).coerceIn(9f * density, 14f * density)
        }

        val blockH = labelPaint.textSize * 1.3f + bigPaint.textSize * 1.0f + titlePaint.textSize * 1.4f + subPaint.textSize * 1.4f
        val scale = min(1f, box.height() / blockH)
        if (scale < 1f) {
            labelPaint.textSize *= scale; bigPaint.textSize *= scale; unitPaint.textSize *= scale
            titlePaint.textSize *= scale; subPaint.textSize *= scale
        }
        val gap = 4f * density
        val headW = bigPaint.measureText(number) + gap + unitPaint.measureText(unit)
        if (headW > box.width()) {
            val k = box.width() / headW
            bigPaint.textSize *= k; unitPaint.textSize *= k
        }

        var y = box.top + (box.height() - blockH * scale).coerceAtLeast(0f) / 2f
        y += labelPaint.textSize
        drawSparkle(canvas, box.left + labelPaint.textSize * 0.45f, y - labelPaint.textSize * 0.35f, labelPaint.textSize * 0.5f, 0xFFFBBF24.toInt())
        canvas.drawText("Đếm ngược", box.left + labelPaint.textSize * 1.15f, y, labelPaint)
        y += bigPaint.textSize * 1.0f
        canvas.drawText(number, box.left, y, bigPaint)
        canvas.drawText(unit, box.left + bigPaint.measureText(number) + gap, y, unitPaint)
        y += titlePaint.textSize * 1.4f
        canvas.drawText(ellipsize(titlePaint, title, box.width()), box.left, y, titlePaint)
        y += subPaint.textSize * 1.4f
        canvas.drawText(ellipsize(subPaint, dateLine, box.width()), box.left, y, subPaint)
    }

    /** A little tilted tear-off calendar page showing the target date. */
    private fun drawCalendarPage(canvas: Canvas, r: RectF, density: Float, accent: Int, ink: Int, target: Long) {
        canvas.save()
        canvas.rotate(6f, r.centerX(), r.centerY())
        val radius = r.width() * 0.16f
        canvas.drawRoundRect(r, radius, radius, softShadow(fill(0xFFFFFDF8.toInt()), density, 5f, 0x2A))
        val headH = r.height() * 0.30f
        canvas.save()
        canvas.clipRect(r.left, r.top, r.right, r.top + headH)
        canvas.drawRoundRect(r, radius, radius, fill(accent))
        canvas.restore()
        for (k in listOf(0.32f, 0.68f)) {
            canvas.drawCircle(r.left + r.width() * k, r.top + headH * 0.30f, r.width() * 0.045f, fill(Color.WHITE))
        }
        val month = "Th ${SimpleDateFormat("M", VI).format(Date(target))}"
        val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark(accent)) Color.WHITE else ink; typeface = BOLD; textAlign = Paint.Align.CENTER
            textSize = headH * 0.40f
        }
        canvas.drawText(month, r.centerX(), r.top + headH * 0.88f, mPaint)
        val dPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; typeface = BOLD; textAlign = Paint.Align.CENTER
            textSize = (r.height() - headH) * 0.55f
        }
        val day = SimpleDateFormat("d", VI).format(Date(target))
        val baseline = r.top + headH + (r.height() - headH) / 2f - (dPaint.descent() + dPaint.ascent()) / 2f
        canvas.drawText(day, r.centerX(), baseline, dPaint)
        drawHeart(canvas, r.right - r.width() * 0.13f, r.bottom - r.height() * 0.15f, r.width() * 0.1f, 0xFFF472B6.toInt())
        canvas.restore()
    }

    // ---------------------------------------------------------------- Habit check

    fun drawHabitCheck(
        canvas: Canvas, w: Int, h: Int, density: Float, outlineRadiusPx: Float,
        spec: HabitCheckSpec, updatedAt: Long, insets: WidgetLayoutPlanner.Box
    ) {
        val pad = min(w, h) * 0.11f
        val box = contentBox(w, h, pad, insets, outlineRadiusPx)
        val textColor = ColorHexParser.parse(spec.textColorHex, 0xFF3B5998.toInt())
        val target = ExtraWidgetMath.clampTarget(spec.targetCount)
        val done = ExtraWidgetMath.effectiveHabitCount(spec.completedCount, target, updatedAt, System.currentTimeMillis())
        val (fillColor, glyph) = habitPalette(spec.iconType)

        // Header: title on the left, "3/6" pill on the right, both clear of the "+1" corner hotspot.
        val reserve = (WidgetLayoutPlanner.refreshReservePx(density) - pad - insets.right).coerceAtLeast(0f)
        val headerRight = box.right - reserve
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor; typeface = BOLD
            textSize = (box.height() * 0.15f).coerceIn(10f * density, 18f * density)
        }
        val countPaint = Paint(titlePaint).apply {
            color = blend(glyph, textColor, 0.35f); textAlign = Paint.Align.CENTER; textSize = titlePaint.textSize * 0.9f
        }
        val countText = "$done/$target"
        val pillW = countPaint.measureText(countText) + countPaint.textSize * 1.1f
        val pillH = countPaint.textSize * 1.5f
        val title = spec.habitTitle.ifBlank { "Thói quen" }
        val sideBySide = headerRight - box.left - pillW - 8f * density >= titlePaint.measureText(title) * 0.75f
        var headerY = box.top + titlePaint.textSize
        fun drawCountPill(left: Float, centerY: Float) {
            val rr = RectF(left, centerY - pillH / 2f, left + pillW, centerY + pillH / 2f)
            canvas.drawRoundRect(rr, pillH / 2f, pillH / 2f, fill(fillColor))
            val b = rr.centerY() - (countPaint.descent() + countPaint.ascent()) / 2f
            canvas.drawText(countText, rr.centerX(), b, countPaint)
        }
        if (sideBySide) {
            val titleMax = headerRight - box.left - pillW - 8f * density
            canvas.drawText(ellipsize(titlePaint, title, titleMax), box.left, headerY, titlePaint)
            drawCountPill(headerRight - pillW, headerY - titlePaint.textSize * 0.35f)
        } else {
            canvas.drawText(ellipsize(titlePaint, title, headerRight - box.left), box.left, headerY, titlePaint)
            headerY += pillH * 1.1f
            drawCountPill(box.left, headerY - titlePaint.textSize * 0.35f)
        }

        // Marks below the header, on a gentle wave so the row does not look ruled.
        // On short 4x1 cards (gridTop < 44dp), also keep the right-most mark clear of the "+" hotspot.
        val gridTop = headerY + titlePaint.textSize * 0.75f
        val gridH = (box.bottom - gridTop).coerceAtLeast(8f)
        val gridRight = if (gridTop < 44f * density) headerRight else box.right
        val gridAvailW = (gridRight - box.left).coerceAtLeast(8f)
        val (cols, rows) = ExtraWidgetMath.habitGrid(target, gridAvailW, gridH)
        val cell = min(gridAvailW / cols, gridH / rows)
        val r = cell * 0.38f
        val gridW = cell * cols
        val left0 = box.left + (gridAvailW - gridW) / 2f
        val top0 = gridTop + (gridH - cell * rows) / 2f
        val onPaint = softShadow(fill(fillColor), density, 3f, 0x22)
        val offPaint = fill(0x8CFFFFFF.toInt())
        val offRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(glyph, 70); style = Paint.Style.STROKE; strokeWidth = (r * 0.07f).coerceAtLeast(1f * density)
            pathEffect = DashPathEffect(floatArrayOf(r * 0.22f, r * 0.18f), 0f)
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = (r * 0.12f).coerceAtLeast(1.5f * density)
        }
        val glyphOn = fill(glyph)
        val glyphOff = fill(withAlpha(glyph, 70))
        for (i in 0 until target) {
            val col = i % cols
            val wave = if (rows == 1) (if (col % 2 == 0) -1f else 1f) * cell * 0.05f else 0f
            val cx = left0 + cell * (col + 0.5f)
            val cy = top0 + cell * (i / cols + 0.5f) + wave
            if (i < done) {
                canvas.drawCircle(cx, cy, r, onPaint)
                canvas.drawCircle(cx, cy, r, ring)
                drawHabitGlyph(canvas, spec.iconType, cx, cy, r * 0.56f, glyphOn)
                drawShine(canvas, cx, cy, r)
            } else {
                canvas.drawCircle(cx, cy, r, offPaint)
                canvas.drawCircle(cx, cy, r * 0.94f, offRing)
                drawHabitGlyph(canvas, spec.iconType, cx, cy, r * 0.5f, glyphOff)
            }
        }
        // All done: a few celebratory sparkles.
        if (done >= target) {
            val spark = 0xFFFBBF24.toInt()
            drawSparkle(canvas, left0 - cell * 0.05f, top0 + cell * 0.1f, r * 0.35f, spark)
            drawSparkle(canvas, left0 + gridW + cell * 0.02f, top0 + cell * rows * 0.25f, r * 0.28f, spark)
        }
    }

    /** (circle fill, glyph color) per habit icon. */
    private fun habitPalette(iconType: String): Pair<Int, Int> = when (iconType) {
        "star" -> 0xFFFEF3C7.toInt() to 0xFFF59E0B.toInt()
        "heart" -> 0xFFFCE7F3.toInt() to 0xFFEC4899.toInt()
        "leaf" -> 0xFFDCFCE7.toInt() to 0xFF22C55E.toInt()
        else -> 0xFFBAE6FD.toInt() to 0xFF0EA5E9.toInt()
    }

    private fun drawHabitGlyph(canvas: Canvas, type: String, cx: Float, cy: Float, s: Float, paint: Paint) {
        val p = Path()
        when (type) {
            "star" -> {
                for (i in 0 until 10) {
                    val rad = if (i % 2 == 0) s * 0.92f else s * 0.5f
                    val a = Math.toRadians(-90.0 + i * 36.0)
                    val x = cx + (rad * cos(a)).toFloat()
                    val y = cy + (rad * sin(a)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                // Chubby star: rounded tips via a thick stroke of the same color.
                canvas.drawPath(p, Paint(paint).apply {
                    style = Paint.Style.FILL_AND_STROKE; strokeJoin = Paint.Join.ROUND; strokeWidth = s * 0.22f
                })
                return
            }
            "heart" -> {
                p.moveTo(cx, cy + s * 0.85f)
                p.cubicTo(cx - s * 1.3f, cy - s * 0.1f, cx - s * 0.6f, cy - s * 1.05f, cx, cy - s * 0.4f)
                p.cubicTo(cx + s * 0.6f, cy - s * 1.05f, cx + s * 1.3f, cy - s * 0.1f, cx, cy + s * 0.85f)
                p.close()
            }
            "leaf" -> {
                p.moveTo(cx - s * 0.7f, cy + s * 0.7f)
                p.quadTo(cx - s * 0.8f, cy - s * 0.8f, cx + s * 0.8f, cy - s * 0.8f)
                p.quadTo(cx + s * 0.8f, cy + s * 0.8f, cx - s * 0.7f, cy + s * 0.7f)
                p.close()
            }
            else -> { // water drop
                p.moveTo(cx, cy - s)
                p.cubicTo(cx + s * 0.35f, cy - s * 0.45f, cx + s * 0.8f, cy - s * 0.05f, cx + s * 0.8f, cy + s * 0.3f)
                p.cubicTo(cx + s * 0.8f, cy + s * 0.78f, cx + s * 0.42f, cy + s, cx, cy + s)
                p.cubicTo(cx - s * 0.42f, cy + s, cx - s * 0.8f, cy + s * 0.78f, cx - s * 0.8f, cy + s * 0.3f)
                p.cubicTo(cx - s * 0.8f, cy - s * 0.05f, cx - s * 0.35f, cy - s * 0.45f, cx, cy - s)
                p.close()
            }
        }
        canvas.drawPath(p, paint)
    }

    /** "+" bubble in the top-right 56dp hotspot of `widget_canvas.xml` (habit "+1" tap). */
    fun drawPlusGlyph(canvas: Canvas, widthPx: Int, density: Float, color: Int) {
        val cx = widthPx - 28f * density
        val cy = 28f * density
        val r = 5.5f * density
        canvas.drawCircle(cx, cy, r + 7f * density, softShadow(fill(0xCCFFFFFF.toInt()), density, 3f, 0x1E))
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; alpha = 200
            style = Paint.Style.STROKE; strokeWidth = 2.4f * density; strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - r, cy, cx + r, cy, stroke)
        canvas.drawLine(cx, cy - r, cx, cy + r, stroke)
    }

    // ---------------------------------------------------------------- Week schedule

    fun drawWeekSchedule(
        canvas: Canvas, w: Int, h: Int, density: Float, outlineRadiusPx: Float,
        spec: WeekScheduleSpec, insets: WidgetLayoutPlanner.Box
    ) {
        val pad = min(w, h) * 0.10f
        val padX = maxOf(pad, outlineRadiusPx * 0.40f)
        val box = RectF(padX, pad, w - padX, h - pad)
        val textColor = ColorHexParser.parse(spec.textColorHex, 0xFF3B5998.toInt())
        val accent = ColorHexParser.parse(spec.accentColorHex, 0xFF0EA5E9.toInt())
        val (week, todayCol) = ExtraWidgetMath.currentWeek(System.currentTimeMillis())

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor; typeface = BOLD
            textSize = (box.height() * 0.16f).coerceIn(10f * density, 18f * density)
        }
        val dotR = headerPaint.textSize * 0.28f
        val textLeft = box.left + dotR * 2f + headerPaint.textSize * 0.35f
        // The (optional) header sticker sits right of the title: keep clear of it.
        val headerMax = (box.right - insets.right - textLeft).coerceAtLeast(box.width() * 0.4f)
        val longHeader = "Tuần này · Tháng ${week[todayCol].monthValue}"
        // Narrow cards: a shorter title stays readable instead of shrinking to a few px.
        val header = if (headerPaint.measureText(longHeader) * 0.8f > headerMax) "Tháng ${week[todayCol].monthValue}" else longHeader
        fitText(headerPaint, header, headerMax)
        val headerY = box.top + headerPaint.textSize
        canvas.drawCircle(box.left + dotR, headerY - headerPaint.textSize * 0.34f, dotR, fill(accent))
        canvas.drawText(header, textLeft, headerY, headerPaint)

        val rowTop = headerY + headerPaint.textSize * 0.7f
        val rowH = (box.bottom - rowTop).coerceAtLeast(12f)
        val gap = (box.width() * 0.018f).coerceAtLeast(2f * density)
        val cellW = (box.width() - gap * 6f) / 7f
        val labels = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER; typeface = BOLD
            textSize = min(cellW * 0.36f, rowH * 0.22f).coerceIn(7f * density, 14f * density)
        }
        val dayPaint = Paint(namePaint).apply {
            textSize = min(cellW * 0.46f, rowH * 0.30f).coerceIn(8f * density, 20f * density)
        }
        val pillH = min(rowH, cellW * 1.8f)
        val radius = min(cellW, pillH) * 0.48f
        val totalText = namePaint.textSize + dayPaint.textSize * 1.25f
        val restPaint = softShadow(fill(0xB3FFFFFF.toInt()), density, 2.5f, 0x14)
        for (i in 0..6) {
            val left = box.left + i * (cellW + gap)
            val isToday = spec.highlightToday && i == todayCol
            val lift = if (isToday) pillH * 0.06f else 0f
            val pillTop = rowTop + (rowH - pillH) / 2f - lift
            val rect = RectF(left, pillTop, left + cellW, pillTop + pillH)
            if (isToday) {
                val todayPaint = softShadow(fill(accent), density, 4f, 0x30).apply {
                    shader = LinearGradient(0f, rect.top, 0f, rect.bottom, blend(accent, Color.WHITE, 0.2f), accent, Shader.TileMode.CLAMP)
                }
                canvas.drawRoundRect(rect, radius, radius, todayPaint)
                drawShine(canvas, rect.centerX(), rect.top + rect.width() * 0.55f, rect.width() * 0.45f)
            } else {
                canvas.drawRoundRect(rect, radius, radius, restPaint)
            }
            val ink = when {
                isToday -> if (isDark(accent)) Color.WHITE else textColor
                i == 6 -> blend(textColor, 0xFFE11D48.toInt(), 0.45f) // Sunday in a soft red
                else -> textColor
            }
            namePaint.color = withAlpha(ink, if (isToday) 235 else 170)
            dayPaint.color = ink
            val top = rect.centerY() - totalText / 2f
            canvas.drawText(labels[i], rect.centerX(), top + namePaint.textSize, namePaint)
            canvas.drawText(week[i].dayOfMonth.toString(), rect.centerX(), top + namePaint.textSize + dayPaint.textSize * 1.2f, dayPaint)
            if (isToday) {
                // Tiny heart crowning today's pill.
                drawHeart(canvas, rect.right - rect.width() * 0.1f, rect.top + rect.width() * 0.05f, rect.width() * 0.17f, 0xFFF472B6.toInt())
            }
        }
    }

    // ---------------------------------------------------------------- Music mood

    fun drawMusicMood(
        canvas: Canvas, w: Int, h: Int, density: Float,
        spec: MusicMoodSpec, insets: WidgetLayoutPlanner.Box
    ) {
        val pad = min(w, h) * 0.11f
        val box = contentBox(w, h, pad, insets)
        val textColor = ColorHexParser.parse(spec.textColorHex, 0xFF3B5998.toInt())
        val vinyl = ColorHexParser.parse(spec.vinylColorHex, 0xFFF9A8D4.toInt())

        val stacked = box.width() < box.height() * 1.25f
        val discD = if (stacked) min(box.width(), box.height() * 0.56f) else min(box.height() * 0.92f, box.width() * 0.40f)
        val discCx = if (stacked) box.centerX() else box.left + discD / 2f
        val discCy = if (stacked) box.top + discD / 2f else box.centerY()
        drawVinyl(canvas, discCx, discCy, discD / 2f, vinyl, density)
        // Floating notes around the disc (kept clear of the left doodle border on wide cards).
        val noteColor = withAlpha(blend(vinyl, textColor, 0.35f), 200)
        drawNote(canvas, discCx + discD * 0.48f, discCy - discD * 0.40f, discD * 0.12f, noteColor, double = true)
        if (stacked) {
            drawNote(canvas, discCx - discD * 0.50f, discCy - discD * 0.40f, discD * 0.09f, withAlpha(noteColor, 140), double = false)
        } else {
            drawNote(canvas, discCx + discD * 0.48f, discCy + discD * 0.26f, discD * 0.09f, withAlpha(noteColor, 145), double = false)
        }

        val textLeft: Float
        val textW: Float
        val textTop: Float
        val textH: Float
        if (stacked) {
            textLeft = box.left; textW = box.width()
            textTop = box.top + discD + pad * 0.3f; textH = box.bottom - textTop
        } else {
            // Leave room for the floating double note at the disc's top-right.
            textLeft = box.left + discD + discD * 0.30f + pad * 0.4f; textW = box.right - textLeft
            textTop = box.top; textH = box.height()
        }
        val align = if (stacked) Paint.Align.CENTER else Paint.Align.LEFT
        val x = if (stacked) box.centerX() else textLeft
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor; typeface = BOLD; textAlign = align
            textSize = (textH * 0.24f).coerceIn(10f * density, 22f * density)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(textColor, 170); typeface = REGULAR; textAlign = align
            textSize = (titlePaint.textSize * 0.72f).coerceAtLeast(8f * density)
        }
        val statePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = blend(vinyl, textColor, 0.5f); typeface = BOLD; textAlign = Paint.Align.LEFT
            textSize = subPaint.textSize
        }
        val blockH = titlePaint.textSize * 1.1f + subPaint.textSize * 1.4f + statePaint.textSize * 1.7f
        val scale = min(1f, textH / blockH)
        if (scale < 1f) { titlePaint.textSize *= scale; subPaint.textSize *= scale; statePaint.textSize *= scale }
        var y = textTop + ((textH - blockH * scale) / 2f).coerceAtLeast(0f) + titlePaint.textSize
        canvas.drawText(ellipsize(titlePaint, spec.trackTitle.ifBlank { "Bài hát" }, textW), x, y, titlePaint)
        y += subPaint.textSize * 1.4f
        canvas.drawText(ellipsize(subPaint, spec.artistSubtitle, textW), x, y, subPaint)
        y += statePaint.textSize * 1.7f
        // Little equalizer bars + "Đang phát".
        val label = "Đang phát"
        val barW = statePaint.textSize * 0.22f
        val eqW = barW * 5f
        val rowW = eqW + statePaint.textSize * 0.4f + statePaint.measureText(label)
        val startX = if (stacked) box.centerX() - rowW / 2f else textLeft
        val barPaint = fill(statePaint.color)
        listOf(0.55f, 1f, 0.75f).forEachIndexed { k, hk ->
            val bh = statePaint.textSize * 0.9f * hk
            val bx = startX + k * barW * 2f
            canvas.drawRoundRect(RectF(bx, y - bh, bx + barW, y), barW / 2f, barW / 2f, barPaint)
        }
        canvas.drawText(label, startX + eqW + statePaint.textSize * 0.4f, y, statePaint)
    }

    private fun drawNote(canvas: Canvas, x: Float, y: Float, s: Float, color: Int, double: Boolean) {
        val p = fill(color)
        val stem = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = s * 0.22f; strokeCap = Paint.Cap.ROUND }
        canvas.drawOval(RectF(x - s * 0.55f, y + s * 0.55f, x + s * 0.25f, y + s * 1.1f), p)
        canvas.drawLine(x + s * 0.18f, y + s * 0.8f, x + s * 0.18f, y - s * 0.5f, stem)
        if (double) {
            val x2 = x + s * 1.1f
            canvas.drawOval(RectF(x2 - s * 0.55f, y + s * 0.4f, x2 + s * 0.25f, y + s * 0.95f), p)
            canvas.drawLine(x2 + s * 0.18f, y + s * 0.65f, x2 + s * 0.18f, y - s * 0.65f, stem)
            canvas.drawLine(x + s * 0.18f, y - s * 0.5f, x2 + s * 0.18f, y - s * 0.65f, Paint(stem).apply { strokeWidth = s * 0.3f })
        } else {
            canvas.drawLine(x + s * 0.18f, y - s * 0.5f, x + s * 0.6f, y - s * 0.1f, stem)
        }
    }

    private fun drawVinyl(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, density: Float) {
        // Pastel swirl like the gallery disc (pink -> sky -> butter), led by the template color.
        val sky = blend(color, 0xFFBAE6FD.toInt(), 0.65f)
        val butter = blend(color, 0xFFFDE68A.toInt(), 0.65f)
        val base = softShadow(fill(color), density, 5f, 0x2A).apply {
            shader = SweepGradient(cx, cy, intArrayOf(color, sky, butter, color), null)
        }
        canvas.drawCircle(cx, cy, r, base)
        val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0x40FFFFFF
            style = Paint.Style.STROKE; strokeWidth = (r * 0.03f).coerceAtLeast(1f)
        }
        for (k in 1..3) canvas.drawCircle(cx, cy, r * (0.48f + k * 0.13f), groove)
        canvas.drawCircle(cx, cy, r * 0.32f, fill(0xFFFFFBF4.toInt()))
        // Label: a tiny smiling face, so the disc reads as "cute" rather than technical.
        val face = blend(color, 0xFF475569.toInt(), 0.6f)
        canvas.drawCircle(cx - r * 0.1f, cy - r * 0.04f, r * 0.03f, fill(face))
        canvas.drawCircle(cx + r * 0.1f, cy - r * 0.04f, r * 0.03f, fill(face))
        canvas.drawArc(
            RectF(cx - r * 0.07f, cy - r * 0.04f, cx + r * 0.07f, cy + r * 0.08f), 20f, 140f, false,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = face; style = Paint.Style.STROKE; strokeWidth = r * 0.025f; strokeCap = Paint.Cap.ROUND }
        )
        canvas.drawCircle(cx - r * 0.17f, cy + r * 0.06f, r * 0.04f, fill(0x66F472B6))
        canvas.drawCircle(cx + r * 0.17f, cy + r * 0.06f, r * 0.04f, fill(0x66F472B6))
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = (r * 0.06f).coerceAtLeast(1.5f * density)
        })
        drawShine(canvas, cx, cy, r)
    }

    // ---------------------------------------------------------------- Polaroid photo

    fun drawPolaroid(
        context: Context, canvas: Canvas, w: Int, h: Int, density: Float,
        spec: PolaroidPhotoSpec, fallbackStickerRef: String?
    ) {
        val pad = min(w, h) * 0.11f
        val frame = RectF(pad, pad, w - pad, h - pad)
        val textColor = ColorHexParser.parse(spec.textColorHex, 0xFF3B5998.toInt())
        val wide = frame.width() > frame.height() * 1.45f

        canvas.save()
        canvas.rotate(if (wide) -1.8f else -3f, frame.centerX(), frame.centerY())
        val radius = 5f * density
        canvas.drawRoundRect(frame, radius, radius, softShadow(fill(0xFFFFFDF6.toInt()), density, 6f, 0x30))

        val inner = min(frame.width(), frame.height()) * 0.07f
        val photo: RectF
        val caption: RectF
        if (wide) {
            // Square photo on the left, caption on the right.
            val side = frame.height() - inner * 2f
            photo = RectF(frame.left + inner, frame.top + inner, frame.left + inner + side, frame.top + inner + side)
            caption = RectF(photo.right + inner, frame.top + inner, frame.right - inner, frame.bottom - inner)
        } else {
            val captionH = (frame.height() * 0.22f).coerceAtLeast(18f * density)
            photo = RectF(frame.left + inner, frame.top + inner, frame.right - inner, frame.bottom - captionH)
            caption = RectF(frame.left + inner, photo.bottom, frame.right - inner, frame.bottom)
        }
        val photoRadius = 3f * density
        val clip = Path().apply { addRoundRect(photo, photoRadius, photoRadius, Path.Direction.CW) }

        val photoFile = AssetRef.toMediaFile(context.filesDir, spec.photoRef)
        val bmp = if (photoFile != null && photoFile.exists()) {
            WidgetBitmapRenderer.decodeSampled(photoFile.absolutePath, photo.width().toInt(), photo.height().toInt())
        } else null
        if (bmp != null) {
            try {
                canvas.save()
                canvas.clipPath(clip)
                canvas.translate(photo.left, photo.top)
                WidgetBitmapRenderer.drawCenterCropBitmap(canvas, bmp, photo.width().toInt(), photo.height().toInt())
                canvas.restore()
            } finally {
                bmp.recycle()
            }
        } else {
            // Soft sky backdrop with a warm glow behind the sticker.
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawRect(photo, fill(0xFFE0F2FE.toInt()).apply {
                shader = RadialGradient(
                    photo.centerX(), photo.top + photo.height() * 0.35f, photo.width() * 0.7f,
                    0xFFFFF7E6.toInt(), 0xFFDBEAFE.toInt(), Shader.TileMode.CLAMP
                )
            })
            canvas.restore()
            val sticker = spec.photoRef?.takeIf { AssetRef.isBuiltin(it) }
                ?: fallbackStickerRef
                ?: "builtin:chibi_bunny_daisy"
            val inset = min(photo.width(), photo.height()) * 0.1f
            BotanicalDecorationDrawer.drawSticker(
                context, canvas, sticker,
                RectF(photo.left + inset, photo.top + inset, photo.right - inset, photo.bottom - inset)
            )
        }

        // Striped washi tape straddling the top edge, a bit askew (stays inside the widget outline).
        val tapeW = frame.width() * 0.26f
        canvas.save()
        canvas.rotate(4f, frame.centerX(), frame.top)
        val tape = RectF(frame.centerX() - tapeW / 2f, frame.top - inner * 0.6f, frame.centerX() + tapeW / 2f, frame.top + inner * 1.1f)
        canvas.clipRect(tape)
        canvas.drawRect(tape, fill(0xB3FBCFE8.toInt()))
        val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF; strokeWidth = tape.height() * 0.2f }
        var sx = tape.left - tape.height()
        while (sx < tape.right) {
            canvas.drawLine(sx, tape.bottom, sx + tape.height() * 0.7f, tape.top, stripe)
            sx += tape.height() * 0.9f
        }
        canvas.restore()

        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor; typeface = captionTypefaceFor(spec.captionText)
            textAlign = if (wide) Paint.Align.LEFT else Paint.Align.CENTER
            textSize = (if (wide) caption.height() * 0.32f else caption.height() * 0.55f).coerceIn(10f * density, 26f * density)
        }
        // Shrink to fit (not below 9dp) before falling back to "…"; account for non-linear kerning.
        val minCapPx = 9f * density
        val fullW = capPaint.measureText(spec.captionText)
        if (fullW > caption.width() && fullW > 0f) {
            capPaint.textSize = maxOf(minCapPx, capPaint.textSize * (caption.width() / fullW) * 0.98f)
            while (capPaint.measureText(spec.captionText) > caption.width() && capPaint.textSize > minCapPx) {
                capPaint.textSize = maxOf(minCapPx, capPaint.textSize * 0.96f)
            }
        }
        val text = ellipsize(capPaint, spec.captionText, caption.width())
        val baseline = caption.centerY() - (capPaint.descent() + capPaint.ascent()) / 2f
        canvas.drawText(text, if (wide) caption.left else caption.centerX(), baseline, capPaint)
        canvas.restore()
    }

    // ---------------------------------------------------------------- Control bubbles

    /** Bubbles go 2 x 2 on square / narrow cards with more than 2 bubbles (`widget_bubbles_grid.xml`). */
    fun bubblesUseGrid(w: Int, h: Int, count: Int): Boolean = count > 2 && !WidgetLayoutPlanner.isWide(w, h)

    /** Gallery pastels per key (sky, indigo, amber, purple...), blended with the template tint. */
    private fun bubbleColor(key: String): Int = when (key) {
        "wifi" -> 0xFFE0F2FE.toInt()
        "sound" -> 0xFFE0E7FF.toInt()
        "brightness" -> 0xFFFEF3C7.toInt()
        "night" -> 0xFFF3E8FF.toInt()
        "bluetooth" -> 0xFFDBEAFE.toInt()
        else -> 0xFFDCFCE7.toInt()
    }

    private fun bubbleInk(key: String): Int = when (key) {
        "wifi" -> 0xFF0369A1.toInt()
        "sound" -> 0xFF4338CA.toInt()
        "brightness" -> 0xFFB45309.toInt()
        "night" -> 0xFF7E22CE.toInt()
        "bluetooth" -> 0xFF1D4ED8.toInt()
        else -> 0xFF15803D.toInt()
    }

    /**
     * Bubbles are spread evenly over their row(s), matching the equal-weight hotspots of
     * `widget_bubbles.xml` / `widget_bubbles_grid.xml` (one tap target per bubble).
     */
    fun drawControlBubbles(canvas: Canvas, w: Int, h: Int, density: Float, spec: ControlBubbleSpec) {
        val keys = ExtraWidgetMath.bubbles(spec.toggles)
        val tint = ColorHexParser.parse(spec.bubbleTintHex, 0xFFE0F2FE.toInt())
        val darkTint = isDark(tint)
        val grid = bubblesUseGrid(w, h, keys.size)
        val rows = if (grid) listOf(keys.take(2), keys.drop(2)) else listOf(keys)
        val rowH = h.toFloat() / rows.size
        val maxCols = rows.maxOf { it.size }
        val r = min(w.toFloat() / maxCols * 0.34f, rowH * (if (grid) 0.36f else 0.32f))
        rows.forEachIndexed { rowIdx, row ->
            val slotW = w.toFloat() / row.size
            row.forEachIndexed { i, key ->
                val cx = slotW * (i + 0.5f)
                val cy = rowH * (rowIdx + 0.5f) + (if (!grid && i % 2 == 1) r * 0.08f else 0f)
                val base = if (darkTint) blend(tint, bubbleColor(key), 0.35f) else blend(bubbleColor(key), tint, 0.25f)
                val ink = if (isDark(base)) blend(base, Color.WHITE, 0.85f) else bubbleInk(key)
                canvas.drawCircle(cx, cy, r, softShadow(fill(base), density, 4f, 0x26))
                canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = (r * 0.09f).coerceAtLeast(1.5f * density)
                })
                val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; style = Paint.Style.STROKE; strokeWidth = (r * 0.12f).coerceAtLeast(1.5f * density)
                    strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                }
                drawBubbleGlyph(canvas, key, cx, cy, r * 0.5f, glyph, fill(ink), base)
                drawShine(canvas, cx, cy, r)
            }
        }
    }

    private fun drawBubbleGlyph(canvas: Canvas, key: String, cx: Float, cy: Float, s: Float, stroke: Paint, solid: Paint, bg: Int) {
        when (key) {
            "wifi" -> {
                for (k in 1..3) {
                    val rr = s * (0.35f + 0.33f * k)
                    canvas.drawArc(RectF(cx - rr, cy + s * 0.6f - rr, cx + rr, cy + s * 0.6f + rr), 225f, 90f, false, stroke)
                }
                canvas.drawCircle(cx, cy + s * 0.6f, s * 0.14f, solid)
            }
            "bluetooth" -> {
                val p = Path().apply {
                    moveTo(cx - s * 0.5f, cy - s * 0.45f)
                    lineTo(cx + s * 0.45f, cy + s * 0.4f)
                    lineTo(cx, cy + s * 0.9f)
                    lineTo(cx, cy - s * 0.9f)
                    lineTo(cx + s * 0.45f, cy - s * 0.4f)
                    lineTo(cx - s * 0.5f, cy + s * 0.45f)
                }
                canvas.drawPath(p, stroke)
            }
            "sound" -> { // headphones
                canvas.drawArc(RectF(cx - s * 0.8f, cy - s * 0.85f, cx + s * 0.8f, cy + s * 0.75f), 180f, 180f, false, stroke)
                canvas.drawRoundRect(RectF(cx - s * 0.95f, cy, cx - s * 0.5f, cy + s * 0.8f), s * 0.2f, s * 0.2f, solid)
                canvas.drawRoundRect(RectF(cx + s * 0.5f, cy, cx + s * 0.95f, cy + s * 0.8f), s * 0.2f, s * 0.2f, solid)
            }
            "brightness" -> {
                canvas.drawCircle(cx, cy, s * 0.42f, solid)
                for (k in 0 until 8) {
                    val a = Math.toRadians(k * 45.0)
                    val c = cos(a).toFloat(); val sn = sin(a).toFloat()
                    canvas.drawLine(cx + c * s * 0.68f, cy + sn * s * 0.68f, cx + c * s * 0.9f, cy + sn * s * 0.9f, stroke)
                }
            }
            "night" -> {
                canvas.drawCircle(cx, cy, s * 0.8f, solid)
                canvas.drawCircle(cx + s * 0.38f, cy - s * 0.3f, s * 0.68f, fill(bg))
                drawSparkle(canvas, cx + s * 0.62f, cy + s * 0.45f, s * 0.22f, solid.color)
            }
            else -> { // internet: globe
                canvas.drawCircle(cx, cy, s * 0.85f, stroke)
                canvas.drawOval(RectF(cx - s * 0.38f, cy - s * 0.85f, cx + s * 0.38f, cy + s * 0.85f), stroke)
                canvas.drawLine(cx - s * 0.85f, cy, cx + s * 0.85f, cy, stroke)
            }
        }
    }
}
