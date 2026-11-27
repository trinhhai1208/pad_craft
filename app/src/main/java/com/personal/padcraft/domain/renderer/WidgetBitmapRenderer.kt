package com.personal.padcraft.domain.renderer

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.personal.padcraft.R
import com.personal.padcraft.data.model.AnalogClockSpec
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.ControlBubbleSpec
import com.personal.padcraft.data.model.CountdownSpec
import com.personal.padcraft.data.model.HabitCheckSpec
import com.personal.padcraft.data.model.MusicMoodSpec
import com.personal.padcraft.data.model.PolaroidPhotoSpec
import com.personal.padcraft.data.model.WeekScheduleSpec
import com.personal.padcraft.data.model.DigitalClockSpec
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.model.WeatherEntry
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.model.WidgetSpec
import com.personal.padcraft.data.storage.AssetRef
import com.personal.padcraft.data.storage.ColorHexParser
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import com.personal.padcraft.system.widget.RenderCacheProvider
import com.personal.padcraft.ui.WidgetConfigActivity
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders Widget backgrounds, Canvas-based widgets (Quote, Weather, Calendar/Battery),
 * AnalogClock icons, and Dual-Orientation `RemoteViews` using Content URIs only.
 */
object WidgetBitmapRenderer {

    private val typefaceCache = ConcurrentHashMap<String, Typeface>()
    private val VI = Locale("vi", "VN")

    private data class AnalogUris(val dial: Uri, val hour: Uri, val minute: Uri)

    fun buildDualRemoteViews(
        context: Context,
        config: WidgetConfig,
        placed: PlacedWidget,
        weatherEntry: WeatherEntry? = null
    ): RemoteViews {
        val density = context.resources.displayMetrics.density
        val maxSide = maxScreenSidePx(context)
        val landW = WidgetSizeResolver.dpToPx(
            placed.landWidthDp.takeIf { it > 0 } ?: WidgetSizeResolver.DEFAULT_LAND_W_DP,
            density,
            maxSide
        )
        val landH = WidgetSizeResolver.dpToPx(
            placed.landHeightDp.takeIf { it > 0 } ?: WidgetSizeResolver.DEFAULT_LAND_H_DP,
            density,
            maxSide
        )
        val portW = WidgetSizeResolver.dpToPx(
            placed.portWidthDp.takeIf { it > 0 } ?: WidgetSizeResolver.DEFAULT_PORT_W_DP,
            density,
            maxSide
        )
        val portH = WidgetSizeResolver.dpToPx(
            placed.portHeightDp.takeIf { it > 0 } ?: WidgetSizeResolver.DEFAULT_PORT_H_DP,
            density,
            maxSide
        )

        val version = System.currentTimeMillis()

        // The analog dial/hands do not depend on orientation: render them ONCE per update so
        // pruneOldVersions(keep = 2) still keeps the previous update's files for late Launcher reads.
        val analogUris = (config.spec as? AnalogClockSpec)?.let { spec ->
            val dialBmp = AnalogClockIconFactory.createDialBitmap(spec)
            val hourBmp = AnalogClockIconFactory.createHourHandBitmap(spec)
            val minBmp = AnalogClockIconFactory.createMinuteHandBitmap(spec)
            AnalogUris(
                dial = try { writeToCache(context, placed.appWidgetId, "dial", version, dialBmp) } finally { dialBmp.recycle() },
                hour = try { writeToCache(context, placed.appWidgetId, "hour", version, hourBmp) } finally { hourBmp.recycle() },
                minute = try { writeToCache(context, placed.appWidgetId, "minute", version, minBmp) } finally { minBmp.recycle() }
            )
        }

        val landViews = buildSingleOrientationViews(
            context, config, placed.appWidgetId, "land", version, landW, landH, density, weatherEntry, analogUris
        )
        val portViews = buildSingleOrientationViews(
            context, config, placed.appWidgetId, "port", version, portW, portH, density, weatherEntry, analogUris
        )
        return RemoteViews(landViews, portViews)
    }

