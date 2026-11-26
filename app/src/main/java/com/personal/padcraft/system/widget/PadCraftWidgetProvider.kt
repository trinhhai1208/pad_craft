package com.personal.padcraft.system.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.domain.renderer.WidgetBitmapRenderer
import com.personal.padcraft.domain.renderer.WidgetSizeResolver
import com.personal.padcraft.system.lifecycle.CrashLogStore
import com.personal.padcraft.system.lifecycle.DayChangeReceiver
import com.personal.padcraft.system.lifecycle.WeatherSyncJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class PadCraftWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
            val app = context.applicationContext as PadCraftApp
            val pendingResult = goAsync()
            app.appScope.launch {
                try {
                    withTimeoutOrNull(GO_ASYNC_TIMEOUT_MS) {
                        renderWidgetBlocking(context, id)
                    }
                } catch (t: Throwable) {
                    CrashLogStore.record("WidgetProvider.onReceive", t)
                } finally {
                    runCatching { pendingResult.finish() }
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as PadCraftApp
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(GO_ASYNC_TIMEOUT_MS) {
                    for (id in appWidgetIds) {
                        runCatching {
                            var placed = app.repository.getPlacedWidget(id)
                            if (placed == null) {
                                val pending = PendingPinStore.findMatchForNewId(PlacedKind.WIDGET, id)
                                if (pending != null) {
                                    val dims = WidgetSizeResolver.fromOptions(appWidgetManager.getAppWidgetOptions(id))
                                    placed = PlacedWidget(
                                        appWidgetId = id,
                                        kind = PlacedKind.WIDGET,
                                        targetId = pending.targetId,
                                        landWidthDp = dims.landWidthDp,
                                        landHeightDp = dims.landHeightDp,
                                        portWidthDp = dims.portWidthDp,
                                        portHeightDp = dims.portHeightDp,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                    app.repository.bindPlacedWidget(placed)
                                }
                            }
                            if (placed == null) {
                                appWidgetManager.updateAppWidget(
                                    id,
                                    WidgetBitmapRenderer.buildPlaceholderViews(context, id)
                                )
                                return@runCatching
                            }
                            val config = app.repository.getWidgetConfig(placed.targetId)
                            if (config == null) {
                                appWidgetManager.updateAppWidget(
                                    id,
                                    WidgetBitmapRenderer.buildPlaceholderViews(context, id)
                                )
                                return@runCatching
                            }
                            // Clocks tick natively, weather is redrawn by WeatherSyncJob and calendars by
                            // DayChangeReceiver, so the 30-min periodic onUpdate only redraws battery widgets —
                            // except widgets this process has not pushed yet (boot, process restart), which
                            // would otherwise stay on the placeholder initialLayout. See PushedWidgetTracker.
                            val mustRender = PushedWidgetTracker.shouldRenderOnUpdate(
                                id,
                                WidgetBitmapRenderer.needsPeriodicRefresh(config.spec)
                            )
                            if (!mustRender) return@runCatching
                            val weather = (config.spec as? WeatherSpec)?.let {
                                app.repository.getWeatherEntry(it.lat, it.lon)
                            }
                            val rv = WidgetBitmapRenderer.buildDualRemoteViews(context, config, placed, weather)
                            appWidgetManager.updateAppWidget(id, rv)
                            PushedWidgetTracker.markPushed(id)
                        }.onFailure { t ->
                            CrashLogStore.record("WidgetProvider.onUpdate/$id", t)
                        }
                    }
                    syncBackgroundSchedulers(context, app)
                }
            } catch (t: Throwable) {
                CrashLogStore.record("WidgetProvider.onUpdate", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val app = context.applicationContext as PadCraftApp
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(GO_ASYNC_TIMEOUT_MS) {
                    val existing = app.repository.getPlacedWidget(appWidgetId)
                    if (existing != null) {
                        val dims = WidgetSizeResolver.fromOptions(newOptions)
                        app.repository.bindPlacedWidget(
                            existing.copy(
                                landWidthDp = dims.landWidthDp,
                                landHeightDp = dims.landHeightDp,
                                portWidthDp = dims.portWidthDp,
                                portHeightDp = dims.portHeightDp,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    renderWidgetBlocking(context, appWidgetId)
                }
            } catch (t: Throwable) {
                CrashLogStore.record("WidgetProvider.onOptionsChanged", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext as PadCraftApp
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(GO_ASYNC_TIMEOUT_MS) {
                    for (id in appWidgetIds) {
                        app.repository.unbindPlacedWidget(id)
                        RenderCacheProvider.purge(context, id)
                    }
                    syncBackgroundSchedulers(context, app)
                }
            } catch (t: Throwable) {
                CrashLogStore.record("WidgetProvider.onDeleted", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.personal.padcraft.action.REFRESH_WIDGET"
        private const val GO_ASYNC_TIMEOUT_MS = 8_000L

        suspend fun renderWidgetBlocking(context: Context, appWidgetId: Int) {
            val app = context.applicationContext as PadCraftApp
            val manager = AppWidgetManager.getInstance(context)
            val placed = app.repository.getPlacedWidget(appWidgetId)
            val config = placed?.let { app.repository.getWidgetConfig(it.targetId) }
            if (placed == null || config == null) {
                manager.updateAppWidget(appWidgetId, WidgetBitmapRenderer.buildPlaceholderViews(context, appWidgetId))
                return
            }
            val weather = (config.spec as? WeatherSpec)?.let {
                app.repository.getWeatherEntry(it.lat, it.lon)
            }
            val rv = WidgetBitmapRenderer.buildDualRemoteViews(context, config, placed, weather)
            manager.updateAppWidget(appWidgetId, rv)
            PushedWidgetTracker.markPushed(appWidgetId)
            syncBackgroundSchedulers(context, app)
        }

        suspend fun renderAllForTemplate(context: Context, configId: String) {
            val app = context.applicationContext as PadCraftApp
            val instances = app.repository.getPlacedByTargetId(configId)
            for (placed in instances) {
                renderWidgetBlocking(context, placed.appWidgetId)
            }
        }

        suspend fun renderAllPlacedWidgets(context: Context) {
            val app = context.applicationContext as PadCraftApp
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PadCraftWidgetProvider::class.java))
            for (id in ids) {
                renderWidgetBlocking(context, id)
            }
        }

        suspend fun syncBackgroundSchedulers(context: Context, app: PadCraftApp) {
            val placed = app.repository.getPlacedWidgets()
            val configs = app.repository.getWidgetConfigs().associateBy { it.configId }
            val hasWeather = placed.any {
                it.kind == PlacedKind.WIDGET && configs[it.targetId]?.spec is WeatherSpec
            }
            WeatherSyncJob.syncSchedule(context, hasWeather)

            val hasCalendar = placed.any {
                if (it.kind != PlacedKind.WIDGET) return@any false
                val spec = configs[it.targetId]?.spec as? CalendarBatterySpec ?: return@any false
                spec.mode == CalendarBatteryMode.CALENDAR || spec.mode == CalendarBatteryMode.COMBINED
            }
            DayChangeReceiver.syncAlarm(context, hasCalendar)
        }
    }
}
