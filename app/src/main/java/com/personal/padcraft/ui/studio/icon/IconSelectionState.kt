package com.personal.padcraft.ui.studio.icon

import com.personal.padcraft.data.model.CustomIconConfig

/**
 * Single-selection state container for Icon Studio: only one target app (`selectedIcon`) can be
 * active at any time so customizing an icon and pinning it always refer to the exact same app.
 */
data class IconSelectionState(
    val selectedIcon: CustomIconConfig? = null
) {
    fun selectApp(cfg: CustomIconConfig, allIcons: List<CustomIconConfig>): IconSelectionState {
        val resolved = allIcons.firstOrNull { it.iconId == cfg.iconId } ?: cfg
        return IconSelectionState(selectedIcon = resolved)
    }

    fun updateSelected(updated: CustomIconConfig): IconSelectionState =
        IconSelectionState(selectedIcon = updated)

    fun afterDeleteTemplate(
        deletedId: String,
        remainingTemplates: List<CustomIconConfig>
    ): IconSelectionState {
        val nextSelected = if (selectedIcon?.iconId == deletedId) {
            null
        } else {
            selectedIcon
        }
        return IconSelectionState(selectedIcon = nextSelected)
    }
}
