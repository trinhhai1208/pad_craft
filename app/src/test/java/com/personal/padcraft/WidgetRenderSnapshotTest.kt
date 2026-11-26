package com.personal.padcraft

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.IconStyle
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.model.WeatherEntry
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.domain.renderer.IconBitmapRenderer
import com.personal.padcraft.domain.renderer.ThemePresets
import com.personal.padcraft.domain.renderer.WidgetBitmapRenderer
import com.personal.padcraft.system.widget.RenderCacheProvider
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Visual snapshot harness (opt-in): renders every built-in widget template through the REAL
 * RemoteViews layouts (TextClock / AnalogClock / ImageView via RenderCacheProvider) and the Studio
 * preview, at landscape + portrait sizes, into `app/build/widget-renders/` (PNG) for review.
 *
 *   $env:RENDER_WIDGETS = "1"; .\gradlew.bat testDebugUnitTest --tests WidgetRenderSnapshotTest
 *
 * Not an assertion test: skipped unless RENDER_WIDGETS is set, so normal test runs stay fast.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
class WidgetRenderSnapshotTest {

    private val outDir = File("build/widget-renders").apply { mkdirs() }

    @Before
    fun optIn() {
        assumeTrue("Set RENDER_WIDGETS=1 to render widget snapshots", System.getenv("RENDER_WIDGETS") != null)
    }

    private fun templates(): List<WidgetConfig> {
        val base = ThemePresets.defaultWidgetTemplates()
        val calendar = base.first { it.spec is CalendarBatterySpec }
        // Also cover the two other Calendar/Battery modes.
        return base + listOf(
            calendar.copy(configId = "cal_only", spec = (calendar.spec as CalendarBatterySpec).copy(mode = CalendarBatteryMode.CALENDAR)),
            calendar.copy(configId = "bat_only", spec = (calendar.spec as CalendarBatterySpec).copy(mode = CalendarBatteryMode.BATTERY))
        )
    }

    private val weather = WeatherEntry(temperatureC = 27.4, weatherCode = 2, updatedAt = System.currentTimeMillis())

    @Test
    fun renderWidgets() {
        val ctx = RuntimeEnvironment.getApplication()
        Robolectric.setupContentProvider(RenderCacheProvider::class.java, "${ctx.packageName}.rendercache")
        val density = ctx.resources.displayMetrics.density

        // (label, landW, landH, portW, portH) in dp: 4x2 default, small 2x2, wide 4x1-ish.
        val sizes = listOf(
            listOf("4x2", 320, 160, 260, 160),
            listOf("2x2", 150, 150, 150, 150),
            listOf("4x1", 320, 90, 260, 90)
        )
        templates().forEachIndexed { index, cfg ->
            for (size in sizes) {
                val label = size[0] as String
                val (lw, lh, pw, ph) = size.drop(1).map { it as Int }
                val placed = PlacedWidget(
                    appWidgetId = 100 + index,
                    targetId = cfg.configId,
                    landWidthDp = lw, landHeightDp = lh, portWidthDp = pw, portHeightDp = ph
                )
                val rv = WidgetBitmapRenderer.buildDualRemoteViews(ctx, cfg, placed, weather)
                for ((orient, w, h) in listOf(Triple("land", lw, lh), Triple("port", pw, ph))) {
                    RuntimeEnvironment.setQualifiers(if (orient == "land") "+land" else "+port")
                    val c = RuntimeEnvironment.getApplication()
                    check(
                        (orient == "land") ==
                            (c.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
                    )
                    val parent = FrameLayout(c)
                    val view = rv.apply(c, parent)
                    val bmp = drawView(view, (w * density).toInt(), (h * density).toInt())
                    save(bmp, "${cfg.configId}_${label}_${orient}_widget.png")
                }
                if (label == "4x2") {
                    val preview = WidgetBitmapRenderer.renderPreviewBitmap(
                        ctx, cfg, (lw * density).toInt(), (lh * density).toInt(), weather
                    )
                    save(onBackdrop(preview), "${cfg.configId}_${label}_land_preview.png")
                }
            }
        }
    }

    @Test
    fun renderIcons() {
        val ctx = RuntimeEnvironment.getApplication()
        Robolectric.setupContentProvider(RenderCacheProvider::class.java, "${ctx.packageName}.rendercache")
        val density = ctx.resources.displayMetrics.density
        val icons = listOf(
            CustomIconConfig(iconId = "frame", targetPackage = ctx.packageName, displayLabel = "Ghi chú", cornerBadgeRef = "builtin:badge_sakura"),
            CustomIconConfig(iconId = "frame_nolabel", targetPackage = ctx.packageName, displayLabel = "Nhạc", showLabel = false),
            CustomIconConfig(iconId = "sky", targetPackage = ctx.packageName, displayLabel = "Camera", style = IconStyle.DIE_CUT_STICKER, imageRef = "builtin:icon_sky_camera"),
            CustomIconConfig(iconId = "missing_app", targetPackage = "com.example.gone", displayLabel = "Đã gỡ")
        )
        icons.forEachIndexed { i, cfg ->
            val pi = android.app.PendingIntent.getActivity(
                ctx, i, android.content.Intent(), android.app.PendingIntent.FLAG_IMMUTABLE
            )
            val rv = IconBitmapRenderer.buildIconRemoteViews(ctx, 500 + i, cfg, pi)
            val view = rv.apply(ctx, FrameLayout(ctx))
            val side = (76 * density).toInt() // ~1 grid cell on a Pad home screen
            save(drawView(view, side, side, Color.parseColor("#FF7FB8E6")), "icon_${cfg.iconId}.png")
        }
    }

    private fun drawView(view: View, w: Int, h: Int, bg: Int = Color.parseColor("#FF6FA8DC")): Bitmap {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bg)
        view.draw(canvas)
        return bmp
    }

    private fun onBackdrop(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.parseColor("#FF6FA8DC"))
            drawBitmap(src, 0f, 0f, null)
        }
        return out
    }

    private fun save(bmp: Bitmap, name: String) {
        File(outDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
