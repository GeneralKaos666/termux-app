@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.appearance.colorToHex
import com.termux.app.domain.customization.ColorMath
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.ResolvedSessionBarStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.customization.component.ValidationKind
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.customization.component.resolveControlStyle
import com.termux.app.domain.customization.component.sizeRange
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.app.ui.materialIcon
import com.termux.app.ui.sessions.SessionBarIcons
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalChromePalette
import kotlin.math.roundToInt

/** The seven styleable session-bar parts, in editor order. */
internal enum class SessionBarStylePart(val part: ComponentPart, val labelRes: Int) {
    BAR(ComponentPart.SESSION_BAR, R.string.studio_style_part_bar),
    TAB_ACTIVE(ComponentPart.SESSION_TAB_ACTIVE, R.string.studio_style_part_tab_active),
    TAB_INACTIVE(ComponentPart.SESSION_TAB_INACTIVE, R.string.studio_style_part_tab_inactive),
    INDICATOR(ComponentPart.SESSION_INDICATOR, R.string.studio_style_part_indicator),
    COLLAPSE(ComponentPart.SESSION_CONTROL, R.string.studio_style_part_collapse),
    NEW_SESSION(ComponentPart.SESSION_CONTROL, R.string.studio_style_part_new_session),
    ACTION_BUTTON(ComponentPart.SESSION_CONTROL, R.string.studio_style_part_action_button),
}

/** Test tags for the session-bar editor. */
internal object StudioEditorTags {
    const val ADD_CONTROL = "studio_editor_add_control"
    const val ADD_DIALOG = "studio_editor_add_dialog"
    const val CAP_MESSAGE = "studio_editor_cap_message"
    const val CONTROL_DIALOG = "studio_editor_control_dialog"
    const val LABEL_FIELD = "studio_editor_label"
    const val PAYLOAD_FIELD = "studio_editor_payload"
    const val SUBMIT_TOGGLE = "studio_editor_submit"
    const val CONTROL_DONE = "studio_editor_control_done"
    const val CONTROL_STYLE_RESET = "studio_editor_control_style_reset"
    const val BEHAVIOR_FIXED = "studio_editor_behavior_fixed"

    fun part(part: SessionBarStylePart): String = "studio_editor_part_${part.name.lowercase()}"

    fun partReset(part: SessionBarStylePart): String = "${part(part)}_reset"

    fun partColor(part: SessionBarStylePart, token: String): String =
        color(part.name.lowercase(), token)

    fun color(prefix: String, token: String): String = "studio_editor_color_${prefix}_$token"

    fun styleSlider(prefix: String, token: String): String = "studio_editor_slider_${prefix}_$token"

    fun cornerStyle(prefix: String, cut: Boolean): String =
        "studio_editor_corner_${prefix}_${if (cut) "cut" else "rounded"}"

    fun contrastWarning(part: SessionBarStylePart): String = contrastWarning(part.name.lowercase())

    fun contrastWarning(prefix: String): String = "studio_editor_contrast_warning_$prefix"

    fun contrastFix(part: SessionBarStylePart): String = contrastFix(part.name.lowercase())

    fun contrastFix(prefix: String): String = "studio_editor_contrast_fix_$prefix"

    fun control(id: String): String = "studio_editor_control_$id"

    fun controlEnable(id: String): String = "studio_editor_control_${id}_enabled"

    fun controlUp(id: String): String = "studio_editor_control_${id}_up"

    fun controlDown(id: String): String = "studio_editor_control_${id}_down"

    fun controlSlot(id: String): String = "studio_editor_control_${id}_slot"

    fun controlEdit(id: String): String = "studio_editor_control_${id}_edit"

    fun controlDelete(id: String): String = "studio_editor_control_${id}_delete"

    fun controlError(id: String): String = "studio_editor_control_${id}_error"

    fun addOption(kind: String): String = "studio_editor_add_$kind"

    fun icon(icon: SessionBarIcon?): String =
        "studio_editor_icon_${icon?.name?.lowercase() ?: "default"}"

    fun behavior(kind: String): String = "studio_editor_behavior_$kind"

    fun snippet(id: String): String = "studio_editor_snippet_$id"
}

private const val TEXT_CONTRAST = 4.5
private const val ICON_CONTRAST = 3.0

private val EditIcon: ImageVector = materialIcon(
    "Edit",
    "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41" +
        "l-2.34-2.34a.9959.9959 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
)

private val DeleteIcon: ImageVector = materialIcon(
    "Delete",
    "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
)

private val AddIcon: ImageVector = materialIcon("Add", "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")

private val SwapHorizIcon: ImageVector = materialIcon(
    "SwapHoriz",
    "M6.99 11L3 15l3.99 4v-3H14v-2H6.99v-3zM21 9l-3.99-4v3H10v2h7.01v3L21 9z",
)

private enum class CustomActionKind(val key: String) {
    SEND_TEXT("send_text"),
    RUN_COMMAND("run_command"),
    INSERT_SNIPPET("insert_snippet"),
}

