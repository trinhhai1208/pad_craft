package com.personal.padcraft.data.model

import kotlinx.serialization.json.Json

/**
 * Shared JSON serializer configured for forward-compatible schema evolution.
 */
object PadCraftJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }
}
