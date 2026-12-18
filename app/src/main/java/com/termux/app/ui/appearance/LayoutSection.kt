package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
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
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.ui.studio.StudioTab

/** Test tags for the Studio entry cards on the Layout tab. */
internal object StudioEntryTags {
    const val SESSION_BAR = "layout_entry_session_bar"
    const val EXTRA_KEYS = "layout_entry_extra_keys"
}

/** Layout tab: session bar, extra keys, terminal padding, palette trigger, and bubble size. */
@Composable
internal fun LayoutSection(
    layout: LayoutSettings,
    onChange: (LayoutSettings) -> Unit,
    targetKey: String? = null,
    onOpenStudio: (StudioTab) -> Unit = {},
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
        SectionTitle(stringResource(R.string.appearance_layout_session_bar))
        Text(
            text = stringResource(R.string.appearance_layout_placement),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnumChipRow(
            entries = SessionBarPlacement.entries,
            selected = layout.sessionBarPlacement,
            onSelect = { onChange(layout.copy(sessionBarPlacement = it)) },
            labelRes = { placement ->
                if (placement == SessionBarPlacement.TOP) {
                    R.string.appearance_layout_top
                } else {
                    R.string.appearance_layout_bottom
                }
            },
        )

        Text(
            text = stringResource(R.string.appearance_layout_density),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnumChipRow(
            entries = SessionBarDensity.entries,
            selected = layout.sessionBarDensity,
            onSelect = { onChange(layout.copy(sessionBarDensity = it)) },
            labelRes = { density ->
                if (density == SessionBarDensity.COMPACT) {
                    R.string.appearance_layout_compact
                } else {
                    R.string.appearance_layout_regular
                }
            },
        )

        TargetAnchor(targetKey, "leaf.layout.actions")
        StudioEntryCard(
            title = stringResource(R.string.studio_session_bar_title),
            summary = stringResource(R.string.studio_session_bar_description),
            tag = StudioEntryTags.SESSION_BAR,
            onClick = { onOpenStudio(StudioTab.SESSION_BAR) },
        )
        Spacer(Modifier.height(8.dp))
        StudioEntryCard(
            title = stringResource(R.string.studio_extra_keys_title),
            summary = stringResource(R.string.studio_extra_keys_description),
            tag = StudioEntryTags.EXTRA_KEYS,
            onClick = { onOpenStudio(StudioTab.EXTRA_KEYS) },
        )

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
        EnumChipRow(
            entries = KeycapStyle.entries,
            selected = layout.keycapStyle,
            onSelect = { onChange(layout.copy(keycapStyle = it)) },
            labelRes = KeycapStyle::labelRes,
        )

        Text(
            text = stringResource(R.string.appearance_layout_pages),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow {
            ChoiceChip(
                label = R.string.appearance_layout_one_page,
                selected = layout.extraKeysPages == 1,
            ) { onChange(layout.copy(extraKeysPages = 1)) }
            ChoiceChip(
                label = R.string.appearance_layout_two_pages,
                selected = layout.extraKeysPages == 2,
            ) { onChange(layout.copy(extraKeysPages = 2)) }
        }

        TargetAnchor(targetKey, "leaf.layout.margins")
        SectionTitle(stringResource(R.string.appearance_layout_margins))
        EnumChipRow(
            entries = MarginMode.entries,
            selected = layout.marginMode,
            onSelect = { onChange(layout.copy(marginMode = it)) },
            labelRes = { mode ->
                if (mode == MarginMode.FOLLOW_PROPERTIES) {
                    R.string.appearance_layout_follow_properties
                } else {
                    R.string.appearance_layout_override
                }
            },
        )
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
        EnumChipRow(
            entries = PaletteTrigger.entries,
            selected = layout.paletteTrigger,
            onSelect = { onChange(layout.copy(paletteTrigger = it)) },
            labelRes = { trigger ->
                when (trigger) {
                    PaletteTrigger.SESSION_BAR -> R.string.appearance_layout_palette_bar
                    PaletteTrigger.HARDWARE_SHORTCUT -> R.string.appearance_layout_palette_shortcut
                    PaletteTrigger.BOTH -> R.string.appearance_layout_palette_both
                }
            },
        )

        TargetAnchor(targetKey, "leaf.layout.bubble_size")
        Text(
            text = stringResource(R.string.appearance_layout_bubble),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnumChipRow(
            entries = BubbleSize.entries,
            selected = layout.bubbleSize,
            onSelect = { onChange(layout.copy(bubbleSize = it)) },
            labelRes = BubbleSize::labelRes,
        )

        TargetAnchor(targetKey, "leaf.layout.handles")
        SectionTitle(stringResource(R.string.appearance_layout_corners))
        Text(
            text = stringResource(R.string.appearance_layout_corner_style),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnumChipRow(
            entries = CornerStyle.entries,
            selected = layout.cornerStyle,
            onSelect = { onChange(layout.copy(cornerStyle = it)) },
            labelRes = CornerStyle::labelRes,
        )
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
            ChoiceChip(
                label = R.string.appearance_layout_outline_auto,
                selected = layout.outlineColor == null,
            ) { onChange(layout.copy(outlineColor = null)) }
            ChoiceChip(
                label = R.string.appearance_layout_outline_custom,
                selected = layout.outlineColor != null,
                onClick = { outlinePicker = true },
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

        AppearanceResetButton(R.string.appearance_layout_reset) { confirmReset = true }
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
        AppearanceConfirmDialog(
            title = R.string.appearance_reset_title,
            message = R.string.appearance_reset_message,
            confirmLabel = R.string.appearance_reset_confirm,
            onConfirm = {
                confirmReset = false
                onChange(LayoutSettings())
            },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun StudioEntryCard(
    title: String,
    summary: String,
    tag: String,
    onClick: () -> Unit,
) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
