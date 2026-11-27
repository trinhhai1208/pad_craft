package com.personal.padcraft.domain.renderer

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.SizeF
import kotlin.math.roundToInt

data class DualOrientationDp(
    val landWidthDp: Int,
    val landHeightDp: Int,
    val portWidthDp: Int,
    val portHeightDp: Int
)

/**
 * Resolves landscape and portrait pixel/dp dimensions from AppWidgetManager options.
 * Pure-Kotlin core logic is separated so JVM unit tests can verify it without Bundle stubs.
 */
object WidgetSizeResolver {

    // 3 x 2 cells (padcraft_widget_info.xml), also the Studio Live Preview size.
    const val DEFAULT_LAND_W_DP = 240
    const val DEFAULT_LAND_H_DP = 160
    const val DEFAULT_PORT_W_DP = 200
    const val DEFAULT_PORT_H_DP = 160

    fun resolveDp(
        minWidthDp: Int,
        minHeightDp: Int,
        maxWidthDp: Int,
        maxHeightDp: Int,
        sizesDp: List<Pair<Int, Int>> = emptyList()
    ): DualOrientationDp {
        if (sizesDp.isNotEmpty()) {
            val landscape = sizesDp.maxByOrNull { it.first - it.second } ?: sizesDp.first()
            val portrait = sizesDp.minByOrNull { it.first - it.second } ?: sizesDp.first()
            return DualOrientationDp(
                landWidthDp = landscape.first.coerceAtLeast(40),
                landHeightDp = landscape.second.coerceAtLeast(40),
                portWidthDp = portrait.first.coerceAtLeast(40),
                portHeightDp = portrait.second.coerceAtLeast(40)
            )
        }
        val landW = (if (maxWidthDp > 0) maxWidthDp else DEFAULT_LAND_W_DP).coerceAtLeast(40)
        val landH = (if (minHeightDp > 0) minHeightDp else DEFAULT_LAND_H_DP).coerceAtLeast(40)
        val portW = (if (minWidthDp > 0) minWidthDp else DEFAULT_PORT_W_DP).coerceAtLeast(40)
        val portH = (if (maxHeightDp > 0) maxHeightDp else DEFAULT_PORT_H_DP).coerceAtLeast(40)
        return DualOrientationDp(landW, landH, portW, portH)
    }

    fun fromOptions(options: Bundle?): DualOrientationDp {
        if (options == null) {
            return DualOrientationDp(
                DEFAULT_LAND_W_DP,
                DEFAULT_LAND_H_DP,
                DEFAULT_PORT_W_DP,
                DEFAULT_PORT_H_DP
            )
        }
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        @Suppress("DEPRECATION")
        val rawSizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        val pairs = rawSizes?.map { it.width.roundToInt() to it.height.roundToInt() }.orEmpty()
        return resolveDp(minW, minH, maxW, maxH, pairs)
    }

    fun dpToPx(dp: Int, density: Float, maxSidePx: Int): Int {
        val raw = (dp * density).roundToInt().coerceAtLeast(48)
        return raw.coerceAtMost(maxSidePx.coerceAtLeast(48))
    }
}
