package com.personal.padcraft.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ThemeManifest(
    val schemaVersion: Int = 1,
    val createdAt: Long = 0L
)

@Serializable
data class VersionedList<T>(
    val schemaVersion: Int = 1,
    val items: List<T> = emptyList()
)
