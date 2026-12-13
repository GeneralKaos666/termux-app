package com.termux.app.ui.appearance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.BubbleSize
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.KeycapStyle
import com.termux.app.domain.customization.LayoutLimits
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.MarginMode
import com.termux.app.domain.customization.PaletteTrigger
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.ui.sessions.SessionIcons

/** Layout tab: session bar, extra keys, terminal padding, palette trigger, and bubble size. */
@Composable
internal fun LayoutSection(
    layout: LayoutSettings,
    onChange: (LayoutSettings) -> Unit,
    targetKey: String? = null,
) {
    var confirmReset by remember { mutableStateOf(false) }
    var outlinePicker by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        TargetAnchor(targetKey, "leaf.layout.placement")
        TargetAnchor(targetKey, "leaf.layout.density")
        TargetAnchor(targetKey, "leaf.layout.actions")
        SectionTitle(stringResource(R.string.appearance_layout_session_bar))
        Text(
            text = stringResource(R.string.appearance_layout_placement),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            FilterChip(
                selected = layout.sessionBarPlacement == SessionBarPlacement.TOP,
                onClick = { onChange(layout.copy(sessionBarPlacement = SessionBarPlacement.TOP)) },
                label = { Text(stringResource(R.string.appearance_layout_top)) },
            )
            FilterChip(
                selected = layout.sessionBarPlacement == SessionBarPlacement.BOTTOM,
                onClick = { onChange(layout.copy(sessionBarPlacement = SessionBarPlacement.BOTTOM)) },
                label = { Text(stringResource(R.string.appearance_layout_bottom)) },
            )
        }

        Text(
            text = stringResource(R.string.appearance_layout_density),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            FilterChip(
                selected = layout.sessionBarDensity == SessionBarDensity.COMPACT,
                onClick = { onChange(layout.copy(sessionBarDensity = SessionBarDensity.COMPACT)) },
                label = { Text(stringResource(R.string.appearance_layout_compact)) },
            )
            FilterChip(
                selected = layout.sessionBarDensity == SessionBarDensity.REGULAR,
                onClick = { onChange(layout.copy(sessionBarDensity = SessionBarDensity.REGULAR)) },
                label = { Text(stringResource(R.string.appearance_layout_regular)) },
            )
        }

        Text(
            text = stringResource(R.string.appearance_layout_actions),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SessionAction.entries.forEach { action ->
            val selected = action in layout.visibleSessionActions
            val actionLabel = stringResource(action.labelRes())
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                FilterChip(
                    selected = selected,
                    onClick = {
                        val next = if (selected) {
                            layout.visibleSessionActions - action
                        } else {
                            layout.visibleSessionActions + action
                        }
                        onChange(layout.copy(visibleSessionActions = next))
                    },
                    label = { Text(actionLabel) },
                )
                if (selected) {
                    val index = layout.visibleSessionActions.indexOf(action)
                    IconButton(
                        onClick = { onChange(layout.copy(visibleSessionActions = layout.visibleSessionActions.moved(index, -1))) },
                        enabled = index > 0,
                    ) {
                        Icon(
                            SessionIcons.ChevronUp,
                            contentDescription = stringResource(
                                R.string.appearance_layout_move_up_action,
                                actionLabel,
                            ),
                        )
                    }
                    IconButton(
                        onClick = { onChange(layout.copy(visibleSessionActions = layout.visibleSessionActions.moved(index, 1))) },
                        enabled = index in 0 until layout.visibleSessionActions.lastIndex,
                    ) {
                        Icon(
                            SessionIcons.ChevronDown,
                            contentDescription = stringResource(
                                R.string.appearance_layout_move_down_action,
                                actionLabel,
                            ),
                        )
                    }
                }
            }
        }

        TargetAnchor(targetKey, "leaf.layout.extra_keys_scale")
        TargetAnchor(targetKey, "leaf.layout.keycap_style")
        TargetAnchor(targetKey, "leaf.layout.extra_keys_pages")
        SectionTitle(stringResource(R.string.appearance_layout_extra_keys))
        LabeledSlider(
            tag = "layout_extra_keys_scale",
            title = R.string.appearance_layout_scale,
            summary = R.string.appearance_layout_scale_summary,
            value = layout.extraKeysScalePercent,
            range = LayoutLimits.MIN_EXTRA_KEYS_SCALE..LayoutLimits.MAX_EXTRA_KEYS_SCALE,
        ) { onChange(layout.copy(extraKeysScalePercent = it)) }

        Text(
            text = stringResource(R.string.appearance_layout_keycap_style),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            KeycapStyle.entries.forEach { style ->
                FilterChip(
                    selected = layout.keycapStyle == style,
                    onClick = { onChange(layout.copy(keycapStyle = style)) },
                    label = { Text(stringResource(style.labelRes())) },
                )
            }
        }

        Text(
            text = stringResource(R.string.appearance_layout_pages),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            FilterChip(
                selected = layout.extraKeysPages == 1,
                onClick = { onChange(layout.copy(extraKeysPages = 1)) },
                label = { Text(stringResource(R.string.appearance_layout_one_page)) },
            )
            FilterChip(
                selected = layout.extraKeysPages == 2,
                onClick = { onChange(layout.copy(extraKeysPages = 2)) },
                label = { Text(stringResource(R.string.appearance_layout_two_pages)) },
            )
        }

        TargetAnchor(targetKey, "leaf.layout.margins")
        SectionTitle(stringResource(R.string.appearance_layout_margins))
        ChipRow {
            FilterChip(
                selected = layout.marginMode == MarginMode.FOLLOW_PROPERTIES,
                onClick = { onChange(layout.copy(marginMode = MarginMode.FOLLOW_PROPERTIES)) },
                label = { Text(stringResource(R.string.appearance_layout_follow_properties)) },
            )
            FilterChip(
                selected = layout.marginMode == MarginMode.OVERRIDE,
                onClick = { onChange(layout.copy(marginMode = MarginMode.OVERRIDE)) },
                label = { Text(stringResource(R.string.appearance_layout_override)) },
            )
        }
        if (layout.marginMode == MarginMode.OVERRIDE) {
            LabeledSlider(
                tag = "layout_margin_horizontal",
                title = R.string.appearance_layout_margin_horizontal,
                summary = R.string.appearance_layout_margin_horizontal_summary,
                value = layout.marginHorizontalDp ?: 0,
                range = 0..LayoutLimits.MAX_MARGIN_DP,
            ) { onChange(layout.copy(marginHorizontalDp = it)) }
            LabeledSlider(
                tag = "layout_margin_vertical",
                title = R.string.appearance_layout_margin_vertical,
                summary = R.string.appearance_layout_margin_vertical_summary,
                value = layout.marginVerticalDp ?: 0,
                range = 0..LayoutLimits.MAX_MARGIN_DP,
            ) { onChange(layout.copy(marginVerticalDp = it)) }
        }

        TargetAnchor(targetKey, "leaf.layout.palette_trigger")
        SectionTitle(stringResource(R.string.appearance_layout_palette))
        Text(
            text = stringResource(R.string.appearance_layout_palette_trigger),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            FilterChip(
                selected = layout.paletteTrigger == PaletteTrigger.SESSION_BAR,
                onClick = { onChange(layout.copy(paletteTrigger = PaletteTrigger.SESSION_BAR)) },
                label = { Text(stringResource(R.string.appearance_layout_palette_bar)) },
            )
            FilterChip(
                selected = layout.paletteTrigger == PaletteTrigger.HARDWARE_SHORTCUT,
                onClick = { onChange(layout.copy(paletteTrigger = PaletteTrigger.HARDWARE_SHORTCUT)) },
                label = { Text(stringResource(R.string.appearance_layout_palette_shortcut)) },
            )
            FilterChip(
                selected = layout.paletteTrigger == PaletteTrigger.BOTH,
                onClick = { onChange(layout.copy(paletteTrigger = PaletteTrigger.BOTH)) },
                label = { Text(stringResource(R.string.appearance_layout_palette_both)) },
            )
        }

        TargetAnchor(targetKey, "leaf.layout.bubble_size")
        Text(
            text = stringResource(R.string.appearance_layout_bubble),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            BubbleSize.entries.forEach { size ->
                FilterChip(
                    selected = layout.bubbleSize == size,
                    onClick = { onChange(layout.copy(bubbleSize = size)) },
                    label = { Text(stringResource(size.labelRes())) },
                )
            }
        }

        TargetAnchor(targetKey, "leaf.layout.handles")
        SectionTitle(stringResource(R.string.appearance_layout_corners))
        Text(
            text = stringResource(R.string.appearance_layout_corner_style),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            CornerStyle.entries.forEach { style ->
                FilterChip(
                    selected = layout.cornerStyle == style,
                    onClick = { onChange(layout.copy(cornerStyle = style)) },
                    label = { Text(stringResource(style.labelRes())) },
                )
            }
        }
        LabeledSlider(
            tag = "layout_corner_radius",
            title = R.string.appearance_layout_corner_radius,
            summary = R.string.appearance_layout_corner_radius_summary,
            value = layout.cornerRadiusDp,
            range = 0..LayoutLimits.MAX_CORNER_RADIUS_DP,
            unit = stringResource(R.string.appearance_unit_dp),
        ) { onChange(layout.copy(cornerRadiusDp = it)) }

        Text(
            text = stringResource(R.string.appearance_layout_outline_color),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            FilterChip(
                selected = layout.outlineColor == null,
                onClick = { onChange(layout.copy(outlineColor = null)) },
                label = { Text(stringResource(R.string.appearance_layout_outline_auto)) },
            )
            FilterChip(
                selected = layout.outlineColor != null,
                onClick = { outlinePicker = true },
                label = { Text(stringResource(R.string.appearance_layout_outline_custom)) },
            )
        }
        if (layout.outlineColor != null) {
            ColorRow(
                label = stringResource(R.string.appearance_layout_outline_color),
                color = layout.outlineColor,
            ) { outlinePicker = true }
        }
        Text(
            text = stringResource(R.string.appearance_layout_outline_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        LabeledSlider(
            tag = "layout_corner_transparency",
            title = R.string.appearance_layout_corner_transparency,
            summary = R.string.appearance_layout_corner_transparency_summary,
            value = layout.cornerTransparencyPercent,
            range = 0..LayoutLimits.MAX_CORNER_TRANSPARENCY_PERCENT,
        ) { onChange(layout.copy(cornerTransparencyPercent = it)) }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { confirmReset = true }) {
            Text(stringResource(R.string.appearance_layout_reset))
        }
        Spacer(Modifier.height(16.dp))
    }
    if (outlinePicker) {
        ColorPickerDialog(
            initialColor = layout.outlineColor ?: MaterialTheme.colorScheme.outlineVariant.toArgb(),
            title = stringResource(R.string.appearance_layout_outline_color),
            onDismiss = { outlinePicker = false },
            onConfirm = { picked ->
                outlinePicker = false
                onChange(layout.copy(outlineColor = picked))
            },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.appearance_reset_title)) },
            text = { Text(stringResource(R.string.appearance_reset_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onChange(LayoutSettings())
                }) { Text(stringResource(R.string.appearance_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.appearance_action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

private fun List<SessionAction>.moved(index: Int, delta: Int): List<SessionAction> {
    if (index !in indices) return this
    val target = (index + delta).coerceIn(indices)
    if (target == index) return this
    return toMutableList().also { it.add(target, it.removeAt(index)) }
}

private fun SessionAction.labelRes(): Int = when (this) {
    SessionAction.FLOAT -> R.string.appearance_layout_action_float
    SessionAction.PALETTE -> R.string.appearance_layout_action_palette
}

private fun KeycapStyle.labelRes(): Int = when (this) {
    KeycapStyle.FLAT -> R.string.appearance_layout_keycap_flat
    KeycapStyle.OUTLINED -> R.string.appearance_layout_keycap_outlined
    KeycapStyle.ELEVATED -> R.string.appearance_layout_keycap_elevated
    KeycapStyle.DIVIDED -> R.string.appearance_layout_keycap_divided
}

private fun BubbleSize.labelRes(): Int = when (this) {
    BubbleSize.SMALL -> R.string.appearance_layout_bubble_small
    BubbleSize.MEDIUM -> R.string.appearance_layout_bubble_medium
    BubbleSize.LARGE -> R.string.appearance_layout_bubble_large
}

private fun CornerStyle.labelRes(): Int = when (this) {
    CornerStyle.ROUNDED -> R.string.appearance_layout_corner_style_rounded
    CornerStyle.CUT -> R.string.appearance_layout_corner_style_cut
}
