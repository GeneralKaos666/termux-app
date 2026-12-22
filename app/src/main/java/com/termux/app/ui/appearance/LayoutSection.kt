package com.termux.app.ui.appearance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.termux.app.ui.keys.QuickActionIcons

private enum class LayoutCategory { SESSION_BAR, EXTRA_KEYS, PALETTE, BUBBLE, CORNERS }

private fun layoutCategoryFor(targetKey: String?): LayoutCategory? = when (targetKey) {
    "leaf.layout.placement", "leaf.layout.density" -> LayoutCategory.SESSION_BAR
    "leaf.layout.extra_keys_scale",
    "leaf.layout.keycap_style",
    "leaf.layout.extra_keys_pages",
    "leaf.layout.extra_keys_handle",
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
    onReset: () -> Unit = { onChange(LayoutSettings()) },
    showExtraKeysHandle: Boolean = true,
    onShowExtraKeysHandleChange: (Boolean) -> Unit = {},
    applied: LayoutSettings? = null,
    appliedShowExtraKeysHandle: Boolean? = null,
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
    val sessionBarChanged = applied?.let {
        layout.sessionBarPlacement != it.sessionBarPlacement ||
            layout.sessionBarDensity != it.sessionBarDensity
    } == true
    val extraKeysChanged = applied?.let {
        layout.extraKeysScalePercent != it.extraKeysScalePercent ||
            layout.keycapStyle != it.keycapStyle ||
            layout.extraKeysPages != it.extraKeysPages
    } == true || (appliedShowExtraKeysHandle?.let { it != showExtraKeysHandle } == true)
    val paletteChanged = applied?.let { layout.paletteTrigger != it.paletteTrigger } == true
    val bubbleChanged = applied?.let { layout.bubbleSize != it.bubbleSize } == true
    val cornersChanged = applied?.let {
        layout.cornerStyle != it.cornerStyle ||
            layout.cornerRadiusDp != it.cornerRadiusDp ||
            layout.outlineColor != it.outlineColor ||
            layout.cornerTransparencyPercent != it.cornerTransparencyPercent
    } == true

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        TargetAnchor(targetKey, "leaf.layout.actions")
        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_session_bar),
            summary = sessionBarSummary,
            expanded = sessionBarExpanded,
            onToggle = { sessionBarExpanded = !sessionBarExpanded },
            changed = sessionBarChanged,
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
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_extra_keys),
            summary = extraKeysSummary,
            expanded = extraKeysExpanded,
            onToggle = { extraKeysExpanded = !extraKeysExpanded },
            changed = extraKeysChanged,
        ) {
            TargetAnchor(targetKey, "leaf.layout.extra_keys_scale")
            TargetAnchor(targetKey, "leaf.layout.keycap_style")
            TargetAnchor(targetKey, "leaf.layout.extra_keys_pages")
            TargetAnchor(targetKey, "leaf.layout.extra_keys_handle")
            LabeledSlider(
                tag = "layout_extra_keys_scale",
                title = R.string.appearance_layout_scale,
                value = layout.extraKeysScalePercent,
                range = LayoutLimits.MIN_EXTRA_KEYS_SCALE..LayoutLimits.MAX_EXTRA_KEYS_SCALE,
                unit = stringResource(R.string.studio_unit_percent),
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
            Spacer(Modifier.height(8.dp))
            ToggleRow(
                title = R.string.appearance_layout_extra_keys_handle,
                summary = if (showExtraKeysHandle) {
                    R.string.appearance_layout_extra_keys_handle_on
                } else {
                    R.string.appearance_layout_extra_keys_handle_off
                },
                checked = showExtraKeysHandle,
                tag = "layout_extra_keys_handle",
                onChange = onShowExtraKeysHandleChange,
            )
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_layout_palette),
            summary = paletteSummary,
            expanded = paletteExpanded,
            onToggle = { paletteExpanded = !paletteExpanded },
            changed = paletteChanged,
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
            changed = bubbleChanged,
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
            changed = cornersChanged,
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


/** A fixed schematic preview reflecting the staged session bar, keys, bubble and corner styles. */
@Composable
internal fun LayoutPreview(
    layout: LayoutSettings,
    showExtraKeysHandle: Boolean,
    modifier: Modifier = Modifier,
) {
    val previewShape = if (layout.cornerStyle == CornerStyle.CUT) {
        CutCornerShape((layout.cornerRadiusDp * 0.6f).dp)
    } else {
        RoundedCornerShape(layout.cornerRadiusDp.coerceAtMost(24).dp)
    }
    val innerShape = RoundedCornerShape(10.dp)
    val alpha = (1f - layout.cornerTransparencyPercent / 100f).coerceIn(0.18f, 0.92f)
    val outline = layout.outlineColor?.let(::Color) ?: MaterialTheme.colorScheme.outline
    val barColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = alpha)
    val barShape = if (layout.cornerStyle == CornerStyle.CUT) {
        CutCornerShape(minOf(layout.cornerRadiusDp, 12).dp)
    } else {
        RoundedCornerShape(minOf(layout.cornerRadiusDp, 12).dp)
    }
    val keyHeight = (10 + layout.extraKeysScalePercent / 10f).dp
    val bubbleSize = when (layout.bubbleSize) {
        BubbleSize.SMALL -> 14.dp
        BubbleSize.MEDIUM -> 22.dp
        BubbleSize.LARGE -> 30.dp
    }
    val description = stringResource(R.string.appearance_preview_layout_label)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(164.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .testTag(AppearanceTags.PREVIEW_LAYOUT)
            .semantics {
                contentDescription = description
            }
            .padding(10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, outline.copy(alpha = 0.8f), innerShape),
        ) {
            if (layout.sessionBarPlacement == SessionBarPlacement.TOP) {
                PreviewSessionBar(layout, barColor, barShape, outline)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    PreviewTextLine(0.78f)
                    PreviewTextLine(0.54f)
                    PreviewTextLine(0.66f)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(2) { rowIndex ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("layout_preview_key_row_$rowIndex"),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            repeat(if (rowIndex == 0) 5 else 4) {
                                PreviewKeycap(
                                    modifier = Modifier.weight(1f),
                                    style = layout.keycapStyle,
                                    height = keyHeight,
                                    shape = shapeForCorner(layout, barShape),
                                    outline = outline,
                                )
                            }
                        }
                    }
                }
                PreviewPageDotsPill(
                    pageCount = layout.extraKeysPages + 1,
                    showHideChevron = showExtraKeysHandle,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-6).dp)
                        .testTag("layout_preview_page_dots"),
                )
            }
            if (layout.sessionBarPlacement != SessionBarPlacement.TOP) {
                PreviewSessionBar(layout, barColor, barShape, outline)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .size(bubbleSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                .border(1.dp, outline, CircleShape),
        )
    }
}

