package com.personal.padcraft.system.lifecycle

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.system.widget.IconWidgetProvider
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import com.personal.padcraft.system.widget.RenderCacheProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reconciles `placed.json` against `AppWidgetManager.getAppWidgetIds()` after device reboot
 * or APK update, purges stale render cache, and re-pushes active widgets/icons & schedulers.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val app = context.applicationContext as PadCraftApp
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(8_000L) {
                    val manager = AppWidgetManager.getInstance(context)
                    val widgetIds = manager.getAppWidgetIds(
                        ComponentName(context, PadCraftWidgetProvider::class.java)
                    ).toSet()
                    val iconIds = manager.getAppWidgetIds(
                        ComponentName(context, IconWidgetProvider::class.java)
                    ).toSet()

                    val removed = app.repository.reconcile(widgetIds, iconIds)
                    for (id in removed) {
                        RenderCacheProvider.purge(context, id)
                    }

                    for (id in widgetIds) {
                        runCatching { PadCraftWidgetProvider.renderWidgetBlocking(context, id) }
                            .onFailure { CrashLogStore.record("BootReceiver.widget/$id", it) }
                    }
                    for (id in iconIds) {
                        runCatching { IconWidgetProvider.renderIconBlocking(context, id) }
                            .onFailure { CrashLogStore.record("BootReceiver.icon/$id", it) }
                    }
                    PadCraftWidgetProvider.syncBackgroundSchedulers(context, app)
                }
            } catch (t: Throwable) {
                CrashLogStore.record("BootReceiver.onReceive", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
