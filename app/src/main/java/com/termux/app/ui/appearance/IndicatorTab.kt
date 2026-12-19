package com.termux.app.ui.appearance

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.indicator.IndicatorAnchor
import com.termux.app.domain.customization.indicator.IndicatorEvent
import com.termux.app.domain.customization.indicator.IndicatorLimits
import com.termux.app.domain.customization.indicator.IndicatorPayload
import com.termux.app.domain.customization.indicator.IndicatorSettings
import com.termux.app.ui.indicator.SessionIndicatorOverlay
import com.termux.app.ui.indicator.SessionIndicatorState
import com.termux.shared.termux.TermuxConstants

/** Test tags for the Appearance -> Indicator tab controls. */
object IndicatorTags {
    const val PREVIEW = "indicator_preview"
    const val SHOW = "indicator_show"
    const val LEGACY_OFF = "indicator_legacy_off"
    const val TEMPLATE = "indicator_template"
    const val TOKEN_PREFIX = "indicator_token_"
    const val TRIGGER_PREFIX = "indicator_trigger_"
    const val ANCHOR_PREFIX = "indicator_anchor_"
    const val OFFSET_X = "indicator_offset_x"
    const val OFFSET_Y = "indicator_offset_y"
    const val MAX_WIDTH = "indicator_max_width"
    const val TEXT_SIZE = "indicator_text_size"
    const val PADDING_H = "indicator_padding_h"
    const val PADDING_V = "indicator_padding_v"
    const val OPACITY = "indicator_opacity"
    const val CORNER_RADIUS = "indicator_corner_radius"
    const val BORDER_WIDTH = "indicator_border_width"
    const val DURATION = "indicator_duration"
    const val BACKGROUND_FOLLOW = "indicator_background_follow"
    const val BACKGROUND_CUSTOM = "indicator_background_custom"
    const val TEXT_FOLLOW = "indicator_text_follow"
    const val TEXT_CUSTOM = "indicator_text_custom"
    const val BORDER_COLOR = "indicator_border_color"
    const val BORDER_FOLLOW = "indicator_border_follow"
    const val BORDER_CUSTOM = "indicator_border_custom"
    const val SHADOW = "indicator_shadow"
    const val ANIMATE = "indicator_animate"
    const val RESET = "indicator_reset"
}

private data class IndicatorToken(val name: String, @StringRes val labelRes: Int) {
    val token: String get() = "{$name}"
}

private val INDICATOR_TOKENS = listOf(
    IndicatorToken("index", R.string.appearance_indicator_token_index),
    IndicatorToken("id", R.string.appearance_indicator_token_id),
    IndicatorToken("name", R.string.appearance_indicator_token_name),
    IndicatorToken("title", R.string.appearance_indicator_token_title),
    IndicatorToken("cwd", R.string.appearance_indicator_token_cwd),
    IndicatorToken("count", R.string.appearance_indicator_token_count),
    IndicatorToken("event", R.string.appearance_indicator_token_event),
    IndicatorToken("time", R.string.appearance_indicator_token_time),
)

/**
 * The Indicator tab: live preview, trigger switches, template content, anchor/offsets and look
 * controls, all staged through [onChange]. When [legacyMasterOff] the property has already turned
 * the indicator off, so a notice explains why every control is disabled.
 */
