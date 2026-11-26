package com.personal.padcraft.system.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.domain.renderer.WidgetSizeResolver
import com.personal.padcraft.system.lifecycle.CrashLogStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives explicit `requestPinAppWidget` confirmation callbacks with `FLAG_MUTABLE`.
 * Binds `appWidgetId <-> targetId` in `placed.json` and immediately triggers rendering.
 */
class PinSuccessReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val kindName = intent.getStringExtra(EXTRA_KIND) ?: return
        val kind = runCatching { PlacedKind.valueOf(kindName) }.getOrNull() ?: return
        val targetId = intent.getStringExtra(EXTRA_TARGET_ID) ?: return
        val token = intent.getStringExtra(EXTRA_TOKEN)

        if (!token.isNullOrBlank()) {
            PendingPinStore.consume(token)
        }

        val app = context.applicationContext as PadCraftApp
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(8_000L) {
                    val manager = AppWidgetManager.getInstance(context)
                    val dims = WidgetSizeResolver.fromOptions(manager.getAppWidgetOptions(appWidgetId))
                    app.repository.bindPlacedWidget(
                        PlacedWidget(
                            appWidgetId = appWidgetId,
                            kind = kind,
                            targetId = targetId,
                            landWidthDp = dims.landWidthDp,
                            landHeightDp = dims.landHeightDp,
                            portWidthDp = dims.portWidthDp,
                            portHeightDp = dims.portHeightDp,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    when (kind) {
                        PlacedKind.WIDGET -> PadCraftWidgetProvider.renderWidgetBlocking(context, appWidgetId)
                        PlacedKind.ICON -> IconWidgetProvider.renderIconBlocking(context, appWidgetId)
                    }
                    if (!token.isNullOrBlank()) {
                        // The queue engine is not shared across threads: advance it on the main thread,
                        // where Studio's ON_RESUME fallback and the next requestPinAppWidget also run.
                        withContext(Dispatchers.Main) {
                            BatchPinCoordinator.notifyPinSuccess(token, appWidgetId)
                        }
                    }
                }
            } catch (t: Throwable) {
                CrashLogStore.record("PinSuccessReceiver.onReceive", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        const val EXTRA_KIND = "padcraft.extra.KIND"
        const val EXTRA_TARGET_ID = "padcraft.extra.TARGET_ID"
        const val EXTRA_TOKEN = "padcraft.extra.TOKEN"
    }
}
