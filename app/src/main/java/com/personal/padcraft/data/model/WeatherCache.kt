package com.personal.padcraft.data.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class WeatherEntry(
    val temperatureC: Double,
    val weatherCode: Int,
    val updatedAt: Long
)

@Serializable
data class WeatherCache(
    val schemaVersion: Int = 1,
    val entries: Map<String, WeatherEntry> = emptyMap()
)

fun weatherLocationKey(lat: Double, lon: Double): String =
    String.format(Locale.US, "%.2f,%.2f", lat, lon)
