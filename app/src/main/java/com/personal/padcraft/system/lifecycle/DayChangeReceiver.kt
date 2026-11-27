package com.personal.padcraft.system.lifecycle

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.domain.renderer.WidgetBitmapRenderer
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

/**
 * Redraws date-dependent widgets (Calendar, Countdown, Week Schedule, Habit Check — whose count
 * reads as 0 on a new day) on system TIME_SET / TIMEZONE_CHANGED broadcasts.
 */
class DayChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_TIME_CHANGED && action != Intent.ACTION_TIMEZONE_CHANGED) {
            return
        }
        handleDateChangeAsync(context, goAsync(), "DayChangeReceiver")
    }

    companion object {
        private const val REQUEST_CODE = 7002
        internal const val ACTION_MIDNIGHT = "com.personal.padcraft.ACTION_MIDNIGHT_REFRESH"

        fun syncAlarm(context: Context, enabled: Boolean) {
            runCatching {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val pi = PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE,
                    Intent(context, MidnightAlarmReceiver::class.java).setAction(ACTION_MIDNIGHT),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (!enabled) {
                    am.cancel(pi)
                    return
                }
                val nextMidnight = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 5)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                am.setWindow(AlarmManager.RTC, nextMidnight, 5 * 60 * 1000L, pi)
            }.onFailure { t ->
                CrashLogStore.record("DayChangeReceiver.syncAlarm", t)
            }
        }
    }
}

/**
 * Non-exported receiver triggered solely by PadCraft's own midnight [AlarmManager] PendingIntent.
 */
class MidnightAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DayChangeReceiver.ACTION_MIDNIGHT) return
        handleDateChangeAsync(context, goAsync(), "MidnightAlarmReceiver")
    }
}

private fun handleDateChangeAsync(
    context: Context,
    pendingResult: BroadcastReceiver.PendingResult,
    tag: String
) {
    val app = context.applicationContext as PadCraftApp
    app.appScope.launch {
        try {
            withTimeoutOrNull(8_000L) {
                val placed = app.repository.getPlacedWidgets()
                val configs = app.repository.getWidgetConfigs().associateBy { it.configId }
                var hasDaily = false
                for (p in placed) {
                    if (p.kind != PlacedKind.WIDGET) continue
                    val spec = configs[p.targetId]?.spec ?: continue
                    if (WidgetBitmapRenderer.needsDailyRefresh(spec)) {
                        hasDaily = true
                        runCatching {
                            PadCraftWidgetProvider.renderWidgetBlocking(context, p.appWidgetId)
                        }.onFailure {
                            CrashLogStore.record("$tag.widget/${p.appWidgetId}", it)
                        }
                    }
                }
                DayChangeReceiver.syncAlarm(context, hasDaily)
            }
        } catch (t: Throwable) {
            CrashLogStore.record("$tag.onReceive", t)
        } finally {
            runCatching { pendingResult.finish() }
        }
    }
}
