package com.personal.padcraft.system.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.domain.renderer.IconBitmapRenderer
import com.personal.padcraft.system.lifecycle.CrashLogStore
import com.personal.padcraft.ui.MainActivity
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class IconWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as PadCraftApp
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(8_000L) {
                    for (id in appWidgetIds) {
                        runCatching {
                            var placed = app.repository.getPlacedWidget(id)
                            if (placed == null) {
                                val pending = PendingPinStore.findMatchForNewId(PlacedKind.ICON, id)
                                if (pending != null) {
                                    placed = PlacedWidget(
                                        appWidgetId = id,
                                        kind = PlacedKind.ICON,
                                        targetId = pending.targetId,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                    app.repository.bindPlacedWidget(placed)
                                }
                            }
                            renderIconBlocking(context, id)
                        }.onFailure { t ->
                            CrashLogStore.record("IconWidgetProvider.onUpdate/$id", t)
                        }
                    }
                }
            } catch (t: Throwable) {
                CrashLogStore.record("IconWidgetProvider.onUpdate", t)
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
                withTimeoutOrNull(8_000L) {
                    for (id in appWidgetIds) {
                        app.repository.unbindPlacedWidget(id)
                        RenderCacheProvider.purge(context, id)
                    }
                }
            } catch (t: Throwable) {
                CrashLogStore.record("IconWidgetProvider.onDeleted", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        suspend fun renderIconBlocking(context: Context, appWidgetId: Int) {
            val app = context.applicationContext as PadCraftApp
            val manager = AppWidgetManager.getInstance(context)
            val placed = app.repository.getPlacedWidget(appWidgetId)
            val iconConfig = placed?.let { app.repository.getIconConfig(it.targetId) }
            if (iconConfig == null) {
                val fallbackCfg = CustomIconConfig(
                    iconId = "missing_$appWidgetId",
                    targetPackage = context.packageName,
                    displayLabel = "PadCraft"
                )
                val studioPi = PendingIntent.getActivity(
                    context,
                    appWidgetId,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val rv = IconBitmapRenderer.buildIconRemoteViews(context, appWidgetId, fallbackCfg, studioPi)
                manager.updateAppWidget(appWidgetId, rv)
                PushedWidgetTracker.markPushed(appWidgetId)
                return
            }
            val launchPi = createTargetLaunchPendingIntent(context, appWidgetId, iconConfig)
            val rv = IconBitmapRenderer.buildIconRemoteViews(context, appWidgetId, iconConfig, launchPi)
            manager.updateAppWidget(appWidgetId, rv)
            PushedWidgetTracker.markPushed(appWidgetId)
        }

        suspend fun renderAllForTemplate(context: Context, iconId: String): Int {
            val app = context.applicationContext as PadCraftApp
            val instances = app.repository.getPlacedByTargetId(iconId)
                .filter { it.kind == PlacedKind.ICON }
            for (placed in instances) {
                renderIconBlocking(context, placed.appWidgetId)
            }
            return instances.size
        }

        suspend fun renderAllPlacedIcons(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, IconWidgetProvider::class.java))
            for (id in ids) {
                renderIconBlocking(context, id)
            }
        }

        private fun createTargetLaunchPendingIntent(
            context: Context,
            appWidgetId: Int,
            config: CustomIconConfig
        ): PendingIntent {
            val pm = context.packageManager
            val actionIntent = if (!config.targetAction.isNullOrBlank()) {
                Intent(config.targetAction).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            } else null

            val explicitIntent = if (actionIntent == null && !config.targetActivity.isNullOrBlank()) {
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    component = ComponentName(config.targetPackage, config.targetActivity)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                }
            } else null

            val resolvedIntent = when {
                actionIntent != null && pm.resolveActivity(actionIntent, 0) != null -> actionIntent
                actionIntent != null && config.targetAction == android.provider.Settings.ACTION_NIGHT_DISPLAY_SETTINGS ->
                    Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)
                        .takeIf { pm.resolveActivity(it, 0) != null }
                        ?.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
                        ?: Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                actionIntent != null -> Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                explicitIntent != null && pm.resolveActivity(explicitIntent, 0) != null -> explicitIntent
                else -> pm.getLaunchIntentForPackage(config.targetPackage)?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                } ?: Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            }

            return PendingIntent.getActivity(
                context,
                appWidgetId,
                resolvedIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
