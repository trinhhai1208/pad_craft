package com.personal.padcraft.domain.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.personal.padcraft.data.model.DecorPattern

/**
 * Generates a 0-KB-APK procedural pastel sky + clouds + meadow hills wallpaper
 * synchronized with the user's chosen Mood palette.
 */
object ProceduralWallpaperGenerator {

    fun generateSquareWallpaper(
        sizePx: Int,
        mood: ThemeMoodPreset
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        BotanicalDecorationDrawer.drawSkyGradient(
            canvas = canvas,
            width = sizePx,
            height = sizePx,
            startHex = mood.bgStartHex,
            endHex = mood.bgEndHex
        )

        val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAAFFFFFF.toInt() }
        drawSoftCloud(canvas, sizePx * 0.25f, sizePx * 0.28f, sizePx * 0.14f, cloudPaint)
        drawSoftCloud(canvas, sizePx * 0.72f, sizePx * 0.22f, sizePx * 0.12f, cloudPaint)
        drawSoftCloud(canvas, sizePx * 0.50f, sizePx * 0.42f, sizePx * 0.10f, cloudPaint)

        BotanicalDecorationDrawer.drawDecorPattern(
            canvas = canvas,
            width = sizePx,
            height = sizePx,
            pattern = if (mood.id == "dreamy_night") DecorPattern.MOON_AND_STARS else DecorPattern.MEADOW_HILLS,
            accentHex = mood.accentHex
        )

        // Subtle meadow foreground
        val hillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (mood.id == "dreamy_night") 0x66243B28 else 0x888CE08F.toInt()
        }
        val path = Path().apply {
            moveTo(0f, sizePx * 0.84f)
            quadTo(sizePx * 0.5f, sizePx * 0.76f, sizePx.toFloat(), sizePx * 0.86f)
            lineTo(sizePx.toFloat(), sizePx.toFloat())
            lineTo(0f, sizePx.toFloat())
            close()
        }
        canvas.drawPath(path, hillPaint)
        return bmp
    }

    private fun drawSoftCloud(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        canvas.drawCircle(cx - r * 0.55f, cy + r * 0.1f, r * 0.45f, paint)
        canvas.drawCircle(cx, cy - r * 0.1f, r * 0.58f, paint)
        canvas.drawCircle(cx + r * 0.55f, cy + r * 0.1f, r * 0.45f, paint)
        canvas.drawRoundRect(
            RectF(cx - r * 0.95f, cy, cx + r * 0.95f, cy + r * 0.52f),
            r * 0.25f,
            r * 0.25f,
            paint
        )
    }
}
