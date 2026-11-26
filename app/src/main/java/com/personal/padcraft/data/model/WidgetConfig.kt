package com.personal.padcraft.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class DecorPattern {
    @SerialName("NONE")
    NONE,

    @SerialName("CLOUDS_AND_SPARKLES")
    CLOUDS_AND_SPARKLES,

    @SerialName("MEADOW_HILLS")
    MEADOW_HILLS,

    @SerialName("LEAF_CORNERS")
    LEAF_CORNERS,

    @SerialName("MOON_AND_STARS")
    MOON_AND_STARS
}

@Serializable
data class WidgetConfig(
    val configId: String,
    val name: String,
    val themeMoodId: String = "custom",
    val bgColorHex: String = "#FFBCE3FA",
    val bgGradientEndHex: String? = null,
    val borderColorHex: String = "#CCFFFFFF",
    val cornerRadiusDp: Float = 26.0f,
    val bgImagePath: String? = null,
    val stickerRef: String? = null,
    val decorPattern: DecorPattern = DecorPattern.NONE,
    val spec: WidgetSpec,
    val updatedAt: Long = 0L
)