    fun buildPlaceholderViews(context: Context, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_placeholder)
        views.setOnClickPendingIntent(R.id.widget_root, createReconfigurePendingIntent(context, appWidgetId))
        return views
    }

    fun renderPreviewBitmap(
        context: Context,
        config: WidgetConfig,
        widthPx: Int,
        heightPx: Int,
        weatherEntry: WeatherEntry? = null
    ): Bitmap {
        val w = widthPx.coerceAtLeast(64)
        val h = heightPx.coerceAtLeast(64)
        val density = context.resources.displayMetrics.density
        return renderWidgetBitmap(context, config, w, h, density, weatherEntry, includeNativeClockPreview = true)
    }

    /** Widgets whose content changes over time without any external trigger (battery level). */
    fun needsPeriodicRefresh(spec: WidgetSpec): Boolean =
        spec is CalendarBatterySpec &&
            (spec.mode == CalendarBatteryMode.BATTERY || spec.mode == CalendarBatteryMode.COMBINED)

    /** Widgets whose content changes when the date changes (redrawn by DayChangeReceiver at midnight). */
    fun needsDailyRefresh(spec: WidgetSpec): Boolean = when (spec) {
        is CalendarBatterySpec -> spec.mode == CalendarBatteryMode.CALENDAR || spec.mode == CalendarBatteryMode.COMBINED
        is CountdownSpec, is WeekScheduleSpec, is HabitCheckSpec -> true
        else -> false
    }

    private fun buildSingleOrientationViews(
        context: Context,
        config: WidgetConfig,
        appWidgetId: Int,
        slot: String,
        version: Long,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        weatherEntry: WeatherEntry?,
        analogUris: AnalogUris?
    ): RemoteViews {
        val bgBitmap = renderWidgetBitmap(
            context, config, widthPx, heightPx, density, weatherEntry, includeNativeClockPreview = false
        )
        val bgUri = try {
            writeToCache(context, appWidgetId, slot, version, bgBitmap)
        } finally {
            bgBitmap.recycle()
        }

        val clickPi = createReconfigurePendingIntent(context, appWidgetId)

        return when (val spec = config.spec) {
            is DigitalClockSpec -> {
                val font = BuiltinClockFonts.resolve(spec.builtInFontResName)
                RemoteViews(context.packageName, font.layoutRes).apply {
                    applyRoundedOutline(config, clickPi)
                    setImageViewUri(R.id.widget_bg, bgUri)
                    val textColor = ColorHexParser.parse(spec.textColorHex, 0xFF3B4D6B.toInt())
                    // Keep the TextClocks out of the sticker's column/row (same plan as the bitmap).
                    val insets = planFor(config, widthPx, heightPx, weatherEntry).contentInsets
                    val basePad = 12f * density
                    setViewPadding(
                        R.id.clock_content,
                        (basePad + insets.left).toInt(), (basePad + insets.top).toInt(),
                        (basePad + insets.right).toInt(), (basePad + insets.bottom).toInt()
                    )
                    val (clockSp, dateSp) = digitalClockSizes(spec, widthPx, heightPx, density, insets)
                    setTextColor(R.id.text_clock, textColor)
                    setTextViewTextSize(R.id.text_clock, TypedValue.COMPLEX_UNIT_DIP, clockSp)
                    val timeFormat = if (spec.use24Hour) "HH:mm" else "hh:mm a"
                    setCharSequence(R.id.text_clock, "setFormat24Hour", timeFormat)
                    setCharSequence(R.id.text_clock, "setFormat12Hour", timeFormat)
                    setViewVisibility(R.id.text_date, if (spec.showDate) View.VISIBLE else View.GONE)
                    setTextColor(R.id.text_date, textColor)
                    setTextViewTextSize(R.id.text_date, TypedValue.COMPLEX_UNIT_DIP, dateSp)
                    setCharSequence(R.id.text_date, "setFormat24Hour", "EEEE, dd/MM")
                    setCharSequence(R.id.text_date, "setFormat12Hour", "EEEE, dd/MM")
                }
            }

            is AnalogClockSpec -> {
                val uris = requireNotNull(analogUris)
                RemoteViews(context.packageName, R.layout.widget_clock_analog).apply {
                    applyRoundedOutline(config, clickPi)
                    setImageViewUri(R.id.widget_bg, bgUri)
                    setIcon(R.id.analog_clock, "setDial", Icon.createWithContentUri(uris.dial))
                    setIcon(R.id.analog_clock, "setHourHand", Icon.createWithContentUri(uris.hour))
                    setIcon(R.id.analog_clock, "setMinuteHand", Icon.createWithContentUri(uris.minute))
                }
            }

            is ControlBubbleSpec -> {
                val keys = ExtraWidgetMath.bubbles(spec.toggles)
                // Same 2 x 2 / single-row choice as ExtraWidgetDrawer, so hotspots sit on the bubbles.
                val layout = if (ExtraWidgetDrawer.bubblesUseGrid(widthPx, heightPx, keys.size)) {
                    R.layout.widget_bubbles_grid
                } else {
                    R.layout.widget_bubbles
                }
                RemoteViews(context.packageName, layout).apply {
                    applyRoundedOutline(config, clickPi)
                    setImageViewUri(R.id.widget_bg, bgUri)
                    BUBBLE_HOTSPOTS.forEachIndexed { i, viewId ->
                        val key = keys.getOrNull(i)
                        if (key == null) {
                            setViewVisibility(viewId, View.GONE)
                        } else {
                            setViewVisibility(viewId, View.VISIBLE)
                            setOnClickPendingIntent(viewId, createBubblePendingIntent(context, appWidgetId, i, key))
                        }
                    }
                }
            }

            else -> {
                RemoteViews(context.packageName, R.layout.widget_canvas).apply {
                    applyRoundedOutline(config, clickPi)
                    setImageViewUri(R.id.widget_bg, bgUri)
                    if (spec is HabitCheckSpec) {
                        // Same top-right corner hotspot, used as "+1" for the habit counter.
                        setViewVisibility(R.id.refresh_hotspot, View.VISIBLE)
                        setContentDescription(R.id.refresh_hotspot, context.getString(R.string.widget_habit_tick))
                        setOnClickPendingIntent(
                            R.id.refresh_hotspot,
                            createRefreshPendingIntent(context, appWidgetId, PadCraftWidgetProvider.ACTION_HABIT_TICK)
                        )
                    } else if (needsPeriodicRefresh(spec)) {
                        // Corner hotspot: tap to re-read BatteryManager immediately.
                        setViewVisibility(R.id.refresh_hotspot, View.VISIBLE)
                        setContentDescription(R.id.refresh_hotspot, context.getString(R.string.widget_refresh_battery))
                        setOnClickPendingIntent(R.id.refresh_hotspot, createRefreshPendingIntent(context, appWidgetId))
                    } else {
                        setViewVisibility(R.id.refresh_hotspot, View.GONE)
                    }
                }
            }
        }
    }

    /** Clock + date sizes (dp) for the content box left free by the sticker; RemoteViews and preview agree. */
    private fun digitalClockSizes(
        spec: DigitalClockSpec,
        w: Int,
        h: Int,
        density: Float,
        insets: WidgetLayoutPlanner.Box
    ): Pair<Float, Float> {
        val pad = 24f * density
        val availW = (w - insets.left - insets.right - pad).coerceAtLeast(1f) / density
        val availH = (h - insets.top - insets.bottom - pad).coerceAtLeast(1f) / density
        return WidgetLayoutPlanner.digitalClockSizesDp(availW, availH, spec.fontScale, spec.use24Hour, spec.showDate)
    }

    private fun layoutKind(spec: WidgetSpec): WidgetLayoutPlanner.Kind = when (spec) {
        is AnalogClockSpec -> WidgetLayoutPlanner.Kind.ANALOG
        is CalendarBatterySpec -> when (spec.mode) {
            CalendarBatteryMode.CALENDAR -> WidgetLayoutPlanner.Kind.CALENDAR
            CalendarBatteryMode.BATTERY -> WidgetLayoutPlanner.Kind.BATTERY
            CalendarBatteryMode.COMBINED -> WidgetLayoutPlanner.Kind.COMBINED
        }
        // Week pills behave like the calendar: an optional sticker sits in the header row.
        is WeekScheduleSpec -> WidgetLayoutPlanner.Kind.CALENDAR
        else -> WidgetLayoutPlanner.Kind.TEXT
    }

    /** Polaroid shows the sticker inside its photo slot; bubbles span the whole card (hotspots). */
    private fun usesStickerOverlay(spec: WidgetSpec): Boolean =
        spec !is PolaroidPhotoSpec && spec !is ControlBubbleSpec

    /** Sticker shown on the card (weather falls back to its mood sticker). */
    private fun effectiveStickerRef(config: WidgetConfig, weatherEntry: WeatherEntry?): String? =
        config.stickerRef ?: if (config.spec is WeatherSpec) weatherMoodStickerRef(weatherEntry?.weatherCode) else null

    private fun planFor(config: WidgetConfig, w: Int, h: Int, weatherEntry: WeatherEntry?): WidgetLayoutPlanner.Plan =
        WidgetLayoutPlanner.plan(
            layoutKind(config.spec), w, h,
            hasSticker = usesStickerOverlay(config.spec) && !effectiveStickerRef(config, weatherEntry).isNullOrBlank()
        )

    private fun RemoteViews.applyRoundedOutline(config: WidgetConfig, clickPi: PendingIntent) {
        setBoolean(R.id.widget_root, "setClipToOutline", true)
        setViewOutlinePreferredRadius(R.id.widget_root, config.cornerRadiusDp, TypedValue.COMPLEX_UNIT_DIP)
        setOnClickPendingIntent(R.id.widget_root, clickPi)
    }

    private fun createReconfigurePendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetConfigActivity::class.java).apply {
            putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Opens the system Settings page / panel for a Control Bubble key, with safe HyperOS fallbacks. */
    private fun createBubblePendingIntent(context: Context, appWidgetId: Int, index: Int, key: String): PendingIntent {
        val (primaryAction, fallbackAction) = when (key) {
            "wifi" -> Settings.Panel.ACTION_WIFI to Settings.ACTION_WIFI_SETTINGS
            "internet" -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY to Settings.ACTION_WIRELESS_SETTINGS
            "sound" -> Settings.Panel.ACTION_VOLUME to Settings.ACTION_SOUND_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS to Settings.ACTION_SETTINGS
            "night" -> Settings.ACTION_NIGHT_DISPLAY_SETTINGS to Settings.ACTION_DISPLAY_SETTINGS
            else -> Settings.ACTION_DISPLAY_SETTINGS to Settings.ACTION_SETTINGS
        }
        val pm = context.packageManager
        val intent = Intent(primaryAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .takeIf { pm.resolveActivity(it, 0) != null }
            ?: Intent(fallbackAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .takeIf { pm.resolveActivity(it, 0) != null }
            ?: Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context,
            appWidgetId * 8 + index + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val BUBBLE_HOTSPOTS = intArrayOf(R.id.bubble_0, R.id.bubble_1, R.id.bubble_2, R.id.bubble_3)

    private fun createRefreshPendingIntent(
        context: Context,
        appWidgetId: Int,
        actionName: String = PadCraftWidgetProvider.ACTION_REFRESH
    ): PendingIntent {
        val intent = Intent(context, PadCraftWidgetProvider::class.java).apply {
            action = actionName
            component = ComponentName(context, PadCraftWidgetProvider::class.java)
            putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun renderWidgetBitmap(
        context: Context,
        config: WidgetConfig,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        weatherEntry: WeatherEntry?,
        includeNativeClockPreview: Boolean
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // 1. Background image or gradient
        val bgFile = AssetRef.toMediaFile(context.filesDir, config.bgImagePath)
        val bgBmp = if (bgFile != null && bgFile.exists()) decodeSampled(bgFile.absolutePath, widthPx, heightPx) else null
        if (bgBmp != null) {
            try {
                drawCenterCropBitmap(canvas, bgBmp, widthPx, heightPx)
            } finally {
                bgBmp.recycle()
            }
        } else {
            BotanicalDecorationDrawer.drawSkyGradient(
                canvas, widthPx, heightPx, config.bgColorHex, config.bgGradientEndHex
            )
        }

        // 2. Canvas/Path botanical pattern, tinted with the template's accent (stars, moon...)
        BotanicalDecorationDrawer.drawDecorPattern(canvas, widthPx, heightPx, config.decorPattern, accentHexOf(config))

        // 2b. Hand-drawn dashed inner border for the extended (gallery-style) widgets.
        doodleInkOf(config.spec)?.let { ink ->
            ExtraWidgetDrawer.drawDoodleFrame(canvas, widthPx, heightPx, density, config.cornerRadiusDp, ColorHexParser.parse(ink, 0xFF64748B.toInt()))
        }

        // 3. Sticker, placed by WidgetLayoutPlanner so it never covers the text content
        val plan = planFor(config, widthPx, heightPx, weatherEntry)
        val stickerRef = effectiveStickerRef(config, weatherEntry)
        if (usesStickerOverlay(config.spec)) plan.sticker?.let { b ->
            BotanicalDecorationDrawer.drawSticker(context, canvas, stickerRef, RectF(b.left, b.top, b.right, b.bottom))
        }
        val insets = plan.contentInsets
        val outlineRadiusPx = config.cornerRadiusDp * density

        // 4. Spec content (inside the box the sticker leaves free)
        when (val spec = config.spec) {
            is DigitalClockSpec -> if (includeNativeClockPreview) {
                drawDigitalClockPreview(canvas, widthPx, heightPx, density, spec, insets)
            }
            is AnalogClockSpec -> if (includeNativeClockPreview) {
                drawAnalogClockPreview(canvas, widthPx, heightPx, density, spec)
            }
            is PhotoQuoteSpec -> drawPhotoQuote(context, canvas, widthPx, heightPx, density, spec, insets)
            is WeatherSpec -> drawWeather(context, canvas, widthPx, heightPx, density, outlineRadiusPx, spec, weatherEntry, insets)
            is CalendarBatterySpec -> drawCalendarBattery(context, canvas, widthPx, heightPx, density, outlineRadiusPx, spec, insets)
            is CountdownSpec -> ExtraWidgetDrawer.drawCountdown(canvas, widthPx, heightPx, density, outlineRadiusPx, spec, insets)
            is HabitCheckSpec -> {
                val habitUpdatedAt = if (spec.lastTickAt > 0L) spec.lastTickAt else config.updatedAt
                ExtraWidgetDrawer.drawHabitCheck(canvas, widthPx, heightPx, density, outlineRadiusPx, spec, habitUpdatedAt, insets)
            }
            is WeekScheduleSpec -> ExtraWidgetDrawer.drawWeekSchedule(canvas, widthPx, heightPx, density, outlineRadiusPx, spec, insets)
            is MusicMoodSpec -> ExtraWidgetDrawer.drawMusicMood(canvas, widthPx, heightPx, density, spec, insets)
            is PolaroidPhotoSpec ->
                ExtraWidgetDrawer.drawPolaroid(context, canvas, widthPx, heightPx, density, spec, config.stickerRef)
            is ControlBubbleSpec -> ExtraWidgetDrawer.drawControlBubbles(canvas, widthPx, heightPx, density, spec)
        }

        // 5. Visible cue for the transparent 56dp tap-to-refresh hotspot (battery widgets)
        if (needsPeriodicRefresh(config.spec)) {
            val spec = config.spec as CalendarBatterySpec
            drawRefreshGlyph(canvas, widthPx, density, ColorHexParser.parse(spec.textColorHex, 0xFF3E5641.toInt()))
        }
        (config.spec as? HabitCheckSpec)?.let { spec ->
            ExtraWidgetDrawer.drawPlusGlyph(canvas, widthPx, density, ColorHexParser.parse(spec.textColorHex, 0xFF3B5998.toInt()))
        }

        // 6. Inset sticker white border aligned with clipToOutline
        val strokePx = 1.75f * density
        BotanicalDecorationDrawer.drawInsetBorder(
            canvas, widthPx, heightPx, config.borderColorHex, strokePx, outlineRadiusPx
        )

        return bmp
    }

    /**
     * Small "↻" centred in the top-right 56dp hotspot of `widget_canvas.xml`, so users can tell
     * that tapping the corner refreshes the battery level.
     */
    private fun drawRefreshGlyph(canvas: Canvas, widthPx: Int, density: Float, color: Int) {
        val cx = widthPx - 28f * density
        val cy = 28f * density
        val r = 7f * density
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            alpha = 150
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            strokeCap = Paint.Cap.ROUND
        }
        // Soft backing disc keeps the glyph readable on photos / busy patterns.
        canvas.drawCircle(cx, cy, r + 5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0x55FFFFFF })
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -60f, 290f, false, stroke)
        // Arrow head at the arc start (-60°), pointing clockwise.
        val a = Math.toRadians(-60.0)
        val tipX = cx + (r * cos(a)).toFloat()
        val tipY = cy + (r * sin(a)).toFloat()
        val head = Path().apply {
            moveTo(tipX - 3.5f * density, tipY - 1.5f * density)
            lineTo(tipX, tipY)
            lineTo(tipX - 0.5f * density, tipY + 3.8f * density)
        }
        canvas.drawPath(head, stroke)
    }

    /** Ink of the doodle border (null = no border: classic widgets and the Polaroid frame). */
    private fun doodleInkOf(spec: WidgetSpec): String? = when (spec) {
        is CountdownSpec -> spec.textColorHex
        is HabitCheckSpec -> spec.textColorHex
        is WeekScheduleSpec -> spec.textColorHex
        is MusicMoodSpec -> spec.textColorHex
        is ControlBubbleSpec -> "#FF64748B"
        else -> null
    }

    private fun accentHexOf(config: WidgetConfig): String = when (val s = config.spec) {
        is AnalogClockSpec -> s.accentColorHex
        is CalendarBatterySpec -> s.accentColorHex
        is CountdownSpec -> s.accentColorHex
        is WeekScheduleSpec -> s.accentColorHex
        is MusicMoodSpec -> s.vinylColorHex
        else -> "#FFFFEAA7"
    }

    private fun drawDigitalClockPreview(
        canvas: Canvas,
        w: Int,
        h: Int,
        density: Float,
        spec: DigitalClockSpec,
        insets: WidgetLayoutPlanner.Box
    ) {
        val color = ColorHexParser.parse(spec.textColorHex, 0xFF3B4D6B.toInt())
        val (clockDp, dateDp) = digitalClockSizes(spec, w, h, density, insets)
        val clockPx = clockDp * density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = clockPx
            // Same font family as the TextClock layout chosen for this template.
            typeface = BuiltinClockFonts.previewTypeface(spec.builtInFontResName, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val now = Date()
        val timeFmt = SimpleDateFormat(if (spec.use24Hour) "HH:mm" else "hh:mm a", Locale.getDefault())
        val timeText = timeFmt.format(now)
        // Same centering as the TextClock LinearLayout (gravity=center inside the padded box).
        val boxCx = insets.left + (w - insets.left - insets.right) / 2f
        val boxTop = insets.top
        val boxH = h - insets.top - insets.bottom
        val dateLine = if (spec.showDate) dateDp * density * 1.4f else 0f
        val blockH = clockPx * 1.0f + dateLine
        val centerY = boxTop + (boxH - blockH) / 2f + clockPx * 0.86f
        canvas.drawText(timeText, boxCx, centerY, paint)

        if (spec.showDate) {
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = dateDp * density
                typeface = BuiltinClockFonts.previewTypeface(spec.builtInFontResName, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
            val dateText = SimpleDateFormat("EEEE, dd/MM", Locale.getDefault()).format(now)
            canvas.drawText(dateText, boxCx, centerY + datePaint.textSize * 1.4f, datePaint)
        }
    }

    private fun drawAnalogClockPreview(
        canvas: Canvas,
        w: Int,
        h: Int,
        density: Float,
        spec: AnalogClockSpec
    ) {
        // widget_clock_analog.xml pads the AnalogClock by 16dp on every side.
        val size = (min(w, h) - 32f * density).toInt().coerceAtLeast(32)
        val dial = AnalogClockIconFactory.createDialBitmap(spec, size)
        val hour = AnalogClockIconFactory.createHourHandBitmap(spec, size)
        val min = AnalogClockIconFactory.createMinuteHandBitmap(spec, size)
        try {
            val left = (w - size) / 2f
            val top = (h - size) / 2f
            val cal = Calendar.getInstance()
            val minutes = cal.get(Calendar.MINUTE)
            val hours = cal.get(Calendar.HOUR) + minutes / 60f
            canvas.drawBitmap(dial, left, top, null)
            canvas.save()
            canvas.rotate(hours * 30f, w / 2f, h / 2f)
            canvas.drawBitmap(hour, left, top, null)
            canvas.restore()
            canvas.save()
            canvas.rotate(minutes * 6f, w / 2f, h / 2f)
            canvas.drawBitmap(min, left, top, null)
            canvas.restore()
        } finally {
            dial.recycle()
            hour.recycle()
            min.recycle()
        }
    }

    private fun drawPhotoQuote(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        density: Float,
        spec: PhotoQuoteSpec,
        insets: WidgetLayoutPlanner.Box
    ) {
        val pad = min(w, h) * 0.10f
        // Washi tape accent at top-center inside the card
        val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAAFFE5EC.toInt() }
        canvas.drawRoundRect(
            RectF(w * 0.36f, pad * 0.35f, w * 0.64f, pad * 0.85f),
            4f * density,
            4f * density,
            tapePaint
        )

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorHexParser.parse(spec.textColorHex, 0xFF1E3A5F.toInt())
            textSize = spec.textSizeSp * density
            typeface = loadTypeface(context, spec.customFontPath)
        }
        val quote = spec.quoteText.ifBlank { "Every day may not be good, but there is something good in every day." }
        val boxLeft = pad + insets.left
        val boxTop = pad + insets.top
        val boxW = (w - insets.left - insets.right - pad * 2f).toInt().coerceAtLeast(32)
        val boxH = (h - insets.top - insets.bottom - pad * 2f).coerceAtLeast(16f)
        fun build() = StaticLayout.Builder.obtain(quote, 0, quote.length, textPaint, boxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .build()
        // Shrink (down to 9sp) until the whole quote fits the free box instead of running
        // under the sticker or off the card.
        var layout = build()
        while (layout.height > boxH && textPaint.textSize > 9f * density) {
            textPaint.textSize = textPaint.textSize * 0.92f
            layout = build()
        }
        canvas.save()
        canvas.clipRect(boxLeft, boxTop, boxLeft + boxW, boxTop + boxH)
        val top = boxTop + ((boxH - layout.height) / 2f).coerceAtLeast(0f)
        canvas.translate(boxLeft, top)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawWeather(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        density: Float,
        outlineRadiusPx: Float,
        spec: WeatherSpec,
        entry: WeatherEntry?,
        insets: WidgetLayoutPlanner.Box
    ) {
        val padY = min(w, h) * 0.10f
        // Keep left-aligned text safely clear of large rounded corner arcs on short 4x1 cards.
        val padX = maxOf(padY, outlineRadiusPx * 0.44f)
        val color = ColorHexParser.parse(spec.textColorHex, 0xFF0C4A6E.toInt())
        val typeface = loadTypeface(context, spec.customFontPath)

        val tempText = if (entry != null) "${Math.round(entry.temperatureC)}°C" else "--°C"
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = (min(w, h) * 0.28f).coerceIn(18f * density, 54f * density)
        }
        val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.typeface = typeface
            textSize = (min(w, h) * 0.12f).coerceIn(12f * density, 22f * density)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            alpha = 180
            this.typeface = typeface
            textSize = (min(w, h) * 0.085f).coerceIn(10f * density, 16f * density)
        }

        val status = if (entry != null) weatherLabel(entry.weatherCode) else "Chưa đồng bộ"
        val updated = entry?.let { updatedLabel(it.updatedAt) }

        // Fit the 3-4 line block into the box the sticker leaves free (scale all lines together).
        val boxW = (w - insets.left - insets.right - padX * 2f).coerceAtLeast(16f)
        val boxH = (h - insets.top - insets.bottom - padY * 2f).coerceAtLeast(16f)
        val blockH = tempPaint.textSize + cityPaint.textSize * 1.4f + subPaint.textSize * (if (updated != null) 2.9f else 1.5f) + subPaint.descent()
        val widest = maxOf(
            tempPaint.measureText(tempText), cityPaint.measureText(spec.cityName),
            subPaint.measureText(status), updated?.let { subPaint.measureText(it) } ?: 0f
        )
        val scale = minOf(1f, boxH / blockH, boxW / widest.coerceAtLeast(1f))
        if (scale < 1f) {
            tempPaint.textSize *= scale; cityPaint.textSize *= scale; subPaint.textSize *= scale
        }

        val x = padX + insets.left
        val y1 = padY + insets.top + tempPaint.textSize * 0.92f
        canvas.drawText(tempText, x, y1, tempPaint)
        val yCity = y1 + cityPaint.textSize * 1.38f
        canvas.drawText(spec.cityName, x, yCity, cityPaint)
        val yStatus = yCity + subPaint.textSize * 1.45f
        canvas.drawText(status, x, yStatus, subPaint)
        // Offline-first: always show when the cached reading was taken.
        if (updated != null) {
            canvas.drawText(updated, x, yStatus + subPaint.textSize * 1.35f, subPaint)
        }
    }

    private fun updatedLabel(updatedAt: Long): String {
        val then = Calendar.getInstance().apply { timeInMillis = updatedAt }
        val now = Calendar.getInstance()
        val sameDay = then.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
            then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        val pattern = if (sameDay) "HH:mm" else "dd/MM HH:mm"
        return "Cập nhật ${SimpleDateFormat(pattern, VI).format(Date(updatedAt))}"
    }

    private fun drawCalendarBattery(
        context: Context,
        canvas: Canvas,
        w: Int,
        h: Int,
        density: Float,
        outlineRadiusPx: Float,
        spec: CalendarBatterySpec,
        insets: WidgetLayoutPlanner.Box
    ) {
        val pad = min(w, h) * 0.09f
        val padX = maxOf(pad, outlineRadiusPx * 0.40f)
        val textColor = ColorHexParser.parse(spec.textColorHex, 0xFF3E5641.toInt())
        val accentColor = ColorHexParser.parse(spec.accentColorHex, 0xFF8CE08F.toInt())
        val typeface = loadTypeface(context, spec.customFontPath)
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: 0

        val content = RectF(padX, pad, w - padX, h - pad)
        // The ↻ refresh hotspot sits in the top-right corner for battery modes.
        val refreshReserve = (WidgetLayoutPlanner.refreshReservePx(density) - pad).coerceAtLeast(0f)
        when (spec.mode) {
            CalendarBatteryMode.CALENDAR ->
                drawMonthCalendar(canvas, content, density, textColor, accentColor, typeface, titleReserveRight = insets.right)
            CalendarBatteryMode.BATTERY ->
                drawSproutBattery(
                    canvas, RectF(content.left, content.top + refreshReserve * 0.5f, content.right, content.bottom),
                    density, pct, textColor, accentColor, typeface
                )
            CalendarBatteryMode.COMBINED -> if (WidgetLayoutPlanner.isWide(w, h)) {
                val split = content.left + content.width() * 0.64f
                drawMonthCalendar(
                    canvas, RectF(content.left, content.top, split - pad * 0.5f, content.bottom),
                    density, textColor, accentColor, typeface, titleReserveRight = 0f
                )
                drawSproutBattery(
                    canvas, RectF(split, content.top + refreshReserve, content.right, content.bottom),
                    density, pct, textColor, accentColor, typeface
                )
            } else {
                // Square/narrow: calendar on top, sprout + % below (side by side would be unreadable).
                val split = content.top + content.height() * 0.62f
                drawMonthCalendar(
                    canvas, RectF(content.left, content.top, content.right, split),
                    density, textColor, accentColor, typeface, titleReserveRight = refreshReserve
                )
                drawSproutBattery(
                    canvas, RectF(content.left, split + pad * 0.3f, content.right, content.bottom),
                    density, pct, textColor, accentColor, typeface
                )
            }
        }
    }

    /** "Petal Calendar": month grid (Mon-first) with today's date sitting inside a small flower. */
    private fun drawMonthCalendar(
        canvas: Canvas,
        area: RectF,
        density: Float,
        textColor: Int,
        accentColor: Int,
        typeface: Typeface,
        titleReserveRight: Float
    ) {
        val cal = Calendar.getInstance()
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val title = SimpleDateFormat("'Tháng' M, yyyy", VI).format(cal.time)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = (area.height() * 0.13f).coerceIn(10f * density, 22f * density)
        }
        // Title must not run under the header sticker / ↻ glyph.
        val titleMaxW = (area.width() - titleReserveRight).coerceAtLeast(area.width() * 0.4f)
        val titleW = titlePaint.measureText(title)
        if (titleW > titleMaxW) titlePaint.textSize *= titleMaxW / titleW
        canvas.drawText(title, area.left, area.top + titlePaint.textSize, titlePaint)

        val gridTop = area.top + titlePaint.textSize * 1.6f
        val weekdays = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
        val firstDay = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        // Calendar.MONDAY = 2 ... SUNDAY = 1 -> Monday-first column index 0..6
        val firstCol = (firstDay.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val monthRows = (firstCol + daysInMonth + 6) / 7
        val cellW = area.width() / 7f
        // Too short for a readable month grid (e.g. 4x1): show only the current week.
        val weekOnly = (area.bottom - gridTop) / (monthRows + 1) < 12f * density
        val rows = if (weekOnly) 1 else monthRows
        val cellH = (area.bottom - gridTop) / (rows + 1)
        val todayRow = (firstCol + today - 1) / 7

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
            textSize = (min(cellW, cellH) * 0.52f).coerceIn(7f * density, 16f * density)
        }
        val headPaint = Paint(cellPaint).apply { alpha = 150 }
        val baseline = (cellPaint.descent() + cellPaint.ascent()) / 2f

        weekdays.forEachIndexed { i, label ->
            canvas.drawText(label, area.left + cellW * (i + 0.5f), gridTop + cellH * 0.5f - baseline, headPaint)
        }
        val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF6D5.toInt() }
        for (day in 1..daysInMonth) {
            val idx = firstCol + day - 1
            if (weekOnly && idx / 7 != todayRow) continue
            val row = if (weekOnly) 0 else idx / 7
            val cx = area.left + cellW * (idx % 7 + 0.5f)
            val cy = gridTop + cellH * (row + 1.5f)
            if (day == today) {
                drawFlower(canvas, cx, cy, min(cellW, cellH) * 0.5f, petalPaint, centerPaint)
                val bold = Paint(cellPaint).apply { this.typeface = Typeface.create(typeface, Typeface.BOLD) }
                canvas.drawText(day.toString(), cx, cy - baseline, bold)
            } else {
                canvas.drawText(day.toString(), cx, cy - baseline, cellPaint)
            }
        }
    }

    private fun drawFlower(canvas: Canvas, cx: Float, cy: Float, r: Float, petal: Paint, center: Paint) {
        val petalR = r * 0.42f
        for (i in 0 until 5) {
            val a = Math.toRadians(i * 72.0 - 90.0)
            canvas.drawCircle(cx + (r * 0.55f * cos(a)).toFloat(), cy + (r * 0.55f * sin(a)).toFloat(), petalR, petal)
        }
        canvas.drawCircle(cx, cy, r * 0.5f, center)
    }

    /** "Sprout Battery": a pot whose sprout grows (and finally blooms) with the battery level. */
    private fun drawSproutBattery(
        canvas: Canvas,
        area: RectF,
        density: Float,
        pct: Int,
        textColor: Int,
        accentColor: Int,
        typeface: Typeface
    ) {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = (area.height() * 0.16f).coerceIn(11f * density, 26f * density)
        }
        val plantArea: RectF
        if (area.width() > area.height() * 1.8f) {
            // Short & wide (4x1): pot on the left, a large % on the right instead of a tiny stack.
            labelPaint.textAlign = Paint.Align.LEFT
            labelPaint.textSize = (area.height() * 0.42f).coerceIn(12f * density, 34f * density)
            val potBoxW = area.height() * 1.1f
            val potLeft = area.centerX() - (potBoxW + labelPaint.measureText("100%")) / 2f
            plantArea = RectF(potLeft, area.top, potLeft + potBoxW, area.bottom)
            val baseline = area.centerY() - (labelPaint.descent() + labelPaint.ascent()) / 2f
            canvas.drawText("$pct%", plantArea.right + 6f * density, baseline, labelPaint)
        } else {
            val labelY = area.bottom - labelPaint.descent()
            canvas.drawText("$pct%", area.centerX(), labelY, labelPaint)
            plantArea = RectF(area.left, area.top, area.right, labelY - labelPaint.textSize * 1.1f)
        }
        val potW = min(plantArea.width() * 0.62f, plantArea.height() * 0.55f)
        val potH = potW * 0.62f
        val potTop = plantArea.bottom - potH
        val cx = plantArea.centerX()

        val potPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE7A27C.toInt() }
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD98A63.toInt() }
        val pot = Path().apply {
            moveTo(cx - potW / 2f, potTop)
            lineTo(cx + potW / 2f, potTop)
            lineTo(cx + potW * 0.36f, plantArea.bottom)
            lineTo(cx - potW * 0.36f, plantArea.bottom)
            close()
        }
        canvas.drawPath(pot, potPaint)
        canvas.drawRoundRect(
            RectF(cx - potW * 0.55f, potTop - potH * 0.2f, cx + potW * 0.55f, potTop + potH * 0.08f),
            potH * 0.1f, potH * 0.1f, rimPaint
        )

        val maxStem = (potTop - potH * 0.2f) - plantArea.top
        val stemLen = maxStem * (0.25f + 0.75f * pct / 100f)
        val stemTop = potTop - potH * 0.2f - stemLen
        val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = (potW * 0.07f).coerceAtLeast(2f * density)
            strokeCap = Paint.Cap.ROUND
        }
        val stem = Path().apply {
            moveTo(cx, potTop - potH * 0.2f)
            quadTo(cx - potW * 0.12f, (potTop + stemTop) / 2f, cx, stemTop)
        }
        canvas.drawPath(stem, stemPaint)

        val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        val leafPairs = when {
            pct >= 60 -> 2
            pct >= 15 -> 1
            else -> 0
        }
        val leafSize = potW * 0.28f
        for (i in 0 until leafPairs) {
            val y = stemTop + stemLen * (0.25f + 0.35f * i)
            drawSproutLeaf(canvas, cx, y, leafSize, -50f, leafPaint)
            drawSproutLeaf(canvas, cx, y, leafSize, 50f, leafPaint)
        }
        if (pct >= 90) {
            drawFlower(
                canvas, cx, stemTop, potW * 0.2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF7B2C4.toInt() },
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFD66B.toInt() }
            )
        } else {
            canvas.drawCircle(cx, stemTop, potW * 0.06f, leafPaint)
        }
    }

    private fun drawSproutLeaf(canvas: Canvas, x: Float, y: Float, size: Float, angle: Float, paint: Paint) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(angle)
        val p = Path().apply {
            moveTo(0f, 0f)
            quadTo(size * 0.45f, -size * 0.5f, 0f, -size)
            quadTo(-size * 0.45f, -size * 0.5f, 0f, 0f)
            close()
        }
        canvas.drawPath(p, paint)
        canvas.restore()
    }

    private fun loadTypeface(context: Context, customFontPath: String?): Typeface {
        if (!customFontPath.isNullOrBlank()) {
            val file = AssetRef.toFontFile(context.filesDir, customFontPath)
            if (file != null && file.exists()) {
                if (typefaceCache.size >= 16) typefaceCache.clear()
                return typefaceCache.getOrPut(file.absolutePath) {
                    runCatching { Typeface.createFromFile(file) }.getOrDefault(Typeface.DEFAULT)
                }
            }
        }
        return Typeface.DEFAULT
    }

    /** Decodes a background image subsampled to roughly the target size (keeps goAsync renders fast). */
    internal fun decodeSampled(path: String, targetW: Int, targetH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetW && bounds.outHeight / (sample * 2) >= targetH) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    internal fun drawCenterCropBitmap(canvas: Canvas, bmp: Bitmap, dstW: Int, dstH: Int) {
        val scale = kotlin.math.max(dstW.toFloat() / bmp.width, dstH.toFloat() / bmp.height)
        val scaledW = bmp.width * scale
        val scaledH = bmp.height * scale
        val left = (dstW - scaledW) / 2f
        val top = (dstH - scaledH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bmp, null, RectF(left, top, left + scaledW, top + scaledH), paint)
    }

    private fun writeToCache(
        context: Context,
        appWidgetId: Int,
        slot: String,
        version: Long,
        bitmap: Bitmap
    ): Uri {
        val token = UUID.randomUUID().toString().replace("-", "").take(16)
        val file = RenderCacheProvider.fileFor(context, appWidgetId, slot, version, token)
        FileOutputStream(file).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        RenderCacheProvider.pruneOldVersions(context, appWidgetId, slot, keepLatest = 2)
        return RenderCacheProvider.uriFor(context, appWidgetId, slot, version, token)
    }

    private fun maxScreenSidePx(context: Context): Int {
        val dm = context.resources.displayMetrics
        return kotlin.math.max(dm.widthPixels, dm.heightPixels).coerceAtLeast(1080)
    }

    private fun weatherMoodStickerRef(code: Int?): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour >= 19 || hour < 5) return "builtin:weather_night"
        return when (code) {
            null, 0, 1 -> "builtin:weather_sunny"
            2, 3, 45, 48 -> "builtin:weather_cloudy"
            else -> "builtin:weather_rainy"
        }
    }

    private fun weatherLabel(code: Int): String = when (code) {
        0 -> "Trời quang"
        1, 2, 3 -> "Có mây"
        45, 48 -> "Sương mù"
        in 51..67, in 80..82 -> "Có mưa"
        in 95..99 -> "Giông bão"
        else -> "Dễ chịu"
    }
}
