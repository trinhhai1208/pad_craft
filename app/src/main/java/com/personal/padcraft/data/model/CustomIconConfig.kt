package com.personal.padcraft.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class IconStyle {
    @SerialName("AUTO_FRAME")
    AUTO_FRAME,

    @SerialName("DIE_CUT_STICKER")
    DIE_CUT_STICKER
}

@Serializable
data class CustomIconConfig(
    val iconId: String,
    val targetPackage: String,
    val targetActivity: String? = null,
    val targetAction: String? = null,
    val displayLabel: String,
    val showLabel: Boolean = true,
    val labelColorHex: String = "#FF3B4D6B",
    val style: IconStyle = IconStyle.AUTO_FRAME,
    val imageRef: String? = null,
    val bgColorHex: String = "#FFFFE5EC",
    val borderColorHex: String = "#E6FFFFFF",
    val cornerBadgeRef: String? = null,
    val cornerRadiusDp: Float = 18.0f,
    val updatedAt: Long = 0L
)
