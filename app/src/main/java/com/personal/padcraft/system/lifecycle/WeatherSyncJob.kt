package com.personal.padcraft.system.lifecycle

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.WeatherEntry
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.weatherLocationKey
import com.personal.padcraft.data.network.OpenMeteoClient
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import kotlinx.coroutines.launch

/**
 * Periodic 60-minute JobService that fetches unique Weather coordinates from `placed.json`
 * and updates `weather_cache.json`. Automatically scheduled/cancelled based on active widgets.
 */
class WeatherSyncJob : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext as PadCraftApp
        app.appScope.launch {
            var reschedule = false
            try {
                val placed = app.repository.getPlacedWidgets()
                val configs = app.repository.getWidgetConfigs().associateBy { it.configId }
                val uniqueCoords = LinkedHashMap<String, Pair<Double, Double>>()

                for (p in placed) {
                    if (p.kind != PlacedKind.WIDGET) continue
                    val spec = configs[p.targetId]?.spec as? WeatherSpec ?: continue
                    val key = weatherLocationKey(spec.lat, spec.lon)
                    uniqueCoords.putIfAbsent(key, spec.lat to spec.lon)
                }

                if (uniqueCoords.isNotEmpty()) {
                    val updates = LinkedHashMap<String, WeatherEntry>()
                    for ((key, coord) in uniqueCoords) {
                        val entry = OpenMeteoClient.fetchCurrentWeather(coord.first, coord.second)
                        if (entry != null) {
                            updates[key] = entry
                        } else {
                            reschedule = true
                        }
                    }
                    if (updates.isNotEmpty()) {
                        app.repository.putWeatherEntries(updates)
                        for (p in placed) {
                            if (p.kind == PlacedKind.WIDGET && configs[p.targetId]?.spec is WeatherSpec) {
                                runCatching {
                                    PadCraftWidgetProvider.renderWidgetBlocking(applicationContext, p.appWidgetId)
                                }.onFailure {
                                    CrashLogStore.record("WeatherSyncJob.render/${p.appWidgetId}", it)
                                }
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                CrashLogStore.record("WeatherSyncJob.onStartJob", t)
                reschedule = true
            } finally {
                runCatching { jobFinished(params, reschedule) }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true

    companion object {
        private const val JOB_ID = 7001
        private const val INTERVAL_MS = 60L * 60L * 1000L

        /**
         * Fetches one location immediately (city just picked / weather widget just pinned) so the
         * preview and the new widget do not show "--°C" until the first periodic run (up to 60 min).
         * Must be called off the main thread. Returns the fresh entry, or null when offline.
         */
        suspend fun refreshNow(app: PadCraftApp, lat: Double, lon: Double): WeatherEntry? {
            val entry = OpenMeteoClient.fetchCurrentWeather(lat, lon) ?: return null
            app.repository.putWeatherEntries(mapOf(weatherLocationKey(lat, lon) to entry))
            return entry
        }

        fun syncSchedule(context: Context, hasWeatherWidget: Boolean) {
            runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                if (!hasWeatherWidget) {
                    scheduler.cancel(JOB_ID)
                    return
                }
                if (scheduler.getPendingJob(JOB_ID) != null) return
                val info = JobInfo.Builder(JOB_ID, ComponentName(context, WeatherSyncJob::class.java))
                    .setPeriodic(INTERVAL_MS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build()
                scheduler.schedule(info)
            }.onFailure { t ->
                CrashLogStore.record("WeatherSyncJob.syncSchedule", t)
            }
        }
    }
}
