package com.personal.padcraft.domain.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.personal.padcraft.data.model.AnalogClockSpec
import com.personal.padcraft.data.storage.ColorHexParser
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates square dial, hour-hand, and minute-hand Bitmaps for `AnalogClock` (API 31+).
 * Hands are centered at `(size/2, size/2)` pointing straight up to 12 o'clock (`0°`).
 */
object AnalogClockIconFactory {

    fun createDialBitmap(spec: AnalogClockSpec, sizePx: Int = 512): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = sizePx * 0.44f

        val dialColor = ColorHexParser.parse(spec.dialColorHex, 0xFFFFFBF4.toInt())
        val accentColor = ColorHexParser.parse(spec.accentColorHex, 0xFFF48FB1.toInt())
        val tickColor = ColorHexParser.parse(spec.handColorHex, 0xFF3B4D6B.toInt())

        // Outer floral petals
        val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        val petalCount = if (spec.dialStyle == "leaf") 8 else 12
        for (i in 0 until petalCount) {
            val angle = (2.0 * Math.PI * i / petalCount)
            val px = cx + (radius * 0.82f * cos(angle)).toFloat()
            val py = cy + (radius * 0.82f * sin(angle)).toFloat()
            canvas.drawCircle(px, py, radius * 0.24f, petalPaint)
        }

        // Inner cream/pastel face
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dialColor }
        canvas.drawCircle(cx, cy, radius * 0.78f, facePaint)

        // Subtle hour markers
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tickColor
            alpha = 180
        }
        for (i in 0 until 12) {
            val angle = (2.0 * Math.PI * i / 12.0) - Math.PI / 2.0
            val tx = cx + (radius * 0.64f * cos(angle)).toFloat()
            val ty = cy + (radius * 0.64f * sin(angle)).toFloat()
            val dotR = if (i % 3 == 0) sizePx * 0.016f else sizePx * 0.009f
            canvas.drawCircle(tx, ty, dotR, tickPaint)
        }

        return bmp
    }

    fun createHourHandBitmap(spec: AnalogClockSpec, sizePx: Int = 512): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val handColor = ColorHexParser.parse(spec.handColorHex, 0xFF3B4D6B.toInt())
        val accentColor = ColorHexParser.parse(spec.accentColorHex, 0xFFF48FB1.toInt())

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = handColor }
        val w = sizePx * 0.028f
        val len = sizePx * 0.24f
        canvas.drawRoundRect(
            RectF(cx - w / 2f, cy - len, cx + w / 2f, cy + sizePx * 0.04f),
            w / 2f,
            w / 2f,
            paint
        )
        // Center bud
        paint.color = accentColor
        canvas.drawCircle(cx, cy, sizePx * 0.032f, paint)
        return bmp
    }

    fun createMinuteHandBitmap(spec: AnalogClockSpec, sizePx: Int = 512): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val handColor = ColorHexParser.parse(spec.handColorHex, 0xFF3B4D6B.toInt())

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = handColor }
        val w = sizePx * 0.018f
        val len = sizePx * 0.34f
        canvas.drawRoundRect(
            RectF(cx - w / 2f, cy - len, cx + w / 2f, cy + sizePx * 0.05f),
            w / 2f,
            w / 2f,
            paint
        )
        // Small botanical leaf tip
        val leafPath = Path().apply {
            moveTo(cx, cy - len - sizePx * 0.025f)
            quadTo(cx + sizePx * 0.022f, cy - len + sizePx * 0.015f, cx, cy - len + sizePx * 0.035f)
            quadTo(cx - sizePx * 0.022f, cy - len + sizePx * 0.015f, cx, cy - len - sizePx * 0.025f)
            close()
        }
        canvas.drawPath(leafPath, paint)
        return bmp
    }
}
