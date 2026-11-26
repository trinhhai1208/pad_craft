package com.personal.padcraft.domain.renderer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.ContextCompat
import com.personal.padcraft.data.model.DecorPattern
import com.personal.padcraft.data.storage.AssetRef
import com.personal.padcraft.data.storage.ColorHexParser
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Draws pastel sky gradients, vector-like Canvas/Path botanical decorations,
 * builtin/media stickers, and inset sticker borders aligned with `clipToOutline`.
 */
object BotanicalDecorationDrawer {

    /** Allow-list of `builtin:` drawable names (see [BuiltinAssets]). */
    val ALLOWED_BUILTIN_STICKERS: Set<String> get() = BuiltinAssets.ALL

    fun drawSkyGradient(
        canvas: Canvas,
        width: Int,
        height: Int,
        startHex: String,
        endHex: String?
    ) {
        val startColor = ColorHexParser.parse(startHex, 0xFFBCE3FA.toInt())
        val endColor = ColorHexParser.parseOrNull(endHex) ?: startColor
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (startColor == endColor) {
            paint.color = startColor
        } else {
            paint.shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                startColor,
                endColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    fun drawDecorPattern(
        canvas: Canvas,
        width: Int,
        height: Int,
        pattern: DecorPattern,
        accentHex: String = "#FFFFFFFF"
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        when (pattern) {
            DecorPattern.NONE -> Unit
            DecorPattern.CLOUDS_AND_SPARKLES -> {
                val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xAAFFFFFF.toInt()
                }
                drawFluffyCloud(canvas, w * 0.18f, h * 0.24f, min(w, h) * 0.22f, cloudPaint)
                drawFluffyCloud(canvas, w * 0.82f, h * 0.78f, min(w, h) * 0.25f, cloudPaint)
                val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xCCFFEAA7.toInt()
                }
                drawFourPointStar(canvas, w * 0.84f, h * 0.22f, min(w, h) * 0.06f, starPaint)
                drawFourPointStar(canvas, w * 0.14f, h * 0.76f, min(w, h) * 0.045f, starPaint)
            }
            DecorPattern.MEADOW_HILLS -> {
                val backHill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x77A8E6A3
                }
                val frontHill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xAA8CE08F.toInt()
                }
                val p1 = Path().apply {
                    moveTo(0f, h * 0.78f)
                    quadTo(w * 0.35f, h * 0.60f, w * 0.72f, h * 0.80f)
                    quadTo(w * 0.88f, h * 0.88f, w, h * 0.74f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                val p2 = Path().apply {
                    moveTo(0f, h * 0.86f)
                    quadTo(w * 0.50f, h * 0.72f, w, h * 0.88f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                canvas.drawPath(p1, backHill)
                canvas.drawPath(p2, frontHill)
            }
            DecorPattern.LEAF_CORNERS -> {
                val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x997BC96F.toInt()
                }
                val r = min(w, h) * 0.14f
                drawLeaf(canvas, r * 0.9f, r * 0.9f, r, -30f, leafPaint)
                drawLeaf(canvas, w - r * 0.9f, h - r * 0.9f, r, 150f, leafPaint)
            }
            DecorPattern.MOON_AND_STARS -> {
                val starColor = ColorHexParser.parse(accentHex, 0xFFFFEAA7.toInt())
                val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = starColor
                }
                val r = min(w, h) * 0.055f
                drawCrescentMoon(canvas, w * 0.84f, h * 0.24f, min(w, h) * 0.13f, starColor)
                drawFourPointStar(canvas, w * 0.66f, h * 0.18f, r * 0.9f, starPaint)
                drawFourPointStar(canvas, w * 0.72f, h * 0.38f, r * 0.7f, starPaint)
                drawFourPointStar(canvas, w * 0.18f, h * 0.25f, r * 0.8f, starPaint)
                drawFourPointStar(canvas, w * 0.24f, h * 0.78f, r * 0.65f, starPaint)
            }
        }
    }

