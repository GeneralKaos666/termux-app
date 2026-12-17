@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.ResolvedSessionBarStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.app.ui.materialIcon
import com.termux.app.ui.sessions.SessionBarIcons

private val EditIcon: ImageVector = materialIcon(
    "Edit",
    "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41" +
        "l-2.34-2.34a.9959.9959 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
)

private val DeleteIcon: ImageVector = materialIcon(
    "Delete",
    "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
)

private val SwapHorizIcon: ImageVector = materialIcon(
    "SwapHoriz",
    "M6.99 11L3 15l3.99 4v-3H14v-2H6.99v-3zM21 9l-3.99-4v3H10v2h7.01v3L21 9z",
)

@Composable
internal fun ControlRow(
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
    val label = control.displayLabel()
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

internal fun baseControlStyle(
    action: SessionBarAction,
    styles: ResolvedSessionBarStyle,
): ResolvedPartStyle = when (action) {
    SessionBarAction.Collapse -> styles.collapse
    SessionBarAction.NewSession -> styles.newSession
    else -> styles.actionButton
}

internal fun nextCustomId(controls: List<SessionBarControl>): String {
    val used = controls.map { it.id }.toSet()
    var index = 1
    while ("custom-$index" in used) index++
    return "custom-$index"
}

internal fun canEnableControl(controls: List<SessionBarControl>, control: SessionBarControl): Boolean {
    val others = controls.filter { it.enabled && it.id != control.id }
    return others.count { it.slot == control.slot } < ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT &&
        others.size < ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL
}

internal fun canEnableNew(controls: List<SessionBarControl>, slot: SessionBarSlot): Boolean {
    val enabled = controls.filter { it.enabled }
    return enabled.count { it.slot == slot } < ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT &&
        enabled.size < ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL
}

internal fun canMoveEnabledToSlot(
    controls: List<SessionBarControl>,
    control: SessionBarControl,
    targetSlot: SessionBarSlot,
): Boolean {
    if (!control.enabled) return true
    val others = controls.filter { it.enabled && it.id != control.id }
    return others.count { it.slot == targetSlot } < ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT &&
        others.size < ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL
}

internal fun moveControlWithinSlot(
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

internal fun moveControlToOtherSlot(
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

internal fun SessionBarSlot.labelRes(): Int = when (this) {
    SessionBarSlot.LEADING -> R.string.studio_slot_leading
    SessionBarSlot.TRAILING -> R.string.studio_slot_trailing
}

@Composable
internal fun SessionBarControl.displayLabel(): String {
    val customLabel = label?.takeIf { it.isNotBlank() }
    return customLabel ?: stringResource(defaultLabelRes(action))
}

internal fun defaultLabelRes(action: SessionBarAction): Int = when (action) {
    SessionBarAction.Collapse -> R.string.action_hide_sessions_bar
    SessionBarAction.NewSession -> R.string.action_new_session
    SessionBarAction.NewFloat -> R.string.action_new_float_session
    SessionBarAction.OpenPalette -> R.string.action_open_command_palette
    is SessionBarAction.SendText -> R.string.session_bar_action_send_text
    is SessionBarAction.RunCommand -> R.string.session_bar_action_run_command
    is SessionBarAction.InsertSnippet -> R.string.session_bar_action_insert_snippet
}

@Composable
internal fun behaviorSummary(action: SessionBarAction): String = when (action) {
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

internal fun SessionBarIcon.labelRes(): Int = when (this) {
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
