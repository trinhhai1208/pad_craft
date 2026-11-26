package com.personal.padcraft.domain.renderer

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import com.personal.padcraft.R
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.IconStyle
import com.personal.padcraft.data.storage.AssetRef
import com.personal.padcraft.data.storage.ColorHexParser
import com.personal.padcraft.system.widget.RenderCacheProvider
import java.io.FileOutputStream
import java.util.UUID

/**
 * Renders 256x256px ARGB_8888 Icon 1x1 Bitmaps for `DIE_CUT_STICKER` (transparent)
 * and `AUTO_FRAME` (pastel squircle + inset white border + corner badge).
 */
object IconBitmapRenderer {

    private const val ICON_PX = 256

    fun renderIconBitmap(context: Context, config: CustomIconConfig): Bitmap {
        val bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val density = context.resources.displayMetrics.density

        if (config.style == IconStyle.AUTO_FRAME) {
            val bgColor = ColorHexParser.parse(config.bgColorHex, 0xFFFFE5EC.toInt())
            val radiusPx = (config.cornerRadiusDp * (ICON_PX / 64f)).coerceIn(16f, ICON_PX / 2f)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
            canvas.drawRoundRect(
                RectF(0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat()),
                radiusPx,
                radiusPx,
                bgPaint
            )

            // Draw inner image or fallback app icon/initial
            val pad = ICON_PX * 0.20f
            val innerRect = RectF(pad, pad, ICON_PX - pad, ICON_PX - pad)
            if (!config.imageRef.isNullOrBlank()) {
                BotanicalDecorationDrawer.drawSticker(context, canvas, config.imageRef, innerRect)
            } else {
                drawAppIconOrInitial(context, canvas, config, innerRect)
            }

            // Inset white sticker border
            val strokePx = (2f * density).coerceIn(4f, 10f)
            BotanicalDecorationDrawer.drawInsetBorder(
                canvas,
                ICON_PX,
                ICON_PX,
                config.borderColorHex,
                strokePx,
                radiusPx
            )

            // Optional corner badge
            if (!config.cornerBadgeRef.isNullOrBlank()) {
                val badgeSize = ICON_PX * 0.28f
                val badgeRect = RectF(
                    ICON_PX - badgeSize - 8f,
                    8f,
                    ICON_PX - 8f,
                    8f + badgeSize
                )
                BotanicalDecorationDrawer.drawSticker(context, canvas, config.cornerBadgeRef, badgeRect)
            }
        } else {
            // DIE_CUT_STICKER: transparent background, sticker only
            val pad = ICON_PX * 0.06f
            val rect = RectF(pad, pad, ICON_PX - pad, ICON_PX - pad)
            if (!config.imageRef.isNullOrBlank()) {
                BotanicalDecorationDrawer.drawSticker(context, canvas, config.imageRef, rect)
            } else {
                drawAppIconOrInitial(context, canvas, config, rect)
            }
        }

        // Target app uninstalled -> dim the icon (tapping it opens PadCraft Studio instead).
        if (!isTargetInstalled(context, config)) {
            val dimmed = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
            Canvas(dimmed).drawBitmap(bmp, 0f, 0f, Paint().apply { alpha = 100 })
            bmp.recycle()
            return dimmed
        }
        return bmp
    }

    fun isTargetInstalled(context: Context, config: CustomIconConfig): Boolean =
        runCatching {
            context.packageManager.getApplicationInfo(config.targetPackage, 0)
            true
        }.getOrDefault(false)

    fun buildIconRemoteViews(
        context: Context,
        appWidgetId: Int,
        config: CustomIconConfig,
        launchPendingIntent: android.app.PendingIntent
    ): RemoteViews {
        val bmp = renderIconBitmap(context, config)
        val version = System.currentTimeMillis()
        val uri: Uri = try {
            val token = UUID.randomUUID().toString().replace("-", "").take(16)
            val file = RenderCacheProvider.fileFor(context, appWidgetId, "icon", version, token)
            FileOutputStream(file).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            RenderCacheProvider.pruneOldVersions(context, appWidgetId, "icon", keepLatest = 2)
            RenderCacheProvider.uriFor(context, appWidgetId, "icon", version, token)
        } finally {
            bmp.recycle()
        }

        val layoutId = if (config.style == IconStyle.DIE_CUT_STICKER) {
            R.layout.widget_icon_1x1_sticker
        } else {
            R.layout.widget_icon_1x1
        }
        return RemoteViews(context.packageName, layoutId).apply {
            setImageViewUri(R.id.icon_image, uri)
            setOnClickPendingIntent(R.id.icon_root, launchPendingIntent)
            if (config.showLabel) {
                setViewVisibility(R.id.icon_label, View.VISIBLE)
                setTextViewText(R.id.icon_label, config.displayLabel)
                setTextColor(R.id.icon_label, ColorHexParser.parse(config.labelColorHex, 0xFF3B4D6B.toInt()))
            } else {
                setViewVisibility(R.id.icon_label, View.GONE)
            }
        }
    }

    private fun drawAppIconOrInitial(
        context: Context,
        canvas: Canvas,
        config: CustomIconConfig,
        bounds: RectF
    ) {
        val pm = context.packageManager
        val drawable = runCatching {
            if (!config.targetActivity.isNullOrBlank()) {
                pm.getActivityIcon(android.content.ComponentName(config.targetPackage, config.targetActivity))
            } else {
                pm.getApplicationIcon(config.targetPackage)
            }
        }.getOrNull()

        if (drawable != null) {
            val bmp = drawable.toBitmap(
                width = bounds.width().toInt().coerceAtLeast(32),
                height = bounds.height().toInt().coerceAtLeast(32)
            )
            try {
                canvas.drawBitmap(bmp, null, bounds, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            } finally {
                bmp.recycle()
            }
        } else {
            val initial = config.displayLabel.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorHexParser.parse(config.labelColorHex, 0xFF3B4D6B.toInt())
                textSize = bounds.height() * 0.65f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val y = bounds.centerY() - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(initial, bounds.centerX(), y, paint)
        }
    }
}
