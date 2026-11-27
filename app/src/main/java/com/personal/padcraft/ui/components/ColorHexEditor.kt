package com.personal.padcraft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.personal.padcraft.data.storage.ColorHexParser

/** Pastel swatches shared by every color field (Mood palettes + neutrals). */
val PASTEL_SWATCHES: List<String> = listOf(
    "#FFBCE3FA", "#FFFFFDF7", "#FFFFD1C1", "#FFD8C7FF", "#FFDCEAD3", "#FFFAF6EB",
    "#FF1E2749", "#FF2F365F", "#FFFFE5EC", "#FFF7B2C4", "#FF7BC96F", "#FFFFD66B",
    "#FF3B4D6B", "#FF4A3531", "#FF3E5641", "#FFFFF9E6", "#CCFFFFFF", "#FFFFFFFF", "#00000000"
)

/**
 * Compact `#AARRGGBB` color editor: a row of swatches plus a hex text field.
 * [onChange] is only called with valid, normalized `#AARRGGBB` strings.
 */
@Composable
fun ColorHexEditor(
    label: String,
    hex: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Any? = null
) {
    // Reset the text when the edited object changes (another template/icon), even if it has
    // the same color: otherwise a half-typed invalid hex would stick across selections.
    // Not keyed on [hex] itself, which would wipe what the user is typing on every valid edit.
    var text by remember(resetKey) { mutableStateOf(hex) }
    LaunchedEffect(hex) {
        if (ColorHexParser.parseOrNull(text) != ColorHexParser.parseOrNull(hex)) text = hex
    }
    val current = ColorHexParser.parseOrNull(hex)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f, fill = false)
            )
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    text = input
                    ColorHexParser.parseOrNull(input)?.let { onChange(ColorHexParser.formatArgb(it)) }
                },
                isError = ColorHexParser.parseOrNull(text) == null,
                singleLine = true,
                modifier = Modifier.widthIn(min = 112.dp, max = 150.dp)
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PASTEL_SWATCHES.forEach { sw ->
                val argb = ColorHexParser.parse(sw)
                val selected = current == argb
                Row(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color(0x33000000),
                            shape = CircleShape
                        )
                        .clickable {
                            text = sw
                            onChange(sw)
                        }
                ) {}
            }
        }
    }
}