@Composable
internal fun IndicatorTab(
    settings: IndicatorSettings,
    onChange: (IndicatorSettings) -> Unit,
    legacyMasterOff: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val controlsEnabled = !legacyMasterOff
    var backgroundPicker by remember { mutableStateOf(false) }
    var textPicker by remember { mutableStateOf(false) }
    var borderPicker by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val previewName = stringResource(R.string.appearance_indicator_preview_name)
    val previewTitle = stringResource(R.string.appearance_indicator_preview_title)
    val previewPayload = remember(previewName, previewTitle) {
        IndicatorPayload(
            index = 1,
            id = 1,
            count = 2,
            name = previewName,
            title = previewTitle,
            cwd = TermuxConstants.TERMUX_HOME_DIR_PATH,
            event = IndicatorEvent.SWITCH,
            timestampMs = System.currentTimeMillis(),
        )
    }
    val previewState = remember(previewPayload) {
        SessionIndicatorState().apply { show(previewPayload) }
    }
    val themeBackground = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    val themeText = MaterialTheme.colorScheme.onSurface.toArgb()
    val themeBorder = MaterialTheme.colorScheme.outlineVariant.toArgb()
    val dpUnit = stringResource(R.string.appearance_unit_dp)
    val msUnit = stringResource(R.string.appearance_unit_ms)
    val spUnit = stringResource(R.string.studio_unit_sp)
    val percentUnit = stringResource(R.string.studio_unit_percent)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        SectionTitle(stringResource(R.string.appearance_indicator_section_preview))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(MaterialTheme.colorScheme.background)
                .testTag(IndicatorTags.PREVIEW),
        ) {
            SessionIndicatorOverlay(
                state = previewState,
                modifier = Modifier.fillMaxSize(),
                settings = settings,
                animationsEnabled = false,
                autoDismiss = false,
                useWindowInsets = false,
            )
        }

        SectionTitle(stringResource(R.string.appearance_indicator_section_triggers))
        if (legacyMasterOff) {
            Text(
                text = stringResource(R.string.appearance_indicator_legacy_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag(IndicatorTags.LEGACY_OFF),
            )
        }
        ToggleRow(
            title = R.string.appearance_indicator_show,
            summary = R.string.appearance_indicator_show_summary,
            checked = settings.enabled,
            tag = IndicatorTags.SHOW,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(enabled = it)) }
        ToggleRow(
            title = R.string.appearance_indicator_trigger_switch,
            summary = R.string.appearance_indicator_trigger_switch_summary,
            checked = settings.triggers.switch,
            tag = IndicatorTags.TRIGGER_PREFIX + "switch",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(triggers = settings.triggers.copy(switch = it))) }
        ToggleRow(
            title = R.string.appearance_indicator_trigger_created,
            summary = R.string.appearance_indicator_trigger_created_summary,
            checked = settings.triggers.created,
            tag = IndicatorTags.TRIGGER_PREFIX + "created",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(triggers = settings.triggers.copy(created = it))) }
        ToggleRow(
            title = R.string.appearance_indicator_trigger_closed,
            summary = R.string.appearance_indicator_trigger_closed_summary,
            checked = settings.triggers.closed,
            tag = IndicatorTags.TRIGGER_PREFIX + "closed",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(triggers = settings.triggers.copy(closed = it))) }
        ToggleRow(
            title = R.string.appearance_indicator_trigger_exited,
            summary = R.string.appearance_indicator_trigger_exited_summary,
            checked = settings.triggers.exited,
            tag = IndicatorTags.TRIGGER_PREFIX + "exited",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(triggers = settings.triggers.copy(exited = it))) }
        ToggleRow(
            title = R.string.appearance_indicator_trigger_title_changed,
            summary = R.string.appearance_indicator_trigger_title_changed_summary,
            checked = settings.triggers.titleChanged,
            tag = IndicatorTags.TRIGGER_PREFIX + "title_changed",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(triggers = settings.triggers.copy(titleChanged = it))) }
        ToggleRow(
            title = R.string.appearance_indicator_trigger_bell,
            summary = R.string.appearance_indicator_trigger_bell_summary,
            checked = settings.triggers.bell,
            tag = IndicatorTags.TRIGGER_PREFIX + "bell",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(triggers = settings.triggers.copy(bell = it))) }

        SectionTitle(stringResource(R.string.appearance_indicator_section_content))
        OutlinedTextField(
            value = settings.template,
            onValueChange = {
                onChange(settings.copy(template = it.take(IndicatorLimits.MAX_TEMPLATE_LENGTH)))
            },
            label = { Text(stringResource(R.string.appearance_indicator_template)) },
            supportingText = { Text(stringResource(R.string.appearance_indicator_template_summary)) },
            enabled = controlsEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(IndicatorTags.TEMPLATE),
        )
        Spacer(Modifier.height(8.dp))
        ChipRow {
            INDICATOR_TOKENS.forEach { token ->
                ChoiceChip(
                    label = token.labelRes,
                    selected = false,
                    enabled = controlsEnabled,
                    modifier = Modifier.testTag(IndicatorTags.TOKEN_PREFIX + token.name),
                ) {
                    onChange(settings.copy(template = appendIndicatorToken(settings.template, token.token)))
                }
            }
        }
        ToggleRow(
            title = R.string.appearance_indicator_show_icon,
            summary = R.string.appearance_indicator_show_icon_summary,
            checked = settings.showIcon,
            tag = "indicator_show_icon",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(showIcon = it)) }
        ToggleRow(
            title = R.string.appearance_indicator_show_event_glyph,
            summary = R.string.appearance_indicator_show_event_glyph_summary,
            checked = settings.showEventGlyph,
            tag = "indicator_show_event_glyph",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(showEventGlyph = it)) }
        ToggleRow(
            title = R.string.appearance_indicator_multiline,
            summary = R.string.appearance_indicator_multiline_summary,
            checked = settings.multiline,
            tag = "indicator_multiline",
            enabled = controlsEnabled,
        ) { onChange(settings.copy(multiline = it)) }

        SectionTitle(stringResource(R.string.appearance_indicator_section_position))
        Text(
            text = stringResource(R.string.appearance_indicator_anchor),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IndicatorAnchor.entries.chunked(3).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { anchor ->
                    val label = stringResource(anchorLabelRes(anchor))
                    val description = stringResource(
                        R.string.appearance_indicator_anchor_description,
                        label,
                    )
                    ChoiceChip(
                        label = anchorLabelRes(anchor),
                        selected = settings.anchor == anchor,
                        enabled = controlsEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(IndicatorTags.ANCHOR_PREFIX + anchor.name.lowercase())
                            .semantics { contentDescription = description },
                    ) { onChange(settings.copy(anchor = anchor)) }
                }
            }
        }
        LabeledSlider(
            tag = IndicatorTags.OFFSET_X,
            title = R.string.appearance_indicator_offset_x,
            summary = R.string.appearance_indicator_offset_x_summary,
            value = settings.offsetXdp,
            range = IndicatorLimits.MIN_OFFSET_DP..IndicatorLimits.MAX_OFFSET_DP,
            unit = dpUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(offsetXdp = it)) }
        LabeledSlider(
            tag = IndicatorTags.OFFSET_Y,
            title = R.string.appearance_indicator_offset_y,
            summary = R.string.appearance_indicator_offset_y_summary,
            value = settings.offsetYdp,
            range = IndicatorLimits.MIN_OFFSET_DP..IndicatorLimits.MAX_OFFSET_DP,
            unit = dpUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(offsetYdp = it)) }

        SectionTitle(stringResource(R.string.appearance_indicator_section_look))
        LabeledSlider(
            tag = IndicatorTags.MAX_WIDTH,
            title = R.string.appearance_indicator_max_width,
            summary = R.string.appearance_indicator_max_width_summary,
            value = settings.maxWidthPercent,
            range = IndicatorLimits.MIN_MAX_WIDTH_PERCENT..IndicatorLimits.MAX_MAX_WIDTH_PERCENT,
            unit = percentUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(maxWidthPercent = it)) }
        LabeledSlider(
            tag = IndicatorTags.TEXT_SIZE,
            title = R.string.appearance_indicator_text_size,
            summary = R.string.appearance_indicator_text_size_summary,
            value = settings.textSizeSp,
            range = IndicatorLimits.MIN_TEXT_SIZE_SP..IndicatorLimits.MAX_TEXT_SIZE_SP,
            unit = spUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(textSizeSp = it)) }
        LabeledSlider(
            tag = IndicatorTags.PADDING_H,
            title = R.string.appearance_indicator_padding_h,
            summary = R.string.appearance_indicator_padding_h_summary,
            value = settings.paddingHorizontalDp,
            range = IndicatorLimits.MIN_PADDING_DP..IndicatorLimits.MAX_PADDING_DP,
            unit = dpUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(paddingHorizontalDp = it)) }
        LabeledSlider(
            tag = IndicatorTags.PADDING_V,
            title = R.string.appearance_indicator_padding_v,
            summary = R.string.appearance_indicator_padding_v_summary,
            value = settings.paddingVerticalDp,
            range = IndicatorLimits.MIN_PADDING_DP..IndicatorLimits.MAX_PADDING_DP,
            unit = dpUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(paddingVerticalDp = it)) }
        LabeledSlider(
            tag = IndicatorTags.OPACITY,
            title = R.string.appearance_indicator_opacity,
            summary = R.string.appearance_indicator_opacity_summary,
            value = settings.opacityPercent,
            range = IndicatorLimits.MIN_OPACITY_PERCENT..IndicatorLimits.MAX_OPACITY_PERCENT,
            unit = percentUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(opacityPercent = it)) }
        LabeledSlider(
            tag = IndicatorTags.CORNER_RADIUS,
            title = R.string.appearance_indicator_corner_radius,
            summary = R.string.appearance_indicator_corner_radius_summary,
            value = settings.cornerRadiusDp,
            range = IndicatorLimits.MIN_CORNER_RADIUS_DP..IndicatorLimits.MAX_CORNER_RADIUS_DP,
            unit = dpUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(cornerRadiusDp = it)) }
        LabeledSlider(
            tag = IndicatorTags.BORDER_WIDTH,
            title = R.string.appearance_indicator_border_width,
            summary = R.string.appearance_indicator_border_width_summary,
            value = settings.borderWidthDp,
            range = IndicatorLimits.MIN_BORDER_WIDTH_DP..IndicatorLimits.MAX_BORDER_WIDTH_DP,
            unit = dpUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(borderWidthDp = it)) }
        LabeledSlider(
            tag = IndicatorTags.DURATION,
            title = R.string.appearance_indicator_duration,
            summary = R.string.appearance_indicator_duration_summary,
            value = settings.durationMs,
            range = IndicatorLimits.MIN_DURATION_MS..IndicatorLimits.MAX_DURATION_MS,
            unit = msUnit,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(durationMs = it)) }

        ColorRow(
            label = stringResource(R.string.appearance_indicator_background),
            color = settings.backgroundArgb ?: themeBackground,
            chevronTag = "indicator_background_chevron",
            modifier = Modifier.testTag("indicator_background_row"),
            enabled = controlsEnabled,
        ) { backgroundPicker = true }
        ChipRow {
            ChoiceChip(
                label = R.string.appearance_indicator_follow_theme,
                selected = settings.backgroundArgb == null,
                enabled = controlsEnabled,
                modifier = Modifier.testTag(IndicatorTags.BACKGROUND_FOLLOW),
            ) { onChange(settings.copy(backgroundArgb = null)) }
            ChoiceChip(
                label = R.string.appearance_indicator_custom,
                selected = settings.backgroundArgb != null,
                enabled = controlsEnabled,
                modifier = Modifier.testTag(IndicatorTags.BACKGROUND_CUSTOM),
            ) { backgroundPicker = true }
        }
        ColorRow(
            label = stringResource(R.string.appearance_indicator_text),
            color = settings.textArgb ?: themeText,
            chevronTag = "indicator_text_chevron",
            modifier = Modifier.testTag("indicator_text_row"),
            enabled = controlsEnabled,
        ) { textPicker = true }
        ChipRow {
            ChoiceChip(
                label = R.string.appearance_indicator_follow_theme,
                selected = settings.textArgb == null,
                enabled = controlsEnabled,
                modifier = Modifier.testTag(IndicatorTags.TEXT_FOLLOW),
            ) { onChange(settings.copy(textArgb = null)) }
            ChoiceChip(
                label = R.string.appearance_indicator_custom,
                selected = settings.textArgb != null,
                enabled = controlsEnabled,
                modifier = Modifier.testTag(IndicatorTags.TEXT_CUSTOM),
            ) { textPicker = true }
        }
        ColorRow(
            label = stringResource(R.string.appearance_indicator_border_color),
            color = settings.borderArgb ?: themeBorder,
            chevronTag = "indicator_border_chevron",
            modifier = Modifier.testTag(IndicatorTags.BORDER_COLOR),
            enabled = controlsEnabled,
        ) { borderPicker = true }
        ChipRow {
            ChoiceChip(
                label = R.string.appearance_indicator_follow_theme,
                selected = settings.borderArgb == null,
                enabled = controlsEnabled,
                modifier = Modifier.testTag(IndicatorTags.BORDER_FOLLOW),
            ) { onChange(settings.copy(borderArgb = null)) }
            ChoiceChip(
                label = R.string.appearance_indicator_custom,
                selected = settings.borderArgb != null,
                enabled = controlsEnabled,
                modifier = Modifier.testTag(IndicatorTags.BORDER_CUSTOM),
            ) { borderPicker = true }
        }
        ToggleRow(
            title = R.string.appearance_indicator_shadow,
            summary = R.string.appearance_indicator_shadow_summary,
            checked = settings.shadow,
            tag = IndicatorTags.SHADOW,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(shadow = it)) }
        ToggleRow(
            title = R.string.appearance_indicator_animate,
            summary = R.string.appearance_indicator_animate_summary,
            checked = settings.animate,
            tag = IndicatorTags.ANIMATE,
            enabled = controlsEnabled,
        ) { onChange(settings.copy(animate = it)) }

        AppearanceResetButton(
            label = R.string.appearance_reset_indicator_button,
            enabled = controlsEnabled,
            modifier = Modifier.testTag(IndicatorTags.RESET),
        ) { confirmReset = true }
    }

    if (backgroundPicker) {
        ColorPickerDialog(
            initialColor = settings.backgroundArgb ?: themeBackground,
            title = stringResource(R.string.appearance_indicator_background),
            onDismiss = { backgroundPicker = false },
            onConfirm = { picked ->
                backgroundPicker = false
                onChange(settings.copy(backgroundArgb = picked))
            },
        )
    }
    if (textPicker) {
        ColorPickerDialog(
            initialColor = settings.textArgb ?: themeText,
            title = stringResource(R.string.appearance_indicator_text),
            onDismiss = { textPicker = false },
            onConfirm = { picked ->
                textPicker = false
                onChange(settings.copy(textArgb = picked))
            },
        )
    }
    if (borderPicker) {
        ColorPickerDialog(
            initialColor = settings.borderArgb ?: themeBorder,
            title = stringResource(R.string.appearance_indicator_border_color),
            onDismiss = { borderPicker = false },
            onConfirm = { picked ->
                borderPicker = false
                onChange(settings.copy(borderArgb = picked))
            },
        )
    }
    if (confirmReset) {
        AppearanceConfirmDialog(
            title = R.string.appearance_reset_indicator_title,
            message = R.string.appearance_reset_indicator_message,
            confirmLabel = R.string.appearance_reset_confirm,
            onConfirm = {
                confirmReset = false
                onChange(IndicatorSettings())
            },
            onDismiss = { confirmReset = false },
        )
    }
}

private fun appendIndicatorToken(template: String, token: String): String {
    val separator = if (template.isEmpty() || template.last().isWhitespace()) "" else " "
    return (template + separator + token).take(IndicatorLimits.MAX_TEMPLATE_LENGTH)
}

private fun anchorLabelRes(anchor: IndicatorAnchor): Int = when (anchor) {
    IndicatorAnchor.TOP_START -> R.string.appearance_indicator_anchor_top_start
    IndicatorAnchor.TOP_CENTER -> R.string.appearance_indicator_anchor_top_center
    IndicatorAnchor.TOP_END -> R.string.appearance_indicator_anchor_top_end
    IndicatorAnchor.CENTER_START -> R.string.appearance_indicator_anchor_center_start
    IndicatorAnchor.CENTER -> R.string.appearance_indicator_anchor_center
    IndicatorAnchor.CENTER_END -> R.string.appearance_indicator_anchor_center_end
    IndicatorAnchor.BOTTOM_START -> R.string.appearance_indicator_anchor_bottom_start
    IndicatorAnchor.BOTTOM_CENTER -> R.string.appearance_indicator_anchor_bottom_center
    IndicatorAnchor.BOTTOM_END -> R.string.appearance_indicator_anchor_bottom_end
}
