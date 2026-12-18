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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.termux.app.domain.customization.PaletteTrigger
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.ui.studio.StudioTab

/** Test tags for the Studio entry cards on the Layout tab. */
internal object StudioEntryTags {
    const val SESSION_BAR = "layout_entry_session_bar"
    const val EXTRA_KEYS = "layout_entry_extra_keys"
}

private enum class LayoutCategory { SESSION_BAR, EXTRA_KEYS, PALETTE, BUBBLE, CORNERS }

private fun layoutCategoryFor(targetKey: String?): LayoutCategory? = when (targetKey) {
    "leaf.layout.placement", "leaf.layout.density" -> LayoutCategory.SESSION_BAR
    "leaf.layout.extra_keys_scale",
    "leaf.layout.keycap_style",
    "leaf.layout.extra_keys_pages",
    -> LayoutCategory.EXTRA_KEYS
    "leaf.layout.palette_trigger" -> LayoutCategory.PALETTE
    "leaf.layout.bubble_size" -> LayoutCategory.BUBBLE
    "leaf.layout.handles" -> LayoutCategory.CORNERS
    else -> null
}

/** Layout tab: session bar, extra keys, palette trigger, floating bubble size, and corners. */
@Composable
internal fun LayoutSection(
    layout: LayoutSettings,
    onChange: (LayoutSettings) -> Unit,
    targetKey: String? = null,
    onOpenStudio: (StudioTab) -> Unit = {},
    onReset: () -> Unit = { onChange(LayoutSettings()) },
) {
    val initialCategory = remember { layoutCategoryFor(targetKey) }
    var sessionBarExpanded by rememberSaveable {
        mutableStateOf(initialCategory == LayoutCategory.SESSION_BAR)
    }
    var extraKeysExpanded by rememberSaveable {
        mutableStateOf(initialCategory == LayoutCategory.EXTRA_KEYS)
    }
    var paletteExpanded by rememberSaveable {
        mutableStateOf(initialCategory == LayoutCategory.PALETTE)
    }
    var bubbleExpanded by rememberSaveable {
        mutableStateOf(initialCategory == LayoutCategory.BUBBLE)
    }
    var cornersExpanded by rememberSaveable {
        mutableStateOf(initialCategory == LayoutCategory.CORNERS)
    }
    var confirmReset by remember { mutableStateOf(false) }
    var outlinePicker by remember { mutableStateOf(false) }

    val placementLabel = stringResource(sessionBarPlacementLabelRes(layout.sessionBarPlacement))
    val densityLabel = stringResource(sessionBarDensityLabelRes(layout.sessionBarDensity))
    val sessionBarSummary = stringResource(
        R.string.appearance_summary_pair,
        placementLabel,
        densityLabel,
    )
    val keycapLabel = stringResource(keycapStyleLabelRes(layout.keycapStyle))
    val pagesLabel = stringResource(
        if (layout.extraKeysPages == 1) {
            R.string.appearance_summary_pages_one
        } else {
            R.string.appearance_summary_pages_two
        },
    )
    val extraKeysSummary = stringResource(
        R.string.appearance_summary_extra_keys,
        layout.extraKeysScalePercent,
        keycapLabel,
        pagesLabel,
    )
    val paletteSummary = stringResource(
        R.string.appearance_summary_palette,
        stringResource(paletteTriggerLabelRes(layout.paletteTrigger)),
    )
    val bubbleSummary = stringResource(bubbleSizeLabelRes(layout.bubbleSize))
    val cornersSummary = stringResource(
        R.string.appearance_summary_corners,
        stringResource(cornerStyleLabelRes(layout.cornerStyle)),
        layout.cornerRadiusDp,
        stringResource(R.string.appearance_unit_dp),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        TargetAnchor(targetKey, "leaf.layout.actions")
        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_session_bar),
            summary = sessionBarSummary,
            expanded = sessionBarExpanded,
            onToggle = { sessionBarExpanded = !sessionBarExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.layout.placement")
            TargetAnchor(targetKey, "leaf.layout.density")
            Text(
                text = stringResource(R.string.appearance_layout_placement),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EnumChipRow(
                entries = SessionBarPlacement.entries,
                selected = layout.sessionBarPlacement,
                onSelect = { onChange(layout.copy(sessionBarPlacement = it)) },
                labelRes = ::sessionBarPlacementLabelRes,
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
                labelRes = ::sessionBarDensityLabelRes,
            )
            Spacer(Modifier.height(8.dp))
            StudioEntryCard(
                title = stringResource(R.string.studio_session_bar_title),
                summary = stringResource(R.string.studio_session_bar_description),
                tag = StudioEntryTags.SESSION_BAR,
                onClick = { onOpenStudio(StudioTab.SESSION_BAR) },
            )
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_extra_keys),
            summary = extraKeysSummary,
            expanded = extraKeysExpanded,
            onToggle = { extraKeysExpanded = !extraKeysExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.layout.extra_keys_scale")
            TargetAnchor(targetKey, "leaf.layout.keycap_style")
            TargetAnchor(targetKey, "leaf.layout.extra_keys_pages")
            StudioEntryCard(
                title = stringResource(R.string.studio_extra_keys_title),
                summary = stringResource(R.string.studio_extra_keys_description),
                tag = StudioEntryTags.EXTRA_KEYS,
                onClick = { onOpenStudio(StudioTab.EXTRA_KEYS) },
            )
            Spacer(Modifier.height(8.dp))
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
                labelRes = ::keycapStyleLabelRes,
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
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_palette),
            summary = paletteSummary,
            expanded = paletteExpanded,
            onToggle = { paletteExpanded = !paletteExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.layout.palette_trigger")
            Text(
                text = stringResource(R.string.appearance_layout_palette_trigger),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EnumChipRow(
                entries = PaletteTrigger.entries,
                selected = layout.paletteTrigger,
                onSelect = { onChange(layout.copy(paletteTrigger = it)) },
                labelRes = ::paletteTriggerLabelRes,
            )
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_bubble),
            summary = bubbleSummary,
            expanded = bubbleExpanded,
            onToggle = { bubbleExpanded = !bubbleExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.layout.bubble_size")
            Text(
                text = stringResource(R.string.appearance_layout_bubble_size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EnumChipRow(
                entries = BubbleSize.entries,
                selected = layout.bubbleSize,
                onSelect = { onChange(layout.copy(bubbleSize = it)) },
                labelRes = ::bubbleSizeLabelRes,
            )
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_corners),
            summary = cornersSummary,
            expanded = cornersExpanded,
            onToggle = { cornersExpanded = !cornersExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.layout.handles")
            Text(
                text = stringResource(R.string.appearance_layout_corner_style),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EnumChipRow(
                entries = CornerStyle.entries,
                selected = layout.cornerStyle,
                onSelect = { onChange(layout.copy(cornerStyle = it)) },
                labelRes = ::cornerStyleLabelRes,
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
                    chevronTag = "appearance_layout_outline_chevron",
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
        }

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
            title = R.string.appearance_reset_layout_title,
            message = R.string.appearance_reset_layout_message,
            confirmLabel = R.string.appearance_reset_confirm,
            onConfirm = {
                confirmReset = false
                onReset()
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

private fun sessionBarPlacementLabelRes(placement: SessionBarPlacement): Int =
    if (placement == SessionBarPlacement.TOP) {
        R.string.appearance_layout_top
    } else {
        R.string.appearance_layout_bottom
    }

private fun sessionBarDensityLabelRes(density: SessionBarDensity): Int =
    if (density == SessionBarDensity.COMPACT) {
        R.string.appearance_layout_compact
    } else {
        R.string.appearance_layout_regular
    }

private fun keycapStyleLabelRes(style: KeycapStyle): Int = when (style) {
    KeycapStyle.FLAT -> R.string.appearance_layout_keycap_flat
    KeycapStyle.OUTLINED -> R.string.appearance_layout_keycap_outlined
    KeycapStyle.ELEVATED -> R.string.appearance_layout_keycap_elevated
    KeycapStyle.DIVIDED -> R.string.appearance_layout_keycap_divided
}

private fun paletteTriggerLabelRes(trigger: PaletteTrigger): Int = when (trigger) {
    PaletteTrigger.SESSION_BAR -> R.string.appearance_layout_palette_bar
    PaletteTrigger.HARDWARE_SHORTCUT -> R.string.appearance_layout_palette_shortcut
    PaletteTrigger.BOTH -> R.string.appearance_layout_palette_both
}

private fun bubbleSizeLabelRes(size: BubbleSize): Int = when (size) {
    BubbleSize.SMALL -> R.string.appearance_layout_bubble_small
    BubbleSize.MEDIUM -> R.string.appearance_layout_bubble_medium
    BubbleSize.LARGE -> R.string.appearance_layout_bubble_large
}

private fun cornerStyleLabelRes(style: CornerStyle): Int = when (style) {
    CornerStyle.ROUNDED -> R.string.appearance_layout_corner_style_rounded
    CornerStyle.CUT -> R.string.appearance_layout_corner_style_cut
}
