package com.personal.padcraft.data.network

import com.personal.padcraft.data.model.WeatherEntry
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

data class GeoCityResult(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String? = null,
    val admin1: String? = null
)

/**
 * Zero-dependency Open-Meteo Geocoding & Forecast client using [HttpURLConnection].
 */
object OpenMeteoClient {

    private const val TIMEOUT_MS = 8000

    fun searchCities(query: String): List<GeoCityResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val primary = fetchGeocode(trimmed)
        if (primary.isNotEmpty()) return primary
        val ascii = stripAccents(trimmed)
        return if (ascii != trimmed) fetchGeocode(ascii) else emptyList()
    }

    fun fetchCurrentWeather(lat: Double, lon: Double): WeatherEntry? {
        val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code"
        val body = httpGet(urlStr) ?: return null
        return runCatching {
            val root = JSONObject(body)
            val current = root.getJSONObject("current")
            WeatherEntry(
                temperatureC = current.getDouble("temperature_2m"),
                weatherCode = current.getInt("weather_code"),
                updatedAt = System.currentTimeMillis()
            )
        }.getOrNull()
    }

    private fun fetchGeocode(name: String): List<GeoCityResult> {
        val encoded = URLEncoder.encode(name, "UTF-8")
        val urlStr = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=vi&format=json"
        val body = httpGet(urlStr) ?: return emptyList()
        return runCatching {
            val root = JSONObject(body)
            val arr = root.optJSONArray("results") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        GeoCityResult(
                            name = obj.getString("name"),
                            latitude = obj.getDouble("latitude"),
                            longitude = obj.getDouble("longitude"),
                            country = obj.optString("country").takeIf { it.isNotBlank() },
                            admin1 = obj.optString("admin1").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun httpGet(urlStr: String): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun stripAccents(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
    }
}
