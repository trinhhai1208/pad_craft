package com.personal.padcraft.system.lifecycle

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

/**
 * Redraws Calendar widgets at midnight and on TIME_SET / TIMEZONE_CHANGED.
 */
class DayChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as PadCraftApp
        val pendingResult = goAsync()
        app.appScope.launch {
            try {
                withTimeoutOrNull(8_000L) {
                    val placed = app.repository.getPlacedWidgets()
                    val configs = app.repository.getWidgetConfigs().associateBy { it.configId }
                    var hasCalendar = false
                    for (p in placed) {
                        if (p.kind != PlacedKind.WIDGET) continue
                        val spec = configs[p.targetId]?.spec as? CalendarBatterySpec ?: continue
                        if (spec.mode == CalendarBatteryMode.CALENDAR || spec.mode == CalendarBatteryMode.COMBINED) {
                            hasCalendar = true
                            runCatching {
                                PadCraftWidgetProvider.renderWidgetBlocking(context, p.appWidgetId)
                            }.onFailure {
                                CrashLogStore.record("DayChangeReceiver.widget/${p.appWidgetId}", it)
                            }
                        }
                    }
                    syncAlarm(context, hasCalendar)
                }
            } catch (t: Throwable) {
                CrashLogStore.record("DayChangeReceiver.onReceive", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        private const val REQUEST_CODE = 7002
        private const val ACTION_MIDNIGHT = "com.personal.padcraft.ACTION_MIDNIGHT_REFRESH"

        fun syncAlarm(context: Context, enabled: Boolean) {
            runCatching {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val pi = PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE,
                    Intent(context, DayChangeReceiver::class.java).setAction(ACTION_MIDNIGHT),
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
