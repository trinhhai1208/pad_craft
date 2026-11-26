package com.personal.padcraft.domain.renderer

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.view.WindowManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Renders wallpapers into a `longSide x longSide` master square so Android / HyperOS
 * `WallpaperCropper` and `ImageWallpaper` never distort or double-crop the image, while placing
 * 100% of the target artwork inside the real Landscape (`longSide x shortSide`), Portrait
 * (`shortSide x longSide`), or Dual-Orientation Square viewport with seamless edge extension.
 */
object WallpaperCropEngine {

    const val MIN_ZOOM = 0.80f
    const val MAX_ZOOM = 2.50f

    enum class Target {
        HOME,
        LOCK,
        BOTH
    }

    enum class WallpaperFrameMode {
        LANDSCAPE,
        PORTRAIT,
        DUAL_SQUARE
    }

    enum class WallpaperFitMode {
        /** Fits 100% of the source image inside the active screen viewport (zero detail cropped). */
        FIT_FULL,

        /** Fills the active screen viewport edge-to-edge. */
        COVER
    }

    data class ScreenDims(
        val longSidePx: Int,
        val shortSidePx: Int
    ) {
        val shortRatio: Float
            get() = (shortSidePx.toFloat() / longSidePx.coerceAtLeast(1)).coerceIn(0.45f, 1f)
    }

    data class WallpaperPlacement(
        val vpLeft: Float,
        val vpTop: Float,
        val vpWidth: Float,
        val vpHeight: Float,
        val drawLeft: Float,
        val drawTop: Float,
        val drawWidth: Float,
        val drawHeight: Float,
        val maxShiftX: Float,
        val maxShiftY: Float
    ) {
        val coversWholeSquare: Boolean
            get() = drawLeft <= 0.5f &&
                drawTop <= 0.5f &&
                (drawLeft + drawWidth) >= max(vpLeft * 2f + vpWidth, vpTop * 2f + vpHeight) - 0.5f &&
                (drawTop + drawHeight) >= max(vpLeft * 2f + vpWidth, vpTop * 2f + vpHeight) - 0.5f
    }

    fun realScreenDims(context: Context): ScreenDims {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val bounds = wm.currentWindowMetrics.bounds
        val w = bounds.width().coerceAtLeast(1)
        val h = bounds.height().coerceAtLeast(1)
        val longSide = max(w, h).coerceIn(1080, 4096)
        val rawShort = min(w, h)
        val shortSide = ((rawShort.toFloat() / max(w, h)) * longSide).toInt().coerceIn(675, longSide)
        return ScreenDims(longSidePx = longSide, shortSidePx = shortSide)
    }

    fun realMaxScreenSidePx(context: Context): Int = realScreenDims(context).longSidePx

    /**
     * Pure geometric placement calculator (100% unit-testable on the JVM without Android mocks).
     *
     * Inside a `sidePx x sidePx` master square:
     * - [WallpaperFrameMode.LANDSCAPE] targets the central `sidePx x (sidePx * shortRatio)` band
     *   (the exact visible region on a Landscape tablet screen).
     * - [WallpaperFrameMode.PORTRAIT] targets the central `(sidePx * shortRatio) x sidePx` band
     *   (the exact visible region on a Portrait tablet screen).
     * - [WallpaperFrameMode.DUAL_SQUARE] targets the entire `sidePx x sidePx` square.
     */
    fun computePlacement(
        srcW: Int,
        srcH: Int,
        sidePx: Float,
        frameMode: WallpaperFrameMode,
        fitMode: WallpaperFitMode,
        shortRatio: Float,
        zoom: Float,
        offsetXFraction: Float,
        offsetYFraction: Float
    ): WallpaperPlacement {
        val safeW = srcW.coerceAtLeast(1).toFloat()
        val safeH = srcH.coerceAtLeast(1).toFloat()
        val ratio = shortRatio.coerceIn(0.45f, 1f)

        val vpW: Float
        val vpH: Float
        when (frameMode) {
            WallpaperFrameMode.LANDSCAPE -> {
                vpW = sidePx
                vpH = sidePx * ratio
            }
            WallpaperFrameMode.PORTRAIT -> {
                vpW = sidePx * ratio
                vpH = sidePx
            }
            WallpaperFrameMode.DUAL_SQUARE -> {
                vpW = sidePx
                vpH = sidePx
            }
        }
        val vpLeft = (sidePx - vpW) / 2f
        val vpTop = (sidePx - vpH) / 2f

        val baseScale = when (fitMode) {
            WallpaperFitMode.FIT_FULL -> min(vpW / safeW, vpH / safeH)
            WallpaperFitMode.COVER -> max(vpW / safeW, vpH / safeH)
        }
        val clampedZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val finalScale = baseScale * clampedZoom
        val drawW = safeW * finalScale
        val drawH = safeH * finalScale

        val maxShiftX = abs(drawW - vpW) / 2f
        val maxShiftY = abs(drawH - vpH) / 2f

        val vpCenterX = vpLeft + vpW / 2f
        val vpCenterY = vpTop + vpH / 2f
        val drawLeft = vpCenterX - drawW / 2f + offsetXFraction.coerceIn(-1f, 1f) * maxShiftX
        val drawTop = vpCenterY - drawH / 2f + offsetYFraction.coerceIn(-1f, 1f) * maxShiftY

        return WallpaperPlacement(
            vpLeft = vpLeft,
            vpTop = vpTop,
            vpWidth = vpW,
            vpHeight = vpH,
            drawLeft = drawLeft,
            drawTop = drawTop,
            drawWidth = drawW,
            drawHeight = drawH,
            maxShiftX = maxShiftX,
            maxShiftY = maxShiftY
        )
    }