/** The page-dots pill that overlays the expanded extra keys; includes the hide chevron when enabled. */
@Composable
private fun PreviewPageDotsPill(
    pageCount: Int,
    showHideChevron: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            Box(
                modifier = Modifier
                    .size(if (index == 0) 5.dp else 4.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        },
                    ),
            )
        }
        if (showHideChevron) {
            Icon(
                imageVector = QuickActionIcons.ChevronDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(10.dp),
            )
        }
    }
}

private fun shapeForCorner(layout: LayoutSettings, fallback: androidx.compose.ui.graphics.Shape) =
    if (layout.cornerStyle == CornerStyle.CUT) {
        CutCornerShape(minOf(layout.cornerRadiusDp, 8).dp)
    } else {
        RoundedCornerShape(minOf(layout.cornerRadiusDp, 10).dp)
    }.takeIf { layout.cornerRadiusDp > 0 } ?: fallback

@Composable
private fun PreviewSessionBar(
    layout: LayoutSettings,
    color: Color,
    shape: androidx.compose.ui.graphics.Shape,
    outline: Color,
) {
    val height = if (layout.sessionBarDensity == SessionBarDensity.COMPACT) 24.dp else 32.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .height(height)
            .clip(shape)
            .background(color)
            .border(1.dp, outline.copy(alpha = 0.7f), shape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .width(if (index == 0) 26.dp else 16.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(
                            alpha = if (index == 0) 0.9f else 0.45f,
                        ),
                    ),
            )
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun PreviewKeycap(
    modifier: Modifier,
    style: KeycapStyle,
    height: androidx.compose.ui.unit.Dp,
    shape: androidx.compose.ui.graphics.Shape,
    outline: Color,
) {
    val border = when (style) {
        KeycapStyle.OUTLINED -> BorderStroke(1.dp, outline)
        KeycapStyle.DIVIDED -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    }
    Surface(
        modifier = modifier.height(height),
        shape = shape,
        color = when (style) {
            KeycapStyle.FLAT -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            KeycapStyle.OUTLINED -> Color.Transparent
            KeycapStyle.ELEVATED -> MaterialTheme.colorScheme.surfaceContainerHighest
            KeycapStyle.DIVIDED -> MaterialTheme.colorScheme.surfaceVariant
        },
        border = border,
        tonalElevation = if (style == KeycapStyle.ELEVATED) 2.dp else 0.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(10.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)),
            )
        }
    }
}

@Composable
private fun PreviewTextLine(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth(fraction)
            .height(5.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
    )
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
