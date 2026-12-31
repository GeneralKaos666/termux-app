package com.termux.app.ui.appearance

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.statusindicator.StatusIndicatorAnchor
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEventGlyphSet
import com.termux.app.domain.customization.statusindicator.StatusIndicatorIconGlyph
import com.termux.app.domain.customization.statusindicator.StatusIndicatorLimits
import com.termux.app.domain.customization.statusindicator.StatusIndicatorPayload
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.ui.cornerShape
import com.termux.app.ui.segmentedButtonShape
import com.termux.app.ui.statusindicator.STATUS_INDICATOR_MIN_CONTRAST
import com.termux.app.ui.statusindicator.StatusIndicatorOverlay
import com.termux.app.ui.statusindicator.StatusIndicatorState
import com.termux.app.ui.statusindicator.statusIndicatorContrast
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.shared.termux.TermuxConstants

/** Test tags for the Appearance -> Status indicator tab controls. */
object StatusIndicatorTags {
    const val PREVIEW = "status_indicator_preview"
    const val SHOW = "status_indicator_show"
    const val LEGACY_OFF = "status_indicator_legacy_off"
    const val TEMPLATE = "status_indicator_template"
    const val TOKEN_PREFIX = "status_indicator_token_"
    const val ICON_GLYPH_PREFIX = "status_indicator_icon_glyph_"
    const val EVENT_GLYPH_SET_PREFIX = "status_indicator_event_glyph_set_"
    const val TRIGGER_PREFIX = "status_indicator_trigger_"
    const val ANCHOR_PREFIX = "status_indicator_anchor_"
    const val OFFSET_X = "status_indicator_offset_x"
    const val OFFSET_Y = "status_indicator_offset_y"
    const val MAX_WIDTH = "status_indicator_max_width"
    const val TEXT_SIZE = "status_indicator_text_size"
    const val PADDING_H = "status_indicator_padding_h"
    const val PADDING_V = "status_indicator_padding_v"
    const val OPACITY = "status_indicator_opacity"
    const val CORNER_RADIUS = "status_indicator_corner_radius"
    const val BORDER_WIDTH = "status_indicator_border_width"
    const val DURATION = "status_indicator_duration"
    const val BACKGROUND_FOLLOW = "status_indicator_background_follow"
    const val BACKGROUND_CUSTOM = "status_indicator_background_custom"
    const val CONTRAST_WARNING = "status_indicator_contrast_warning"
    const val CONTRAST_FIX = "status_indicator_contrast_fix"
    const val CONTRAST_OPACITY_WARNING = "status_indicator_opacity_contrast_warning"
    const val TEXT_FOLLOW = "status_indicator_text_follow"
    const val TEXT_CUSTOM = "status_indicator_text_custom"
    const val BORDER_COLOR = "status_indicator_border_color"
    const val BORDER_FOLLOW = "status_indicator_border_follow"
    const val BORDER_CUSTOM = "status_indicator_border_custom"
    const val SHADOW = "status_indicator_shadow"
    const val ANIMATE = "status_indicator_animate"
    const val RESET = "status_indicator_reset"
}

private data class StatusIndicatorToken(val name: String, @StringRes val labelRes: Int) {
    val token: String get() = "{$name}"
}

private val STATUS_INDICATOR_TOKENS = listOf(
    StatusIndicatorToken("index", R.string.appearance_status_indicator_token_index),
    StatusIndicatorToken("id", R.string.appearance_status_indicator_token_id),
    StatusIndicatorToken("name", R.string.appearance_status_indicator_token_name),
    StatusIndicatorToken("title", R.string.appearance_status_indicator_token_title),
    StatusIndicatorToken("cwd", R.string.appearance_status_indicator_token_cwd),
    StatusIndicatorToken("count", R.string.appearance_status_indicator_token_count),
    StatusIndicatorToken("event", R.string.appearance_status_indicator_token_event),
    StatusIndicatorToken("time", R.string.appearance_status_indicator_token_time),
)

