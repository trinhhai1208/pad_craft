package com.personal.padcraft.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PlacedKind {
    @SerialName("WIDGET")
    WIDGET,

    @SerialName("ICON")
    ICON
}

@Serializable
data class PlacedWidget(
    val appWidgetId: Int,
    val kind: PlacedKind = PlacedKind.WIDGET,
    val targetId: String,
    val landWidthDp: Int = 0,
    val landHeightDp: Int = 0,
    val portWidthDp: Int = 0,
    val portHeightDp: Int = 0,
    val updatedAt: Long = 0L
)
