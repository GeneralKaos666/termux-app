package com.termux.app.ui.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.colorLabel
import com.termux.app.domain.appearance.colorToHex
import com.termux.app.ui.keys.QuickActionIcons

@Composable
internal fun ColorRow(
    label: String,
    color: Int,
    chevronTag: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Text(colorToHex(color), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RectangleShape)
                .background(Color(color)),
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = QuickActionIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(24.dp)
                .then(if (chevronTag != null) Modifier.testTag(chevronTag) else Modifier),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnsiSwatches(
    colors: TerminalColorSet,
    selectedIndex: Int? = null,
    onSelect: (Int) -> Unit,
) {
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.appearance_extended_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (index in 0 until 16) {
            val swatchColor = colors.ansi[index]
            val swatchSelected = index == selectedIndex
            val description = stringResource(
                R.string.appearance_color_ansi,
                index,
                colorToHex(swatchColor),
            )
            PaletteSwatch(
                color = swatchColor,
                description = description,
                tag = "ansi_swatch_$index",
                isSelected = swatchSelected,
                onClick = { onSelect(index) },
            )
        }
    }
}

/**
 * The collapsible 256-colour palette: 48dp swatches (0..255) that wrap to the screen width. Each
 * cell is just the swatch; the full verbose description of the last-tapped swatch is shown on the
 * line under the header, and the picker dialog repeats it. Tapping a swatch opens the colour
 * picker.
 *
 * A wrapping [FlowRow] replaces the old fixed 16-column lazy grid: at 16 columns a phone gave
 * ~18dp cells, below the minimum touch target, and a lazy grid nested in the screen's scroll
 * competed with it for the vertical gesture.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExtendedPalette(
    colors: TerminalColorSet,
    expanded: Boolean,
    selectedIndex: Int?,
    onToggle: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    Spacer(Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.appearance_section_extended),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = if (expanded) QuickActionIcons.ChevronDown else QuickActionIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (expanded) {
        val description = selectedIndex
            ?.let { "${colorLabel(it)} · ${colorToHex(colors.ansi[it])}" }
            ?: stringResource(R.string.appearance_extended_hint)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(INDEXED_COLOR_COUNT) { index ->
                val swatchColor = colors.ansi[index]
                PaletteSwatch(
                    color = swatchColor,
                    description = "${colorLabel(index)} · ${colorToHex(swatchColor)}",
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun PaletteSwatch(
    color: Int,
    description: String,
    onClick: () -> Unit,
    tag: String? = null,
    isSelected: Boolean? = null,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RectangleShape)
            .background(Color(color))
            .border(
                width = if (isSelected == true) 2.dp else 1.dp,
                color = if (isSelected == true) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RectangleShape,
            )
            .clickable(onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .semantics {
                contentDescription = description
                role = Role.Button
                isSelected?.let { selected = it }
            },
    )
}