    fun drawSticker(
        context: Context,
        canvas: Canvas,
        stickerRef: String?,
        bounds: RectF
    ) {
        if (stickerRef.isNullOrBlank()) return
        if (AssetRef.isBuiltin(stickerRef)) {
            val name = BuiltinAssets.resolve(AssetRef.builtinName(stickerRef)) ?: return
            val resId = context.resources.getIdentifier(name, "drawable", context.packageName)
            if (resId == 0) return
            val drawable = ContextCompat.getDrawable(context, resId) ?: return
            // Hand-drawn WebP stickers are not square: fit inside bounds keeping aspect ratio.
            val iw = drawable.intrinsicWidth
            val ih = drawable.intrinsicHeight
            val target = if (iw > 0 && ih > 0) fitInside(bounds, iw.toFloat() / ih) else bounds
            drawable.setBounds(
                target.left.roundToInt(),
                target.top.roundToInt(),
                target.right.roundToInt(),
                target.bottom.roundToInt()
            )
            drawable.isFilterBitmap = true
            drawable.draw(canvas)
        } else if (AssetRef.isMedia(stickerRef)) {
            val file = AssetRef.toMediaFile(context.filesDir, stickerRef) ?: return
            if (!file.exists()) return
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
            try {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val srcRatio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                val dstRatio = bounds.width() / bounds.height().coerceAtLeast(1f)
                val drawRect = if (srcRatio > dstRatio) {
                    val h = bounds.width() / srcRatio
                    val top = bounds.centerY() - h / 2f
                    RectF(bounds.left, top, bounds.right, top + h)
                } else {
                    val w = bounds.height() * srcRatio
                    val left = bounds.centerX() - w / 2f
                    RectF(left, bounds.top, left + w, bounds.bottom)
                }
                canvas.drawBitmap(bmp, null, drawRect, paint)
            } finally {
                bmp.recycle()
            }
        }
    }

    private fun fitInside(bounds: RectF, srcRatio: Float): RectF {
        val dstRatio = bounds.width() / bounds.height().coerceAtLeast(1f)
        return if (srcRatio > dstRatio) {
            val h = bounds.width() / srcRatio
            val top = bounds.centerY() - h / 2f
            RectF(bounds.left, top, bounds.right, top + h)
        } else {
            val w = bounds.height() * srcRatio
            val left = bounds.centerX() - w / 2f
            RectF(left, bounds.top, left + w, bounds.bottom)
        }
    }

    /**
     * Draws an inset sticker border whose radius matches `outlineRadiusPx - strokePx / 2`
     * so `clipToOutline` never clips half of the rounded border.
     */
    fun drawInsetBorder(
        canvas: Canvas,
        width: Int,
        height: Int,
        borderHex: String,
        strokePx: Float,
        outlineRadiusPx: Float
    ) {
        if (strokePx <= 0f) return
        val color = ColorHexParser.parseOrNull(borderHex) ?: return
        if ((color ushr 24) == 0) return
        val half = strokePx / 2f
        val rect = RectF(half, half, width - half, height - half)
        val radius = (outlineRadiusPx - half).coerceAtLeast(0f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            this.color = color
        }
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private fun drawFluffyCloud(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        canvas.drawCircle(cx - r * 0.55f, cy + r * 0.1f, r * 0.45f, paint)
        canvas.drawCircle(cx, cy - r * 0.1f, r * 0.58f, paint)
        canvas.drawCircle(cx + r * 0.58f, cy + r * 0.1f, r * 0.44f, paint)
        canvas.drawRoundRect(
            RectF(cx - r * 0.95f, cy, cx + r * 0.95f, cy + r * 0.55f),
            r * 0.25f,
            r * 0.25f,
            paint
        )
    }

    /** Crescent moon = a full disc minus an offset disc (Path.Op.DIFFERENCE), so it works on any background. */
    private fun drawCrescentMoon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val outer = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val cut = Path().apply { addCircle(cx + r * 0.45f, cy - r * 0.25f, r * 0.85f, Path.Direction.CW) }
        outer.op(cut, Path.Op.DIFFERENCE)
        canvas.drawPath(outer, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val inner = r * 0.28f
        val path = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx + inner, cy - inner, cx + r, cy)
            quadTo(cx + inner, cy + inner, cx, cy + r)
            quadTo(cx - inner, cy + inner, cx - r, cy)
            quadTo(cx - inner, cy - inner, cx, cy - r)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun drawLeaf(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        angleDeg: Float,
        paint: Paint
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)
        val path = Path().apply {
            moveTo(0f, -size)
            quadTo(size * 0.7f, 0f, 0f, size)
            quadTo(-size * 0.7f, 0f, 0f, -size)
            close()
        }
        canvas.drawPath(path, paint)
        canvas.restore()
    }
}
