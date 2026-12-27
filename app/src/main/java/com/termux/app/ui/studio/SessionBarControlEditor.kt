@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.customization.component.resolveControlStyle
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.hasAnyToken
import com.termux.app.ui.sessions.SessionBarIcons

internal fun pickerCellBorderColor(selected: Boolean, scheme: ColorScheme): Color =
    if (selected) scheme.primary else scheme.outline

private enum class CustomActionKind(val key: String) {
    SEND_TEXT("send_text"),
    RUN_COMMAND("run_command"),
    INSERT_SNIPPET("insert_snippet"),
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

@Composable
internal fun AddControlDialog(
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
internal fun ControlEditorDialog(
    control: SessionBarControl,
    snippets: List<Snippet>,
    errors: List<ValidationIssue>,
    baseResolved: ResolvedPartStyle,
    onUpdate: (SessionBarControl) -> Unit,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var labelText by remember(control.id) { mutableStateOf(control.label.orEmpty()) }
    var iconQuery by remember(control.id) { mutableStateOf("") }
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
                            ValidationIssueText(issue)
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
                val iconLabels = SessionBarIcon.entries.associateWith { stringResource(it.labelRes()) }
                val defaultLabel = stringResource(R.string.studio_control_icon_default)
                val selectedIconLabel = control.icon?.let { iconLabels.getValue(it) } ?: defaultLabel
                Text(
                    text = stringResource(R.string.studio_control_icon) + ": " + selectedIconLabel,
                    style = MaterialTheme.typography.titleSmall,
                )
                val normalizedQuery = iconQuery.trim()
                val matchingIcons = SessionBarIcon.entries.filter { icon ->
                    normalizedQuery.isEmpty() ||
                        iconLabels.getValue(icon).contains(normalizedQuery, ignoreCase = true)
                }
                val showDefault = normalizedQuery.isEmpty() ||
                    defaultLabel.contains(normalizedQuery, ignoreCase = true)
                OutlinedTextField(
                    value = iconQuery,
                    onValueChange = { iconQuery = it },
                    label = { Text(stringResource(R.string.studio_control_icon_search)) },
                    leadingIcon = {
                        Icon(
                            imageVector = com.termux.app.ui.ShellIcons.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_editor_icon_search_field"),
                )
                Spacer(Modifier.height(8.dp))
                if (showDefault) {
                    FilterChip(
                        selected = control.icon == null,
                        onClick = { onUpdate(control.copy(icon = null)) },
                        label = { Text(defaultLabel) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = defaultLabel }
                            .testTag(StudioEditorTags.icon(null)),
                    )
                }
                if (matchingIcons.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        matchingIcons.forEach { icon ->
                            val iconLabel = iconLabels.getValue(icon)
                            val selected = control.icon == icon
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = pickerCellBorderColor(selected, MaterialTheme.colorScheme),
                                        shape = MaterialTheme.shapes.medium,
                                    )
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = { onUpdate(control.copy(icon = icon)) },
                                    )
                                    .semantics { contentDescription = iconLabel }
                                    .testTag(StudioEditorTags.icon(icon)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = SessionBarIcons.from(icon),
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                } else if (!showDefault) {
                    Text(
                        text = stringResource(R.string.studio_control_icon_no_match),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                        text = behaviorSummary(action, snippets),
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
                            StudioToggleRow(
                                text = R.string.studio_control_submit,
                                checked = action.submit,
                                onCheckedChange = { submit ->
                                    onUpdate(control.copy(action = action.copy(submit = submit)))
                                },
                                tag = StudioEditorTags.SUBMIT_TOGGLE,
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
                            StudioToggleRow(
                                text = R.string.studio_control_submit,
                                checked = action.submit,
                                onCheckedChange = { submit ->
                                    onUpdate(control.copy(action = action.copy(submit = submit)))
                                },
                                tag = StudioEditorTags.SUBMIT_TOGGLE,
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
                    shape = MaterialTheme.shapes.medium,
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
