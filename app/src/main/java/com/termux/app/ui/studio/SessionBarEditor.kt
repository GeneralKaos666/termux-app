@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.customization.component.legacySessionBarControls
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.materialIcon
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalChromePalette

private val AddIcon: ImageVector = materialIcon("Add", "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")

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
    val seedControls = remember(layout) { legacySessionBarControls(layout) }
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
                        val targetSlot = if (control.slot == SessionBarSlot.LEADING) {
                            SessionBarSlot.TRAILING
                        } else {
                            SessionBarSlot.LEADING
                        }
                        if (canMoveEnabledToSlot(controls, control, targetSlot)) {
                            capBlocked = false
                            updateControls(moveControlToOtherSlot(controls, control.id))
                        } else {
                            capBlocked = true
                        }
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