/**
 * Editor for the session-bar style and controls.
 *
 * All edits go through [state.update] on the shared draft. When the draft still uses the legacy
 * null control list, rows show the layout-derived seed without dirtying the draft until the first
 * control edit, which writes the explicit list.
 */
@Composable
internal fun SessionBarEditor(
    state: StudioState,
    errors: List<ValidationIssue>,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    snippets: List<Snippet> = emptyList(),
) {
    val draft = state.draft
    val customization = draft.sessionBar
    val layout = LocalAppCustomization.current.layout
    val chrome = LocalChromePalette.current
    val resolved = remember(chrome, layout, draft) {
        resolveComponentStyles(chrome, layout, draft)
    }
    val seedControls = remember(layout) { legacyEditorControls(layout) }
    val controls = customization.controls ?: seedControls

    fun updateControls(updated: List<SessionBarControl>) {
        state.update { it.copy(sessionBar = it.sessionBar.copy(controls = updated)) }
    }

    fun updateControl(updated: SessionBarControl) {
        val current = state.draft.sessionBar.controls ?: seedControls
        updateControls(current.map { if (it.id == updated.id) updated else it })
    }

    fun updateStyle(transform: (SessionBarStyle) -> SessionBarStyle) {
        state.update {
            it.copy(sessionBar = it.sessionBar.copy(style = transform(it.sessionBar.style)))
        }
    }

    var expandedParts by remember { mutableStateOf(setOf<SessionBarStylePart>()) }
    var capBlocked by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingControlId by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.studio_style_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        SessionBarStylePart.entries.forEach { part ->
            val expanded = part in expandedParts
            val overrideStyle = customization.style.partStyle(part)
            val resolvedStyle = resolved.sessionBar.partStyle(part)
            StylePartSection(
                part = part,
                override = overrideStyle,
                resolved = resolvedStyle,
                expanded = expanded,
                onToggle = {
                    expandedParts = if (expanded) {
                        expandedParts - part
                    } else {
                        expandedParts + part
                    }
                },
                onPickColor = onPickColor,
                onStyleChange = { next ->
                    updateStyle { style -> style.withPart(part, next) }
                },
                onUseAccessible = { suggested ->
                    updateStyle { style ->
                        style.withPart(part, style.partStyle(part).copy(content = suggested))
                    }
                },
            )
            HorizontalDivider()
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.studio_controls_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.studio_controls_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (capBlocked) {
            Text(
                text = stringResource(R.string.studio_control_cap_message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag(StudioEditorTags.CAP_MESSAGE),
            )
        }

        SessionBarSlot.entries.forEach { slot ->
            val slotControls = controls.filter { it.slot == slot }
            Text(
                text = stringResource(slot.labelRes()),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
            if (slotControls.isEmpty()) {
                Text(
                    text = stringResource(R.string.studio_controls_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            slotControls.forEach { control ->
                val index = slotControls.indexOfFirst { it.id == control.id }
                ControlRow(
                    control = control,
                    errors = errors,
                    canMoveUp = index > 0,
                    canMoveDown = index in 0 until slotControls.lastIndex,
                    onToggle = {
                        if (control.enabled) {
                            capBlocked = false
                            updateControl(control.copy(enabled = false))
                        } else if (canEnableControl(controls, control)) {
                            capBlocked = false
                            updateControl(control.copy(enabled = true))
                        } else {
                            capBlocked = true
                        }
                    },
                    onMoveUp = {
                        capBlocked = false
                        updateControls(moveControlWithinSlot(controls, control.id, -1))
                    },
                    onMoveDown = {
                        capBlocked = false
                        updateControls(moveControlWithinSlot(controls, control.id, 1))
                    },
                    onMoveSlot = {
                        capBlocked = false
                        updateControls(moveControlToOtherSlot(controls, control.id))
                    },
                    onEdit = { editingControlId = control.id },
                    onDelete = {
                        capBlocked = false
                        updateControls(controls.filterNot { it.id == control.id })
                    },
                )
            }
        }

        OutlinedButton(
            onClick = { showAddDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(top = 8.dp)
                .testTag(StudioEditorTags.ADD_CONTROL),
        ) {
            Icon(AddIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.studio_add_control))
        }
    }

    if (showAddDialog) {
        AddControlDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { action ->
                val current = state.draft.sessionBar.controls ?: seedControls
                val slot = if (action == SessionBarAction.Collapse) {
                    SessionBarSlot.LEADING
                } else {
                    SessionBarSlot.TRAILING
                }
                val enabled = canEnableNew(current, slot)
                val control = SessionBarControl(
                    id = nextCustomId(current),
                    action = action,
                    slot = slot,
                    enabled = enabled,
                )
                updateControls(current + control)
                capBlocked = !enabled
                showAddDialog = false
            },
        )
    }

    if (editingControlId != null) {
        val control = controls.firstOrNull { it.id == editingControlId }
        if (control != null) {
            ControlEditorDialog(
                control = control,
                snippets = snippets,
                errors = errors,
                baseResolved = baseControlStyle(control.action, resolved.sessionBar),
                onUpdate = { updated -> updateControl(updated) },
                onPickColor = onPickColor,
                onDismiss = { editingControlId = null },
            )
        }
    }
}

@Composable
private fun StylePartSection(
    part: SessionBarStylePart,
    override: PartStyle,
    resolved: ResolvedPartStyle,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    onStyleChange: (PartStyle) -> Unit,
    onUseAccessible: (Int) -> Unit,
) {
    val title = stringResource(part.labelRes)
    val tokenCount = override.tokenCount()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .testTag(StudioEditorTags.part(part))
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (tokenCount > 0) {
                    stringResource(R.string.studio_style_overridden, tokenCount)
                } else {
                    stringResource(R.string.studio_style_inherited)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (expanded) {
                    QuickActionIcons.ChevronUp
                } else {
                    QuickActionIcons.ChevronDown
                },
                contentDescription = stringResource(
                    if (expanded) R.string.studio_style_collapse else R.string.studio_style_expand,
                    title,
                ),
            )
        }
        if (expanded) {
            Column(modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                PartStyleControls(
                    part = part.part,
                    override = override,
                    resolved = resolved,
                    tagPrefix = part.name.lowercase(),
                    onPickColor = onPickColor,
                    onStyleChange = onStyleChange,
                )
                ContrastWarning(
                    prefix = part.name.lowercase(),
                    override = override,
                    resolved = resolved,
                    required = if (requiresTextContrast(part.part)) TEXT_CONTRAST else ICON_CONTRAST,
                    onUseAccessible = onUseAccessible,
                )
                OutlinedButton(
                    onClick = { onStyleChange(PartStyle()) },
                    enabled = override.hasAnyToken(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(StudioEditorTags.partReset(part)),
                ) {
                    Text(stringResource(R.string.studio_style_reset_part))
                }
            }
        }
    }
}

@Composable
private fun PartStyleControls(
    part: ComponentPart,
    override: PartStyle,
    resolved: ResolvedPartStyle,
    tagPrefix: String,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    onStyleChange: (PartStyle) -> Unit,
) {
    PartColorRow(
        label = stringResource(R.string.studio_style_fill),
        color = resolved.fill,
        overridden = override.fill != null,
        tag = StudioEditorTags.color(tagPrefix, "fill"),
        onClick = { onPickColor(resolved.fill) { picked -> onStyleChange(override.copy(fill = picked)) } },
    )
    PartColorRow(
        label = stringResource(R.string.studio_style_content),
        color = resolved.content,
        overridden = override.content != null,
        tag = StudioEditorTags.color(tagPrefix, "content"),
        onClick = {
            onPickColor(resolved.content) { picked -> onStyleChange(override.copy(content = picked)) }
        },
    )
    PartColorRow(
        label = stringResource(R.string.studio_style_outline),
        color = resolved.outline,
        overridden = override.outline != null,
        tag = StudioEditorTags.color(tagPrefix, "outline"),
        onClick = {
            onPickColor(resolved.outline) { picked -> onStyleChange(override.copy(outline = picked)) }
        },
    )
    EditorSlider(
        tag = StudioEditorTags.styleSlider(tagPrefix, "outline_width"),
        title = stringResource(R.string.studio_style_outline_width),
        stateLabel = tokenStatus(override.outlineWidthDp != null),
        value = resolved.outlineWidthDp,
        range = 0..ComponentLimits.MAX_OUTLINE_WIDTH_DP,
        unit = stringResource(R.string.appearance_unit_dp),
        onChange = { onStyleChange(override.copy(outlineWidthDp = it)) },
    )
    EditorSlider(
        tag = StudioEditorTags.styleSlider(tagPrefix, "transparency"),
        title = stringResource(R.string.studio_style_transparency),
        stateLabel = tokenStatus(override.transparencyPercent != null),
        value = resolved.transparencyPercent,
        range = 0..ComponentLimits.MAX_TRANSPARENCY_PERCENT,
        unit = stringResource(R.string.studio_unit_percent),
        onChange = { onStyleChange(override.copy(transparencyPercent = it)) },
    )
    Text(
        text = stringResource(R.string.studio_style_corner_style) + " · " +
            tokenStatus(override.cornerStyle != null),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = resolved.cornerStyle == CornerStyle.ROUNDED,
            onClick = { onStyleChange(override.copy(cornerStyle = CornerStyle.ROUNDED)) },
            label = { Text(stringResource(R.string.studio_style_corner_rounded)) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(StudioEditorTags.cornerStyle(tagPrefix, cut = false)),
        )
        FilterChip(
            selected = resolved.cornerStyle == CornerStyle.CUT,
            onClick = { onStyleChange(override.copy(cornerStyle = CornerStyle.CUT)) },
            label = { Text(stringResource(R.string.studio_style_corner_cut)) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(StudioEditorTags.cornerStyle(tagPrefix, cut = true)),
        )
    }
    EditorSlider(
        tag = StudioEditorTags.styleSlider(tagPrefix, "corner_radius"),
        title = stringResource(R.string.studio_style_corner_radius),
        stateLabel = tokenStatus(override.cornerRadiusDp != null),
        value = resolved.cornerRadiusDp,
        range = 0..ComponentLimits.MAX_CORNER_RADIUS_DP,
        unit = stringResource(R.string.appearance_unit_dp),
        onChange = { onStyleChange(override.copy(cornerRadiusDp = it)) },
    )
    val sizeRange = part.sizeRange
    if (sizeRange != null) {
        EditorSlider(
            tag = StudioEditorTags.styleSlider(tagPrefix, "size"),
            title = stringResource(R.string.studio_style_size),
            stateLabel = tokenStatus(override.size != null),
            value = resolved.size.roundToInt(),
            range = sizeRange.start.roundToInt()..sizeRange.endInclusive.roundToInt(),
            unit = stringResource(R.string.appearance_unit_dp),
            onChange = { onStyleChange(override.copy(size = it.toFloat())) },
        )
    }
}

@Composable
private fun PartColorRow(
    label: String,
    color: Int,
    overridden: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(tag)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label)
            Text(
                text = tokenStatus(overridden),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = colorToHex(color),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(color)),
        )
    }
}

@Composable
private fun EditorSlider(
    tag: String,
    title: String,
    stateLabel: String,
    value: Int,
    range: IntRange,
    unit: String,
    onChange: (Int) -> Unit,
) {
    val minValue = range.first.toFloat()
    val maxValue = range.last.toFloat()
    val shownValue = value.coerceIn(range.first, range.last)
    val sliderState = rememberSliderState(shownValue.toFloat(), trackRange = minValue..maxValue)
    sliderState.value = shownValue.toFloat()
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(title, modifier = Modifier.weight(1f))
        Text(
            text = "$shownValue$unit · $stateLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Slider(
        state = sliderState,
        onValueChange = { raw ->
            val chosen = raw.roundToInt()
            if (chosen != value) onChange(chosen)
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics { contentDescription = title },
    )
}

@Composable
private fun ContrastWarning(
    prefix: String,
    override: PartStyle,
    resolved: ResolvedPartStyle,
    required: Double,
    onUseAccessible: (Int) -> Unit,
) {
    val overridden = override.content != null || override.fill != null
    val ratio = ColorMath.contrastRatio(resolved.content, resolved.fill)
    if (overridden && ratio < required) {
        val suggestion = remember(resolved.content, resolved.fill, required) {
            ColorMath.ensureContrast(resolved.content, resolved.fill, required)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .testTag(StudioEditorTags.contrastWarning(prefix)),
        ) {
            Text(
                text = stringResource(R.string.studio_contrast_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(
                onClick = { onUseAccessible(suggestion) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(StudioEditorTags.contrastFix(prefix)),
            ) {
                Text(stringResource(R.string.studio_contrast_fix))
            }
        }
    }
}

@Composable
private fun ControlRow(
    control: SessionBarControl,
    errors: List<ValidationIssue>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveSlot: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val label = control.label ?: stringResource(defaultLabelRes(control.action))
    val controlErrors = errors.filter { it.path == "sessionBar.control.${control.id}" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag(StudioEditorTags.control(control.id)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = SessionBarIcons.forControl(control),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = behaviorSummary(control.action),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        if (control.enabled) {
                            R.string.studio_control_status_enabled
                        } else {
                            R.string.studio_control_status_disabled
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val toggleDescription = stringResource(
                if (control.enabled) {
                    R.string.studio_control_action_disable
                } else {
                    R.string.studio_control_action_enable
                },
                label,
            )
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = control.enabled,
                        role = Role.Switch,
                        onValueChange = { onToggle() },
                    )
                    .semantics { contentDescription = toggleDescription }
                    .testTag(StudioEditorTags.controlEnable(control.id)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Switch(checked = control.enabled, onCheckedChange = null)
            }
        }
        if (controlErrors.isNotEmpty()) {
            Column(modifier = Modifier.testTag(StudioEditorTags.controlError(control.id))) {
                controlErrors.forEach { issue ->
                    Text(
                        text = validationMessage(issue),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.testTag(StudioEditorTags.controlUp(control.id)),
            ) {
                Icon(
                    imageVector = QuickActionIcons.ChevronUp,
                    contentDescription = stringResource(R.string.studio_control_action_move_up, label),
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.testTag(StudioEditorTags.controlDown(control.id)),
            ) {
                Icon(
                    imageVector = QuickActionIcons.ChevronDown,
                    contentDescription = stringResource(R.string.studio_control_action_move_down, label),
                )
            }
            IconButton(
                onClick = onMoveSlot,
                modifier = Modifier.testTag(StudioEditorTags.controlSlot(control.id)),
            ) {
                Icon(
                    imageVector = SwapHorizIcon,
                    contentDescription = stringResource(
                        if (control.slot == SessionBarSlot.LEADING) {
                            R.string.studio_control_action_move_to_trailing
                        } else {
                            R.string.studio_control_action_move_to_leading
                        },
                        label,
                    ),
                )
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag(StudioEditorTags.controlEdit(control.id)),
            ) {
                Icon(
                    imageVector = EditIcon,
                    contentDescription = stringResource(R.string.studio_control_action_edit, label),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag(StudioEditorTags.controlDelete(control.id)),
            ) {
                Icon(
                    imageVector = DeleteIcon,
                    contentDescription = stringResource(R.string.studio_control_action_delete, label),
                )
            }
        }
    }
}

@Composable
private fun AddControlDialog(
    onDismiss: () -> Unit,
    onAdd: (SessionBarAction) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(StudioEditorTags.ADD_DIALOG),
        title = { Text(stringResource(R.string.studio_add_control_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.studio_add_section_builtin),
                    style = MaterialTheme.typography.titleSmall,
                )
                AddOption("collapse", R.string.studio_add_builtin_collapse, SessionBarAction.Collapse, onAdd)
                AddOption("new_session", R.string.studio_add_builtin_new_session, SessionBarAction.NewSession, onAdd)
                AddOption("new_float", R.string.studio_add_builtin_new_float, SessionBarAction.NewFloat, onAdd)
                AddOption("palette", R.string.studio_add_builtin_palette, SessionBarAction.OpenPalette, onAdd)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.studio_add_section_custom),
                    style = MaterialTheme.typography.titleSmall,
                )
                AddOption(
                    "send_text",
                    R.string.studio_add_custom_send_text,
                    SessionBarAction.SendText("", false),
                    onAdd,
                )
                AddOption(
                    "run_command",
                    R.string.studio_add_custom_run_command,
                    SessionBarAction.RunCommand(""),
                    onAdd,
                )
                AddOption(
                    "insert_snippet",
                    R.string.studio_add_custom_insert_snippet,
                    SessionBarAction.InsertSnippet("", false),
                    onAdd,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.appearance_action_cancel))
            }
        },
    )
}

@Composable
private fun AddOption(
    key: String,
    labelRes: Int,
    action: SessionBarAction,
    onAdd: (SessionBarAction) -> Unit,
) {
    TextButton(
        onClick = { onAdd(action) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(StudioEditorTags.addOption(key)),
    ) {
        Text(stringResource(labelRes), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ControlEditorDialog(
    control: SessionBarControl,
    snippets: List<Snippet>,
    errors: List<ValidationIssue>,
    baseResolved: ResolvedPartStyle,
    onUpdate: (SessionBarControl) -> Unit,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var labelText by remember(control.id) { mutableStateOf(control.label.orEmpty()) }
    val action = control.action
    val controlErrors = errors.filter { it.path == "sessionBar.control.${control.id}" }
    val overrideStyle = control.style ?: PartStyle()
    val resolvedStyle = resolveControlStyle(baseResolved, control.style)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(StudioEditorTags.CONTROL_DIALOG),
        title = { Text(stringResource(R.string.studio_control_editor_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).imePadding()) {
                if (controlErrors.isNotEmpty()) {
                    Column {
                        controlErrors.forEach { issue ->
                            Text(
                                text = validationMessage(issue),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = labelText,
                    onValueChange = { raw ->
                        val capped = raw.take(ComponentLimits.MAX_LABEL_LENGTH)
                        labelText = capped
                        onUpdate(
                            control.copy(
                                label = capped.trim().takeIf { it.isNotEmpty() },
                            ),
                        )
                    },
                    label = { Text(stringResource(R.string.studio_control_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(StudioEditorTags.LABEL_FIELD),
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.studio_control_icon),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val defaultLabel = stringResource(R.string.studio_control_icon_default)
                    FilterChip(
                        selected = control.icon == null,
                        onClick = { onUpdate(control.copy(icon = null)) },
                        label = { Text(defaultLabel) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = defaultLabel }
                            .testTag(StudioEditorTags.icon(null)),
                    )
                    SessionBarIcon.entries.forEach { icon ->
                        val iconLabel = stringResource(icon.labelRes())
                        FilterChip(
                            selected = control.icon == icon,
                            onClick = { onUpdate(control.copy(icon = icon)) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = SessionBarIcons.from(icon),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(iconLabel)
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = iconLabel }
                                .testTag(StudioEditorTags.icon(icon)),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.studio_control_behavior),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (action.isBuiltIn()) {
                    Text(
                        text = stringResource(R.string.studio_control_behavior_fixed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(StudioEditorTags.BEHAVIOR_FIXED),
                    )
                    Text(
                        text = behaviorSummary(action),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.studio_control_action_kind),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CustomActionKind.entries.forEach { kind ->
                            FilterChip(
                                selected = action.matchesKind(kind),
                                onClick = {
                                    if (!action.matchesKind(kind)) {
                                        onUpdate(control.copy(action = action.withKind(kind)))
                                    }
                                },
                                label = { Text(stringResource(kind.labelRes())) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(StudioEditorTags.behavior(kind.key)),
                            )
                        }
                    }
                    when (action) {
                        is SessionBarAction.SendText -> {
                            OutlinedTextField(
                                value = action.text,
                                onValueChange = { text ->
                                    onUpdate(
                                        control.copy(
                                            action = action.copy(
                                                text = text.take(ComponentLimits.MAX_PAYLOAD_LENGTH),
                                            ),
                                        ),
                                    )
                                },
                                label = { Text(stringResource(R.string.studio_control_payload_text)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(StudioEditorTags.PAYLOAD_FIELD),
                            )
                            SubmitToggle(
                                checked = action.submit,
                                onCheckedChange = { submit ->
                                    onUpdate(control.copy(action = action.copy(submit = submit)))
                                },
                            )
                        }
                        is SessionBarAction.RunCommand -> {
                            OutlinedTextField(
                                value = action.command,
                                onValueChange = { command ->
                                    onUpdate(
                                        control.copy(
                                            action = SessionBarAction.RunCommand(
                                                command.take(ComponentLimits.MAX_PAYLOAD_LENGTH),
                                            ),
                                        ),
                                    )
                                },
                                label = { Text(stringResource(R.string.studio_control_payload_command)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(StudioEditorTags.PAYLOAD_FIELD),
                            )
                            Text(
                                text = stringResource(R.string.studio_control_command_submit_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        is SessionBarAction.InsertSnippet -> {
                            Text(
                                text = stringResource(R.string.studio_control_snippet),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (snippets.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.studio_control_no_snippets),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            } else {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    snippets.forEach { snippet ->
                                        FilterChip(
                                            selected = action.snippetId == snippet.id,
                                            onClick = {
                                                onUpdate(
                                                    control.copy(
                                                        action = action.copy(snippetId = snippet.id),
                                                    ),
                                                )
                                            },
                                            label = { Text(snippet.label) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag(StudioEditorTags.snippet(snippet.id)),
                                        )
                                    }
                                }
                            }
                            SubmitToggle(
                                checked = action.submit,
                                onCheckedChange = { submit ->
                                    onUpdate(control.copy(action = action.copy(submit = submit)))
                                },
                            )
                        }
                        else -> Unit
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.studio_control_style) + " · " +
                        tokenStatus(overrideStyle.hasAnyToken()),
                    style = MaterialTheme.typography.titleSmall,
                )
                PartStyleControls(
                    part = ComponentPart.SESSION_CONTROL,
                    override = overrideStyle,
                    resolved = resolvedStyle,
                    tagPrefix = "control",
                    onPickColor = onPickColor,
                    onStyleChange = { next -> onUpdate(control.copy(style = next)) },
                )
                ContrastWarning(
                    prefix = "control",
                    override = overrideStyle,
                    resolved = resolvedStyle,
                    required = ICON_CONTRAST,
                    onUseAccessible = { suggested ->
                        onUpdate(
                            control.copy(
                                style = (control.style ?: PartStyle()).copy(content = suggested),
                            ),
                        )
                    },
                )
                OutlinedButton(
                    onClick = { onUpdate(control.copy(style = null)) },
                    enabled = control.style?.hasAnyToken() == true,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(StudioEditorTags.CONTROL_STYLE_RESET),
                ) {
                    Text(stringResource(R.string.studio_control_style_reset))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(StudioEditorTags.CONTROL_DONE),
            ) {
                Text(stringResource(R.string.studio_control_done))
            }
        },
    )
}

@Composable
private fun SubmitToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .testTag(StudioEditorTags.SUBMIT_TOGGLE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.studio_control_submit),
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

private fun SessionBarStyle.partStyle(part: SessionBarStylePart): PartStyle = when (part) {
    SessionBarStylePart.BAR -> bar
    SessionBarStylePart.TAB_ACTIVE -> tabActive
    SessionBarStylePart.TAB_INACTIVE -> tabInactive
    SessionBarStylePart.INDICATOR -> indicator
    SessionBarStylePart.COLLAPSE -> collapse
    SessionBarStylePart.NEW_SESSION -> newSession
    SessionBarStylePart.ACTION_BUTTON -> actionButton
}

private fun SessionBarStyle.withPart(part: SessionBarStylePart, value: PartStyle): SessionBarStyle =
    when (part) {
        SessionBarStylePart.BAR -> copy(bar = value)
        SessionBarStylePart.TAB_ACTIVE -> copy(tabActive = value)
        SessionBarStylePart.TAB_INACTIVE -> copy(tabInactive = value)
        SessionBarStylePart.INDICATOR -> copy(indicator = value)
        SessionBarStylePart.COLLAPSE -> copy(collapse = value)
        SessionBarStylePart.NEW_SESSION -> copy(newSession = value)
        SessionBarStylePart.ACTION_BUTTON -> copy(actionButton = value)
    }

private fun ResolvedSessionBarStyle.partStyle(part: SessionBarStylePart): ResolvedPartStyle =
    when (part) {
        SessionBarStylePart.BAR -> bar
        SessionBarStylePart.TAB_ACTIVE -> tabActive
        SessionBarStylePart.TAB_INACTIVE -> tabInactive
        SessionBarStylePart.INDICATOR -> indicator
        SessionBarStylePart.COLLAPSE -> collapse
        SessionBarStylePart.NEW_SESSION -> newSession
        SessionBarStylePart.ACTION_BUTTON -> actionButton
    }

private fun PartStyle.hasAnyToken(): Boolean =
    fill != null || content != null || outline != null || outlineWidthDp != null ||
        transparencyPercent != null || cornerStyle != null || cornerRadiusDp != null ||
        size != null

private fun PartStyle.tokenCount(): Int = listOf(
    fill,
    content,
    outline,
    outlineWidthDp,
    transparencyPercent,
    cornerStyle,
    cornerRadiusDp,
    size,
).count { it != null }

@Composable
private fun tokenStatus(overridden: Boolean): String = stringResource(
    if (overridden) R.string.studio_style_token_overridden else R.string.studio_style_token_inherited,
)

private fun requiresTextContrast(part: ComponentPart): Boolean = when (part) {
    ComponentPart.SESSION_BAR,
    ComponentPart.SESSION_TAB_ACTIVE,
    ComponentPart.SESSION_TAB_INACTIVE,
    -> true
    else -> false
}

private fun baseControlStyle(
    action: SessionBarAction,
    styles: ResolvedSessionBarStyle,
): ResolvedPartStyle = when (action) {
    SessionBarAction.Collapse -> styles.collapse
    SessionBarAction.NewSession -> styles.newSession
    else -> styles.actionButton
}

private fun legacyEditorControls(layout: LayoutSettings): List<SessionBarControl> = buildList {
    add(SessionBarControl("builtin.collapse", SessionBarAction.Collapse, SessionBarSlot.LEADING))
    add(SessionBarControl("builtin.new-session", SessionBarAction.NewSession, SessionBarSlot.TRAILING))
    layout.visibleSessionActions.forEach { action ->
        val (id, barAction) = when (action) {
            SessionAction.FLOAT -> "builtin.float" to SessionBarAction.NewFloat
            SessionAction.PALETTE -> "builtin.palette" to SessionBarAction.OpenPalette
        }
        add(SessionBarControl(id, barAction, SessionBarSlot.TRAILING))
    }
}

private fun nextCustomId(controls: List<SessionBarControl>): String {
    val used = controls.map { it.id }.toSet()
    var index = 1
    while ("custom-$index" in used) index++
    return "custom-$index"
}

private fun canEnableControl(controls: List<SessionBarControl>, control: SessionBarControl): Boolean {
    val others = controls.filter { it.enabled && it.id != control.id }
    return others.count { it.slot == control.slot } < ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT &&
        others.size < ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL
}

private fun canEnableNew(controls: List<SessionBarControl>, slot: SessionBarSlot): Boolean {
    val enabled = controls.filter { it.enabled }
    return enabled.count { it.slot == slot } < ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT &&
        enabled.size < ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL
}

private fun moveControlWithinSlot(
    controls: List<SessionBarControl>,
    id: String,
    delta: Int,
): List<SessionBarControl> {
    val slot = controls.firstOrNull { it.id == id }?.slot ?: return controls
    val slotIndices = controls.indices.filter { controls[it].slot == slot }
    val position = slotIndices.indexOfFirst { controls[it].id == id }
    val targetPosition = position + delta
    if (position !in slotIndices.indices || targetPosition !in slotIndices.indices) return controls
    val reordered = controls.toMutableList()
    val from = slotIndices[position]
    val to = slotIndices[targetPosition]
    val moved = reordered[from]
    reordered[from] = reordered[to]
    reordered[to] = moved
    return reordered
}

private fun moveControlToOtherSlot(
    controls: List<SessionBarControl>,
    id: String,
): List<SessionBarControl> {
    val control = controls.firstOrNull { it.id == id } ?: return controls
    val targetSlot = if (control.slot == SessionBarSlot.LEADING) {
        SessionBarSlot.TRAILING
    } else {
        SessionBarSlot.LEADING
    }
    return controls.filterNot { it.id == id } + control.copy(slot = targetSlot)
}

private fun SessionBarSlot.labelRes(): Int = when (this) {
    SessionBarSlot.LEADING -> R.string.studio_slot_leading
    SessionBarSlot.TRAILING -> R.string.studio_slot_trailing
}

private fun SessionBarAction.isBuiltIn(): Boolean = when (this) {
    SessionBarAction.Collapse,
    SessionBarAction.NewSession,
    SessionBarAction.NewFloat,
    SessionBarAction.OpenPalette,
    -> true
    is SessionBarAction.SendText,
    is SessionBarAction.RunCommand,
    is SessionBarAction.InsertSnippet,
    -> false
}

private fun SessionBarAction.matchesKind(kind: CustomActionKind): Boolean = when (kind) {
    CustomActionKind.SEND_TEXT -> this is SessionBarAction.SendText
    CustomActionKind.RUN_COMMAND -> this is SessionBarAction.RunCommand
    CustomActionKind.INSERT_SNIPPET -> this is SessionBarAction.InsertSnippet
}

private fun SessionBarAction.withKind(kind: CustomActionKind): SessionBarAction = when (kind) {
    CustomActionKind.SEND_TEXT -> SessionBarAction.SendText("", false)
    CustomActionKind.RUN_COMMAND -> SessionBarAction.RunCommand("")
    CustomActionKind.INSERT_SNIPPET -> SessionBarAction.InsertSnippet("", false)
}

private fun CustomActionKind.labelRes(): Int = when (this) {
    CustomActionKind.SEND_TEXT -> R.string.session_bar_action_send_text
    CustomActionKind.RUN_COMMAND -> R.string.session_bar_action_run_command
    CustomActionKind.INSERT_SNIPPET -> R.string.session_bar_action_insert_snippet
}

private fun defaultLabelRes(action: SessionBarAction): Int = when (action) {
    SessionBarAction.Collapse -> R.string.action_hide_sessions_bar
    SessionBarAction.NewSession -> R.string.action_new_session
    SessionBarAction.NewFloat -> R.string.action_new_float_session
    SessionBarAction.OpenPalette -> R.string.action_open_command_palette
    is SessionBarAction.SendText -> R.string.session_bar_action_send_text
    is SessionBarAction.RunCommand -> R.string.session_bar_action_run_command
    is SessionBarAction.InsertSnippet -> R.string.session_bar_action_insert_snippet
}

@Composable
private fun behaviorSummary(action: SessionBarAction): String = when (action) {
    SessionBarAction.Collapse -> stringResource(R.string.studio_behavior_collapse)
    SessionBarAction.NewSession -> stringResource(R.string.studio_behavior_new_session)
    SessionBarAction.NewFloat -> stringResource(R.string.studio_behavior_new_float)
    SessionBarAction.OpenPalette -> stringResource(R.string.studio_behavior_palette)
    is SessionBarAction.SendText -> if (action.text.isBlank()) {
        stringResource(
            R.string.studio_behavior_empty,
            stringResource(R.string.studio_behavior_send_text),
        )
    } else {
        stringResource(
            R.string.studio_behavior_payload,
            stringResource(R.string.studio_behavior_send_text),
            action.text,
        )
    }
    is SessionBarAction.RunCommand -> if (action.command.isBlank()) {
        stringResource(
            R.string.studio_behavior_empty,
            stringResource(R.string.studio_behavior_run_command),
        )
    } else {
        stringResource(
            R.string.studio_behavior_payload,
            stringResource(R.string.studio_behavior_run_command),
            action.command,
        )
    }
    is SessionBarAction.InsertSnippet -> if (action.snippetId.isBlank()) {
        stringResource(
            R.string.studio_behavior_empty,
            stringResource(R.string.studio_behavior_insert_snippet),
        )
    } else {
        stringResource(
            R.string.studio_behavior_payload,
            stringResource(R.string.studio_behavior_insert_snippet),
            action.snippetId,
        )
    }
}

private fun SessionBarIcon.labelRes(): Int = when (this) {
    SessionBarIcon.COLLAPSE -> R.string.studio_icon_collapse
    SessionBarIcon.PLUS -> R.string.studio_icon_plus
    SessionBarIcon.TERMINAL -> R.string.studio_icon_terminal
    SessionBarIcon.PROMPT -> R.string.studio_icon_prompt
    SessionBarIcon.PLAY -> R.string.studio_icon_play
    SessionBarIcon.STOP -> R.string.studio_icon_stop
    SessionBarIcon.FOLDER -> R.string.studio_icon_folder
    SessionBarIcon.KEYBOARD -> R.string.studio_icon_keyboard
    SessionBarIcon.SETTINGS -> R.string.studio_icon_settings
    SessionBarIcon.SNIPPET -> R.string.studio_icon_snippet
    SessionBarIcon.MORE -> R.string.studio_icon_more
}

@Composable
private fun validationMessage(issue: ValidationIssue): String = when (issue.kind) {
    ValidationKind.EMPTY_PAYLOAD ->
        stringResource(R.string.studio_validation_empty_payload)
    ValidationKind.EMPTY_KEY_VALUE ->
        stringResource(R.string.studio_validation_empty_key_value)
    ValidationKind.EMPTY_ROW ->
        stringResource(R.string.studio_validation_empty_row)
    ValidationKind.EMPTY_PAGE ->
        stringResource(R.string.studio_validation_empty_page)
    ValidationKind.TOO_MANY_ROWS ->
        stringResource(R.string.studio_validation_too_many_rows, ComponentLimits.MAX_KEY_ROWS)
    ValidationKind.TOO_MANY_KEYS ->
        stringResource(R.string.studio_validation_too_many_keys, ComponentLimits.MAX_KEYS_PER_ROW)
    ValidationKind.TOO_MANY_ENABLED ->
        stringResource(R.string.studio_validation_too_many_enabled)
    ValidationKind.NESTED_POPUP ->
        stringResource(R.string.studio_validation_nested_popup)
}
