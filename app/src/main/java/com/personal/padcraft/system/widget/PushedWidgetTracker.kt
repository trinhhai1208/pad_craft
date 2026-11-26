package com.personal.padcraft.system.widget

import java.util.concurrent.ConcurrentHashMap

/**
 * Remembers, for the lifetime of THIS process, which appWidgetIds already received real
 * RemoteViews via `updateAppWidget`.
 *
 * Why not look at `render_cache/` on disk: those PNGs survive a reboot, but the RemoteViews held
 * by AppWidgetService do not — after boot the launcher shows `initialLayout` (the placeholder)
 * until the provider pushes again. On HyperOS, Autostart is off by default so BootReceiver may
 * never run; the system's boot-time `onUpdate` is then the only chance to redraw. A fresh process
 * always starts with an empty set, so that first `onUpdate` redraws every widget.
 */
object PushedWidgetTracker {
    private val pushed: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    fun markPushed(appWidgetId: Int) {
        pushed.add(appWidgetId)
    }

    fun forget(appWidgetId: Int) {
        pushed.remove(appWidgetId)
    }

    fun isPushed(appWidgetId: Int): Boolean = appWidgetId in pushed

    /**
     * The periodic `onUpdate` (updatePeriodMillis = 30 min) only needs to redraw widgets whose
     * content drifts on its own (battery) — unless this process never pushed the widget yet.
     */
    fun shouldRenderOnUpdate(appWidgetId: Int, needsPeriodicRefresh: Boolean): Boolean =
        needsPeriodicRefresh || !isPushed(appWidgetId)

    internal fun clearForTest() = pushed.clear()
}
