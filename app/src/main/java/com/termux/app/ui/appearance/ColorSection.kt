package com.termux.app.ui.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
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
    modifier: Modifier = Modifier,
    chevronTag: String? = null,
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
        Text(
            text = colorToHex(color),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(color))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(6.dp),
                ),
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
    val selected = selectedIndex?.takeIf { it in 0 until 16 }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (selected != null) {
                "${colorLabel(selected)} · ${colorToHex(colors.ansi[selected])}"
            } else {
                stringResource(R.string.appearance_extended_hint)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
        listOf(
            R.string.appearance_ansi_normal to 0..7,
            R.string.appearance_ansi_bright to 8..15,
        ).forEach { (labelRes, range) ->
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (index in range) {
                    val swatchColor = colors.ansi[index]
                    val swatchSelected = index == selected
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
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
internal fun PaletteEntryRow(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .testTag(AppearanceTags.PALETTE_OPEN),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.appearance_section_extended),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = QuickActionIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The 256-colour palette in a scrollable dialog: a large selected-colour preview and three range
 * groups replace the old wall of swatches. Tapping a swatch inspects it; Edit colour opens the
 * picker for the inspected entry.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Palette256Dialog(
    colors: TerminalColorSet,
    selectedIndex: Int?,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    var inspected by remember(selectedIndex) {
        mutableIntStateOf((selectedIndex ?: 0).coerceIn(0, INDEXED_COLOR_COUNT - 1))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(AppearanceTags.PALETTE_DIALOG),
        title = { Text(stringResource(R.string.appearance_palette_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(colors.ansi[inspected]))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(10.dp),
                            ),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = colorLabel(inspected),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = colorToHex(colors.ansi[inspected]),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.appearance_palette_pick_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                listOf(
                    R.string.appearance_palette_range_system to 0..15,
                    R.string.appearance_palette_range_cube to 16..231,
                    R.string.appearance_palette_range_gray to 232..255,
                ).forEach { (labelRes, range) ->
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        range.forEach { index ->
                            val swatchColor = colors.ansi[index]
                            PaletteSwatch(
                                color = swatchColor,
                                description = "${colorLabel(index)} · ${colorToHex(swatchColor)}",
                                tag = "palette_swatch_$index",
                                isSelected = index == inspected,
                                onClick = { inspected = index },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelect(inspected) }) {
                Text(stringResource(R.string.appearance_palette_edit))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.appearance_action_cancel))
            }
        },
    )
}

@Composable
private fun PaletteSwatch(
    color: Int,
    description: String,
    onClick: () -> Unit,
    tag: String? = null,
    size: Dp = 48.dp,
    isSelected: Boolean? = null,
) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Color(color))
            .border(
                width = if (isSelected == true) 3.dp else 1.dp,
                color = if (isSelected == true) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = shape,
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