    /**
     * Decodes [uri] into a mutable-safe software Bitmap whose shorter side is at most [maxShortSide].
     * `ALLOCATOR_SOFTWARE` is required: the default allocator returns `Config.HARDWARE`
     * bitmaps that crash when drawn onto a software [Canvas].
     */
    fun decodeSoftwareBitmap(context: Context, uri: Uri, maxShortSide: Int): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width.coerceAtLeast(1)
            val h = info.size.height.coerceAtLeast(1)
            val scale = maxShortSide.toFloat() / min(w, h)
            if (scale < 1f) {
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            }
        }
    }

    /**
     * Draws [src] into a `sidePx x sidePx` master square according to [frameMode] and [fitMode],
     * filling any surrounding margin with a seamless soft edge-clamped backdrop (sky/meadow/photo edges)
     * so neither orientation ever shows black bars or hard seams. Does not recycle [src].
     */
    fun cropSquare(
        src: Bitmap,
        sidePx: Int,
        zoom: Float,
        offsetXFraction: Float,
        offsetYFraction: Float,
        frameMode: WallpaperFrameMode = WallpaperFrameMode.DUAL_SQUARE,
        fitMode: WallpaperFitMode = WallpaperFitMode.COVER,
        shortRatio: Float = 10f / 16f
    ): Bitmap {
        val out = Bitmap.createBitmap(sidePx, sidePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val p = computePlacement(
            srcW = src.width,
            srcH = src.height,
            sidePx = sidePx.toFloat(),
            frameMode = frameMode,
            fitMode = fitMode,
            shortRatio = shortRatio,
            zoom = zoom,
            offsetXFraction = offsetXFraction,
            offsetYFraction = offsetYFraction
        )
        val dstRect = RectF(p.drawLeft, p.drawTop, p.drawLeft + p.drawWidth, p.drawTop + p.drawHeight)

        val coversSquare = dstRect.left <= 0f &&
            dstRect.top <= 0f &&
            dstRect.right >= sidePx.toFloat() &&
            dstRect.bottom >= sidePx.toFloat()
        if (!coversSquare) {
            drawSeamlessBackdrop(canvas, src, sidePx, dstRect)
        }

        canvas.drawBitmap(
            src,
            null,
            dstRect,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        return out
    }

    /**
     * Slices out the exact WYSIWYG viewport shown on screen for [frameMode] from a rendered square
     * preview bitmap. Recycles [squareBmp] if a new sub-bitmap is allocated.
     */
    fun extractPreviewSlice(
        squareBmp: Bitmap,
        frameMode: WallpaperFrameMode,
        shortRatio: Float
    ): Bitmap {
        val s = squareBmp.width.coerceAtLeast(1)
        val ratio = shortRatio.coerceIn(0.45f, 1f)
        return when (frameMode) {
            WallpaperFrameMode.LANDSCAPE -> {
                val h = (s * ratio).toInt().coerceIn(1, s)
                if (h == s) return squareBmp
                val top = ((s - h) / 2).coerceAtLeast(0)
                Bitmap.createBitmap(squareBmp, 0, top, s, h).also {
                    if (it !== squareBmp) squareBmp.recycle()
                }
            }
            WallpaperFrameMode.PORTRAIT -> {
                val w = (s * ratio).toInt().coerceIn(1, s)
                if (w == s) return squareBmp
                val left = ((s - w) / 2).coerceAtLeast(0)
                Bitmap.createBitmap(squareBmp, left, 0, w, s).also {
                    if (it !== squareBmp) squareBmp.recycle()
                }
            }
            WallpaperFrameMode.DUAL_SQUARE -> squareBmp
        }
    }

    private fun drawSeamlessBackdrop(
        canvas: Canvas,
        src: Bitmap,
        sidePx: Int,
        dstRect: RectF
    ) {
        // Two-step bilinear down/up-sample averages fine details (petals, grass tips) into a smooth
        // gradient while preserving the exact sky-to-horizon-to-meadow color along every edge.
        val tinyW = (src.width / 32).coerceIn(8, 32)
        val tinyH = (src.height / 32).coerceIn(8, 32)
        val tiny = Bitmap.createScaledBitmap(src, tinyW, tinyH, true)
        val soft = Bitmap.createScaledBitmap(tiny, 96, 96, true).also {
            if (it !== tiny) tiny.recycle()
        }
        try {
            val shader = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val matrix = Matrix().apply {
                setRectToRect(
                    RectF(0f, 0f, soft.width.toFloat(), soft.height.toFloat()),
                    dstRect,
                    Matrix.ScaleToFit.FILL
                )
            }
            shader.setLocalMatrix(matrix)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.shader = shader
            }
            canvas.drawRect(0f, 0f, sidePx.toFloat(), sidePx.toFloat(), paint)
        } finally {
            soft.recycle()
        }
    }

    /**
     * How far (px, per side) a cover-scaled photo overflows a `sidePx` square on each axis.
     * Kept for full backward compatibility with square cover calculations.
     */
    fun panSlackPx(srcW: Int, srcH: Int, sidePx: Int, zoom: Float): Pair<Float, Float> {
        val w = srcW.coerceAtLeast(1).toFloat()
        val h = srcH.coerceAtLeast(1).toFloat()
        val scale = max(sidePx / w, sidePx / h) * zoom.coerceIn(1f, 3f)
        return ((w * scale - sidePx) / 2f).coerceAtLeast(0f) to ((h * scale - sidePx) / 2f).coerceAtLeast(0f)
    }

    /**
     * Full-resolution square for applying as wallpaper (side = real longest screen side).
     */
    fun buildCroppedSquareFromUri(
        context: Context,
        uri: Uri,
        zoom: Float,
        offsetXFraction: Float,
        offsetYFraction: Float,
        frameMode: WallpaperFrameMode = WallpaperFrameMode.LANDSCAPE,
        fitMode: WallpaperFitMode = WallpaperFitMode.FIT_FULL,
        targetDims: ScreenDims = realScreenDims(context)
    ): Bitmap {
        val src = decodeSoftwareBitmap(context, uri, targetDims.longSidePx)
        try {
            return cropSquare(
                src = src,
                sidePx = targetDims.longSidePx,
                zoom = zoom,
                offsetXFraction = offsetXFraction,
                offsetYFraction = offsetYFraction,
                frameMode = frameMode,
                fitMode = fitMode,
                shortRatio = targetDims.shortRatio
            )
        } finally {
            src.recycle()
        }
    }

    fun applySquareWallpaper(
        context: Context,
        squareBitmap: Bitmap,
        target: Target
    ) {
        val tempFile = File(context.cacheDir, "padcraft_wallpaper_tmp.jpg")
        FileOutputStream(tempFile).use { fos ->
            squareBitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        val wm = WallpaperManager.getInstance(context)
        val flags = when (target) {
            Target.HOME -> WallpaperManager.FLAG_SYSTEM
            Target.LOCK -> WallpaperManager.FLAG_LOCK
            Target.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }
        FileInputStream(tempFile).use { fis ->
            wm.setStream(fis, null, true, flags)
        }
        tempFile.delete()
    }
}