@StringRes
private fun iconGlyphLabelRes(glyph: StatusIndicatorIconGlyph): Int = when (glyph) {
    StatusIndicatorIconGlyph.TERMINAL -> R.string.appearance_status_indicator_icon_glyph_terminal
    StatusIndicatorIconGlyph.PROMPT -> R.string.appearance_status_indicator_icon_glyph_prompt
    StatusIndicatorIconGlyph.HASH -> R.string.appearance_status_indicator_icon_glyph_hash
    StatusIndicatorIconGlyph.BELL -> R.string.appearance_status_indicator_icon_glyph_bell
    StatusIndicatorIconGlyph.SPARKLE -> R.string.appearance_status_indicator_icon_glyph_sparkle
}

@StringRes
private fun eventGlyphSetLabelRes(glyphSet: StatusIndicatorEventGlyphSet): Int = when (glyphSet) {
    StatusIndicatorEventGlyphSet.STANDARD -> R.string.appearance_status_indicator_event_glyph_set_standard
    StatusIndicatorEventGlyphSet.ALTERNATE -> R.string.appearance_status_indicator_event_glyph_set_alternate
}

/**
 * The Status indicator tab: a fixed live preview over collapsible trigger, content, position and
 * look sections. Every edit is staged through [onChange]. When [legacyMasterOff] the property has
 * already turned the status indicator off, so a notice explains why every control is disabled.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatusIndicatorTab(
    settings: StatusIndicatorSettings,
    onChange: (StatusIndicatorSettings) -> Unit,
    modifier: Modifier = Modifier,
    legacyMasterOff: Boolean = false,
    applied: StatusIndicatorSettings? = null,
    cornerStyle: CornerStyle = LocalAppCustomization.current.layout.cornerStyle,
    cornerRadiusDp: Int = LocalAppCustomization.current.layout.cornerRadiusDp,
) {
    val controlsEnabled = !legacyMasterOff
    var triggersExpanded by rememberSaveable { mutableStateOf(false) }
    var sessionTriggersExpanded by rememberSaveable { mutableStateOf(false) }
    var backgroundTriggersExpanded by rememberSaveable { mutableStateOf(false) }
    var contentExpanded by rememberSaveable { mutableStateOf(false) }
    var positionExpanded by rememberSaveable { mutableStateOf(false) }
    var anchorExpanded by rememberSaveable { mutableStateOf(false) }
    var lookExpanded by rememberSaveable { mutableStateOf(false) }
    var backgroundPicker by remember { mutableStateOf(false) }
    var textPicker by remember { mutableStateOf(false) }
    var borderPicker by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val previewName = stringResource(R.string.appearance_status_indicator_preview_name)
    val previewTitle = stringResource(R.string.appearance_status_indicator_preview_title)
    val previewPayload = remember(previewName, previewTitle) {
        StatusIndicatorPayload(
            index = 1,
            id = 1,
            count = 2,
            name = previewName,
            title = previewTitle,
            cwd = TermuxConstants.TERMUX_HOME_DIR_PATH,
            event = StatusIndicatorEvent.SWITCH,
            timestampMs = System.currentTimeMillis(),
        )
    }
    val previewState = remember(previewPayload) {
        StatusIndicatorState().apply { show(previewPayload) }
    }
    val themeBackground = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    val themeText = MaterialTheme.colorScheme.onSurface.toArgb()
    val themeBorder = MaterialTheme.colorScheme.outlineVariant.toArgb()
    val dpUnit = stringResource(R.string.appearance_unit_dp)
    val msUnit = stringResource(R.string.appearance_unit_ms)
    val spUnit = stringResource(R.string.studio_unit_sp)
    val percentUnit = stringResource(R.string.studio_unit_percent)

    val triggerCount = listOf(
        settings.triggers.switch,
        settings.triggers.created,
        settings.triggers.closed,
        settings.triggers.exited,
        settings.triggers.titleChanged,
        settings.triggers.bell,
    ).count { it }
    val sessionTriggerCount = listOf(
        settings.triggers.switch,
        settings.triggers.created,
        settings.triggers.closed,
        settings.triggers.exited,
    ).count { it }
    val backgroundTriggerCount = listOf(
        settings.triggers.titleChanged,
        settings.triggers.bell,
    ).count { it }
    val triggersSummary = if (!settings.enabled) {
        stringResource(R.string.appearance_status_indicator_summary_off)
    } else {
        pluralStringResource(R.plurals.appearance_status_indicator_events, triggerCount, triggerCount)
    }
    val sessionTriggersSummary = pluralStringResource(
        R.plurals.appearance_status_indicator_events,
        sessionTriggerCount,
        sessionTriggerCount,
    )
    val backgroundTriggersSummary = pluralStringResource(
        R.plurals.appearance_status_indicator_events,
        backgroundTriggerCount,
        backgroundTriggerCount,
    )
    val contentSummary = settings.template.ifBlank {
        stringResource(R.string.appearance_status_indicator_summary_default)
    }
    val anchorLabel = stringResource(anchorLabelRes(settings.anchor))
    val positionSummary = stringResource(
        R.string.appearance_status_indicator_summary_position,
        anchorLabel,
        settings.offsetXdp,
        settings.offsetYdp,
    )
    val lookSummary = stringResource(
        R.string.appearance_status_indicator_summary_look,
        settings.textSizeSp,
        settings.opacityPercent,
        settings.cornerRadiusDp,
    )
    val triggersChanged = applied?.let {
        settings.enabled != it.enabled || settings.triggers != it.triggers
    } == true
    val contentChanged = applied?.let {
        settings.template != it.template ||
            settings.showIcon != it.showIcon ||
            settings.showEventGlyph != it.showEventGlyph ||
            settings.iconGlyph != it.iconGlyph ||
            settings.eventGlyphSet != it.eventGlyphSet ||
            settings.multiline != it.multiline
    } == true
    val positionChanged = applied?.let {
        settings.anchor != it.anchor ||
            settings.offsetXdp != it.offsetXdp ||
            settings.offsetYdp != it.offsetYdp
    } == true
    val lookChanged = applied?.let {
        settings.maxWidthPercent != it.maxWidthPercent ||
            settings.textSizeSp != it.textSizeSp ||
            settings.paddingHorizontalDp != it.paddingHorizontalDp ||
            settings.paddingVerticalDp != it.paddingVerticalDp ||
            settings.opacityPercent != it.opacityPercent ||
            settings.cornerRadiusDp != it.cornerRadiusDp ||
            settings.borderWidthDp != it.borderWidthDp ||
            settings.durationMs != it.durationMs ||
            settings.backgroundArgb != it.backgroundArgb ||
            settings.textArgb != it.textArgb ||
            settings.borderArgb != it.borderArgb ||
            settings.shadow != it.shadow ||
            settings.animate != it.animate
    } == true

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.appearance_status_indicator_section_preview),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            val previewShape = cornerShape(cornerStyle, 12)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(previewShape)
                    .background(MaterialTheme.colorScheme.background)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        previewShape,
                    )
                    .testTag(StatusIndicatorTags.PREVIEW),
            ) {
                StatusIndicatorOverlay(
                    state = previewState,
                    modifier = Modifier.fillMaxSize(),
                    settings = settings,
                    cornerStyle = cornerStyle,
                    animationsEnabled = false,
                    autoDismiss = false,
                    useWindowInsets = false,
                )
            }
        }
        HorizontalDivider()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            AppearanceTabIntro(R.string.appearance_tab_status_indicator_intro)

            if (legacyMasterOff) {
                Text(
                    text = stringResource(R.string.appearance_status_indicator_legacy_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag(StatusIndicatorTags.LEGACY_OFF),
                )
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_status_indicator_section_triggers),
                summary = triggersSummary,
                expanded = triggersExpanded,
                onToggle = { triggersExpanded = !triggersExpanded },
                changed = triggersChanged,
            ) {
                ToggleRow(
                    title = R.string.appearance_status_indicator_show,
                    summary = R.string.appearance_status_indicator_show_summary,
                    checked = settings.enabled,
                    tag = StatusIndicatorTags.SHOW,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(enabled = it)) }
                CollapsibleSection(
                    title = stringResource(R.string.appearance_status_indicator_group_session),
                    summary = sessionTriggersSummary,
                    expanded = sessionTriggersExpanded,
                    onToggle = { sessionTriggersExpanded = !sessionTriggersExpanded },
                ) {
                    ToggleRow(
                        title = R.string.appearance_status_indicator_trigger_switch,
                        summary = R.string.appearance_status_indicator_trigger_switch_summary,
                        checked = settings.triggers.switch,
                        tag = StatusIndicatorTags.TRIGGER_PREFIX + "switch",
                        enabled = controlsEnabled,
                    ) { onChange(settings.copy(triggers = settings.triggers.copy(switch = it))) }
                    ToggleRow(
                        title = R.string.appearance_status_indicator_trigger_created,
                        summary = R.string.appearance_status_indicator_trigger_created_summary,
                        checked = settings.triggers.created,
                        tag = StatusIndicatorTags.TRIGGER_PREFIX + "created",
                        enabled = controlsEnabled,
                    ) { onChange(settings.copy(triggers = settings.triggers.copy(created = it))) }
                    ToggleRow(
                        title = R.string.appearance_status_indicator_trigger_closed,
                        summary = R.string.appearance_status_indicator_trigger_closed_summary,
                        checked = settings.triggers.closed,
                        tag = StatusIndicatorTags.TRIGGER_PREFIX + "closed",
                        enabled = controlsEnabled,
                    ) { onChange(settings.copy(triggers = settings.triggers.copy(closed = it))) }
                    ToggleRow(
                        title = R.string.appearance_status_indicator_trigger_exited,
                        summary = R.string.appearance_status_indicator_trigger_exited_summary,
                        checked = settings.triggers.exited,
                        tag = StatusIndicatorTags.TRIGGER_PREFIX + "exited",
                        enabled = controlsEnabled,
                    ) { onChange(settings.copy(triggers = settings.triggers.copy(exited = it))) }
                }
                CollapsibleSection(
                    title = stringResource(R.string.appearance_status_indicator_group_background),
                    summary = backgroundTriggersSummary,
                    expanded = backgroundTriggersExpanded,
                    onToggle = { backgroundTriggersExpanded = !backgroundTriggersExpanded },
                ) {
                    ToggleRow(
                        title = R.string.appearance_status_indicator_trigger_title_changed,
                        summary = R.string.appearance_status_indicator_trigger_title_changed_summary,
                        checked = settings.triggers.titleChanged,
                        tag = StatusIndicatorTags.TRIGGER_PREFIX + "title_changed",
                        enabled = controlsEnabled,
                    ) { onChange(settings.copy(triggers = settings.triggers.copy(titleChanged = it))) }
                    ToggleRow(
                        title = R.string.appearance_status_indicator_trigger_bell,
                        summary = R.string.appearance_status_indicator_trigger_bell_summary,
                        checked = settings.triggers.bell,
                        tag = StatusIndicatorTags.TRIGGER_PREFIX + "bell",
                        enabled = controlsEnabled,
                    ) { onChange(settings.copy(triggers = settings.triggers.copy(bell = it))) }
                }
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_status_indicator_section_content),
                summary = contentSummary,
                expanded = contentExpanded,
                onToggle = { contentExpanded = !contentExpanded },
                changed = contentChanged,
            ) {
                OutlinedTextField(
                    value = settings.template,
                    onValueChange = {
                        onChange(settings.copy(template = it.take(StatusIndicatorLimits.MAX_TEMPLATE_LENGTH)))
                    },
                    label = { Text(stringResource(R.string.appearance_status_indicator_template)) },
                    supportingText = { Text(stringResource(R.string.appearance_status_indicator_template_summary)) },
                    enabled = controlsEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(StatusIndicatorTags.TEMPLATE),
                )
                Spacer(Modifier.height(8.dp))
                ChipRow {
                    STATUS_INDICATOR_TOKENS.forEach { token ->
                        ChoiceChip(
                            label = token.labelRes,
                            selected = false,
                            enabled = controlsEnabled,
                            modifier = Modifier.testTag(StatusIndicatorTags.TOKEN_PREFIX + token.name),
                        ) {
                            onChange(settings.copy(template = appendStatusIndicatorToken(settings.template, token.token)))
                        }
                    }
                }
                ToggleRow(
                    title = R.string.appearance_status_indicator_show_icon,
                    summary = R.string.appearance_status_indicator_show_icon_summary,
                    checked = settings.showIcon,
                    tag = "status_indicator_show_icon",
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(showIcon = it)) }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.appearance_status_indicator_icon_glyph),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                ChipRow {
                    StatusIndicatorIconGlyph.entries.forEach { glyph ->
                        ChoiceChip(
                            label = iconGlyphLabelRes(glyph),
                            selected = settings.iconGlyph == glyph,
                            enabled = controlsEnabled && settings.showIcon,
                            modifier = Modifier.testTag(
                                StatusIndicatorTags.ICON_GLYPH_PREFIX + glyph.name.lowercase(),
                            ),
                        ) { onChange(settings.copy(iconGlyph = glyph)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = R.string.appearance_status_indicator_show_event_glyph,
                    summary = R.string.appearance_status_indicator_show_event_glyph_summary,
                    checked = settings.showEventGlyph,
                    tag = "status_indicator_show_event_glyph",
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(showEventGlyph = it)) }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.appearance_status_indicator_event_glyph_set),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                ChipRow {
                    StatusIndicatorEventGlyphSet.entries.forEach { glyphSet ->
                        ChoiceChip(
                            label = eventGlyphSetLabelRes(glyphSet),
                            selected = settings.eventGlyphSet == glyphSet,
                            enabled = controlsEnabled && settings.showEventGlyph,
                            modifier = Modifier.testTag(
                                StatusIndicatorTags.EVENT_GLYPH_SET_PREFIX + glyphSet.name.lowercase(),
                            ),
                        ) { onChange(settings.copy(eventGlyphSet = glyphSet)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = R.string.appearance_status_indicator_multiline,
                    summary = R.string.appearance_status_indicator_multiline_summary,
                    checked = settings.multiline,
                    tag = "status_indicator_multiline",
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(multiline = it)) }
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_status_indicator_section_position),
                summary = positionSummary,
                expanded = positionExpanded,
                onToggle = { positionExpanded = !positionExpanded },
                changed = positionChanged,
            ) {
                CollapsibleSection(
                    title = stringResource(R.string.appearance_status_indicator_anchor),
                    summary = anchorLabel,
                    expanded = anchorExpanded,
                    onToggle = { anchorExpanded = !anchorExpanded },
                ) {
                    StatusIndicatorAnchor.entries.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { anchor ->
                                val label = stringResource(anchorLabelRes(anchor))
                                val description = stringResource(
                                    R.string.appearance_status_indicator_anchor_description,
                                    label,
                                )
                                val selected = settings.anchor == anchor
                                val shape = cornerShape(cornerStyle, 10)
                                Surface(
                                    onClick = {
                                        if (controlsEnabled) onChange(settings.copy(anchor = anchor))
                                    },
                                    enabled = controlsEnabled,
                                    shape = shape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag(StatusIndicatorTags.ANCHOR_PREFIX + anchor.name.lowercase())
                                        .semantics {
                                            contentDescription = description
                                            role = Role.RadioButton
                                            this.selected = selected
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 30.dp, height = 22.dp)
                                                .border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                                    RoundedCornerShape(3.dp),
                                                )
                                                .padding(3.dp),
                                            contentAlignment = anchorAlignment(anchor),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                LabeledSlider(
                    tag = StatusIndicatorTags.OFFSET_X,
                    title = R.string.appearance_status_indicator_offset_x,
                    summary = R.string.appearance_status_indicator_offset_x_summary,
                    value = settings.offsetXdp,
                    range = StatusIndicatorLimits.MIN_OFFSET_DP..StatusIndicatorLimits.MAX_OFFSET_DP,
                    unit = dpUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(offsetXdp = it)) }
                LabeledSlider(
                    tag = StatusIndicatorTags.OFFSET_Y,
                    title = R.string.appearance_status_indicator_offset_y,
                    summary = R.string.appearance_status_indicator_offset_y_summary,
                    value = settings.offsetYdp,
                    range = StatusIndicatorLimits.MIN_OFFSET_DP..StatusIndicatorLimits.MAX_OFFSET_DP,
                    unit = dpUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(offsetYdp = it)) }
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_status_indicator_section_look),
                summary = lookSummary,
                expanded = lookExpanded,
                onToggle = { lookExpanded = !lookExpanded },
                changed = lookChanged,
            ) {
                LookSubsectionTitle(R.string.appearance_status_indicator_look_size)
                LabeledSlider(
                    tag = StatusIndicatorTags.MAX_WIDTH,
                    title = R.string.appearance_status_indicator_max_width,
                    value = settings.maxWidthPercent,
                    range = StatusIndicatorLimits.MIN_MAX_WIDTH_PERCENT..StatusIndicatorLimits.MAX_MAX_WIDTH_PERCENT,
                    unit = percentUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(maxWidthPercent = it)) }
                LabeledSlider(
                    tag = StatusIndicatorTags.TEXT_SIZE,
                    title = R.string.appearance_status_indicator_text_size,
                    value = settings.textSizeSp,
                    range = StatusIndicatorLimits.MIN_TEXT_SIZE_SP..StatusIndicatorLimits.MAX_TEXT_SIZE_SP,
                    unit = spUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(textSizeSp = it)) }

                LookSubsectionTitle(R.string.appearance_status_indicator_look_shape)
                LabeledSlider(
                    tag = StatusIndicatorTags.PADDING_H,
                    title = R.string.appearance_status_indicator_padding_h,
                    value = settings.paddingHorizontalDp,
                    range = StatusIndicatorLimits.MIN_PADDING_DP..StatusIndicatorLimits.MAX_PADDING_DP,
                    unit = dpUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(paddingHorizontalDp = it)) }
                LabeledSlider(
                    tag = StatusIndicatorTags.PADDING_V,
                    title = R.string.appearance_status_indicator_padding_v,
                    value = settings.paddingVerticalDp,
                    range = StatusIndicatorLimits.MIN_PADDING_DP..StatusIndicatorLimits.MAX_PADDING_DP,
                    unit = dpUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(paddingVerticalDp = it)) }
                LabeledSlider(
                    tag = StatusIndicatorTags.CORNER_RADIUS,
                    title = R.string.appearance_status_indicator_corner_radius,
                    value = settings.cornerRadiusDp,
                    range = StatusIndicatorLimits.MIN_CORNER_RADIUS_DP..StatusIndicatorLimits.MAX_CORNER_RADIUS_DP,
                    unit = dpUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(cornerRadiusDp = it)) }

                LookSubsectionTitle(R.string.appearance_status_indicator_look_border)
                LabeledSlider(
                    tag = StatusIndicatorTags.BORDER_WIDTH,
                    title = R.string.appearance_status_indicator_border_width,
                    value = settings.borderWidthDp,
                    range = StatusIndicatorLimits.MIN_BORDER_WIDTH_DP..StatusIndicatorLimits.MAX_BORDER_WIDTH_DP,
                    unit = dpUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(borderWidthDp = it)) }
                ToggleRow(
                    title = R.string.appearance_status_indicator_shadow,
                    summary = R.string.appearance_status_indicator_shadow_summary,
                    checked = settings.shadow,
                    tag = StatusIndicatorTags.SHADOW,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(shadow = it)) }

                LookSubsectionTitle(R.string.appearance_status_indicator_look_colour)
                LabeledSlider(
                    tag = StatusIndicatorTags.OPACITY,
                    title = R.string.appearance_status_indicator_opacity,
                    value = settings.opacityPercent,
                    range = StatusIndicatorLimits.MIN_OPACITY_PERCENT..StatusIndicatorLimits.MAX_OPACITY_PERCENT,
                    unit = percentUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(opacityPercent = it)) }
                ColorChoiceField(
                    label = stringResource(R.string.appearance_status_indicator_background),
                    color = settings.backgroundArgb ?: themeBackground,
                    custom = settings.backgroundArgb != null,
                    enabled = controlsEnabled,
                    rowTag = "status_indicator_background_row",
                    chevronTag = "status_indicator_background_chevron",
                    followTag = StatusIndicatorTags.BACKGROUND_FOLLOW,
                    customTag = StatusIndicatorTags.BACKGROUND_CUSTOM,
                    cornerStyle = cornerStyle,
                    cornerRadiusDp = cornerRadiusDp,
                    onPick = { backgroundPicker = true },
                    onUseTheme = { onChange(settings.copy(backgroundArgb = null)) },
                    onCustom = { backgroundPicker = true },
                )
                ColorChoiceField(
                    label = stringResource(R.string.appearance_status_indicator_text),
                    color = settings.textArgb ?: themeText,
                    custom = settings.textArgb != null,
                    enabled = controlsEnabled,
                    rowTag = "status_indicator_text_row",
                    chevronTag = "status_indicator_text_chevron",
                    followTag = StatusIndicatorTags.TEXT_FOLLOW,
                    customTag = StatusIndicatorTags.TEXT_CUSTOM,
                    cornerStyle = cornerStyle,
                    cornerRadiusDp = cornerRadiusDp,
                    onPick = { textPicker = true },
                    onUseTheme = { onChange(settings.copy(textArgb = null)) },
                    onCustom = { textPicker = true },
                )
                val contrast = statusIndicatorContrast(settings, themeBackground, themeText)
                if (controlsEnabled && contrast.baseRatio < STATUS_INDICATOR_MIN_CONTRAST) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag(StatusIndicatorTags.CONTRAST_WARNING),
                    ) {
                        Text(
                            text = stringResource(R.string.appearance_status_indicator_contrast_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(
                            onClick = { onChange(settings.copy(textArgb = contrast.suggestedTextArgb)) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(StatusIndicatorTags.CONTRAST_FIX),
                        ) {
                            Text(stringResource(R.string.appearance_status_indicator_contrast_fix))
                        }
                    }
                } else if (
                    controlsEnabled &&
                    settings.opacityPercent < 100 &&
                    contrast.worstTransparentRatio < STATUS_INDICATOR_MIN_CONTRAST
                ) {
                    Text(
                        text = stringResource(
                            R.string.appearance_status_indicator_opacity_contrast_warning,
                            settings.opacityPercent,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag(StatusIndicatorTags.CONTRAST_OPACITY_WARNING),
                    )
                }
                ColorChoiceField(
                    label = stringResource(R.string.appearance_status_indicator_border_color),
                    color = settings.borderArgb ?: themeBorder,
                    custom = settings.borderArgb != null,
                    enabled = controlsEnabled,
                    rowTag = StatusIndicatorTags.BORDER_COLOR,
                    chevronTag = "status_indicator_border_chevron",
                    followTag = StatusIndicatorTags.BORDER_FOLLOW,
                    customTag = StatusIndicatorTags.BORDER_CUSTOM,
                    cornerStyle = cornerStyle,
                    cornerRadiusDp = cornerRadiusDp,
                    onPick = { borderPicker = true },
                    onUseTheme = { onChange(settings.copy(borderArgb = null)) },
                    onCustom = { borderPicker = true },
                )

                LookSubsectionTitle(R.string.appearance_status_indicator_look_timing)
                LabeledSlider(
                    tag = StatusIndicatorTags.DURATION,
                    title = R.string.appearance_status_indicator_duration,
                    summary = R.string.appearance_status_indicator_duration_summary,
                    value = settings.durationMs,
                    range = StatusIndicatorLimits.MIN_DURATION_MS..StatusIndicatorLimits.MAX_DURATION_MS,
                    unit = msUnit,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(durationMs = it)) }
                ToggleRow(
                    title = R.string.appearance_status_indicator_animate,
                    summary = R.string.appearance_status_indicator_animate_summary,
                    checked = settings.animate,
                    tag = StatusIndicatorTags.ANIMATE,
                    enabled = controlsEnabled,
                ) { onChange(settings.copy(animate = it)) }
            }

            AppearanceResetButton(
                label = R.string.appearance_reset_status_indicator_button,
                enabled = controlsEnabled,
                modifier = Modifier.testTag(StatusIndicatorTags.RESET),
            ) { confirmReset = true }
        }
    }

    if (backgroundPicker) {
        ColorPickerDialog(
            initialColor = settings.backgroundArgb ?: themeBackground,
            title = stringResource(R.string.appearance_status_indicator_background),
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
            title = stringResource(R.string.appearance_status_indicator_text),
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
            title = stringResource(R.string.appearance_status_indicator_border_color),
            onDismiss = { borderPicker = false },
            onConfirm = { picked ->
                borderPicker = false
                onChange(settings.copy(borderArgb = picked))
            },
        )
    }
    if (confirmReset) {
        AppearanceConfirmDialog(
            title = R.string.appearance_reset_status_indicator_title,
            message = R.string.appearance_reset_status_indicator_message,
            confirmLabel = R.string.appearance_reset_confirm,
            onConfirm = {
                confirmReset = false
                onChange(StatusIndicatorSettings())
            },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun LookSubsectionTitle(titleRes: Int) {
    Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorChoiceField(
    label: String,
    color: Int,
    custom: Boolean,
    enabled: Boolean,
    rowTag: String,
    chevronTag: String,
    followTag: String,
    customTag: String,
    cornerStyle: CornerStyle,
    cornerRadiusDp: Int,
    onPick: () -> Unit,
    onUseTheme: () -> Unit,
    onCustom: () -> Unit,
) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        ColorRow(
            label = label,
            color = color,
            chevronTag = chevronTag,
            enabled = enabled,
            modifier = Modifier.testTag(rowTag),
            onClick = onPick,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !custom,
                onClick = onUseTheme,
                enabled = enabled,
                shape = segmentedButtonShape(
                    index = 0,
                    count = 2,
                    style = cornerStyle,
                    radiusDp = cornerRadiusDp,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag(followTag),
            ) {
                Text(stringResource(R.string.appearance_status_indicator_follow_theme))
            }
            SegmentedButton(
                selected = custom,
                onClick = onCustom,
                enabled = enabled,
                shape = segmentedButtonShape(
                    index = 1,
                    count = 2,
                    style = cornerStyle,
                    radiusDp = cornerRadiusDp,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag(customTag),
            ) {
                Text(stringResource(R.string.appearance_status_indicator_custom))
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

private fun anchorAlignment(anchor: StatusIndicatorAnchor): Alignment = when (anchor) {
    StatusIndicatorAnchor.TOP_START -> Alignment.TopStart
    StatusIndicatorAnchor.TOP_CENTER -> Alignment.TopCenter
    StatusIndicatorAnchor.TOP_END -> Alignment.TopEnd
    StatusIndicatorAnchor.CENTER_START -> Alignment.CenterStart
    StatusIndicatorAnchor.CENTER -> Alignment.Center
    StatusIndicatorAnchor.CENTER_END -> Alignment.CenterEnd
    StatusIndicatorAnchor.BOTTOM_START -> Alignment.BottomStart
    StatusIndicatorAnchor.BOTTOM_CENTER -> Alignment.BottomCenter
    StatusIndicatorAnchor.BOTTOM_END -> Alignment.BottomEnd
}

private fun appendStatusIndicatorToken(template: String, token: String): String {
    val separator = if (template.isEmpty() || template.last().isWhitespace()) "" else " "
    return (template + separator + token).take(StatusIndicatorLimits.MAX_TEMPLATE_LENGTH)
}

private fun anchorLabelRes(anchor: StatusIndicatorAnchor): Int = when (anchor) {
    StatusIndicatorAnchor.TOP_START -> R.string.appearance_status_indicator_anchor_top_start
    StatusIndicatorAnchor.TOP_CENTER -> R.string.appearance_status_indicator_anchor_top_center
    StatusIndicatorAnchor.TOP_END -> R.string.appearance_status_indicator_anchor_top_end
    StatusIndicatorAnchor.CENTER_START -> R.string.appearance_status_indicator_anchor_center_start
    StatusIndicatorAnchor.CENTER -> R.string.appearance_status_indicator_anchor_center
    StatusIndicatorAnchor.CENTER_END -> R.string.appearance_status_indicator_anchor_center_end
    StatusIndicatorAnchor.BOTTOM_START -> R.string.appearance_status_indicator_anchor_bottom_start
    StatusIndicatorAnchor.BOTTOM_CENTER -> R.string.appearance_status_indicator_anchor_bottom_center
    StatusIndicatorAnchor.BOTTOM_END -> R.string.appearance_status_indicator_anchor_bottom_end
}
