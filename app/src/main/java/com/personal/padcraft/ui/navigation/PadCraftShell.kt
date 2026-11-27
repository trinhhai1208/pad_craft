package com.personal.padcraft.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class StudioDestination(val label: String, val badge: String) {
    WIDGETS("Widgets", "W"),
    ICONS("Icons 1x1", "I"),
    WALLPAPER("Wallpaper", "P"),
    BACKUP("Backup", "Z"),
    HYPEROS("HyperOS", "H")
}

/**
 * Adaptive Tablet shell with Edge-to-Edge `safeDrawingPadding()`, top-center clearance for HyperOS
 * floating window 3-dot controls, and automatic 2-tab pane switching when opened in narrow
 * Split-Screen / Floating Window mode (`< 680.dp`).
 */
@Composable
fun PadCraftShell(
    current: StudioDestination,
    onSelect: (StudioDestination) -> Unit,
    centerPane: @Composable () -> Unit,
    inspectorPane: @Composable () -> Unit
) {
    var showInspectorInCompact by rememberSaveable(current.name) { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(top = 14.dp, bottom = 12.dp, start = 8.dp, end = 12.dp)
        ) {
            val isCompactWindow = maxWidth < 680.dp

            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "PadCraft",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    StudioDestination.entries.forEach { dest ->
                        NavigationRailItem(
                            selected = current == dest,
                            onClick = { onSelect(dest) },
                            icon = {
                                Box(
                                    modifier = Modifier
                                        .width(28.dp)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (current == dest) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dest.badge,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            },
                            label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                if (isCompactWindow) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !showInspectorInCompact,
                                onClick = { showInspectorInCompact = false },
                                label = { Text("Không gian chính / Xem trước") }
                            )
                            FilterChip(
                                selected = showInspectorInCompact,
                                onClick = { showInspectorInCompact = true },
                                label = { Text("Tùy chỉnh / Bổ sung") }
                            )
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (showInspectorInCompact) {
                                inspectorPane()
                            } else {
                                centerPane()
                            }
                        }
                    }
                } else {
                    // Center Canvas / Main Workspace
                    Column(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(16.dp)
                    ) {
                        centerPane()
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Right Inspector Column
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(16.dp)
                    ) {
                        inspectorPane()
                    }
                }
            }
        }
    }
}
