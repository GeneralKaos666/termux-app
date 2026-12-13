package com.termux.app.ui.terminal

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.theme.AnimatedShellDialog

/** One row in the terminal's More menu. */
data class TerminalAction(
    /** Stable identity for the row; labels are localised and may repeat. */
    val id: String,
    val label: String,
    val enabled: Boolean = true,
    val checked: Boolean = false,
    val checkable: Boolean = false,
    val onSelect: () -> Unit,
)

/** Visibility and contents of the terminal More menu, driven by the activity. */
class TerminalActionsState {

    var expanded by mutableStateOf(false)
        private set

    var actions by mutableStateOf<List<TerminalAction>>(emptyList())
        private set

    /** Opens the menu with [actions]; replacing the list avoids stale enabled/checked state. */
    fun show(actions: List<TerminalAction>) {
        this.actions = actions
        expanded = true
    }

    fun dismiss() {
        expanded = false
    }
}

/**
 * The terminal's long-press / MENU / More… menu, in the app-wide chrome theme.
 *
 * A centered dialog, not a dropdown anchored to the terminal: the old context menu appeared in
 * front of the user, and a long action list anchored to a top-left corner lands against the edge.
 */
@Composable
internal fun TerminalActionsMenu(state: TerminalActionsState) {
    AnimatedShellDialog(
        visible = state.expanded,
        onDismissRequest = state::dismiss,
        properties = DialogProperties(dismissOnClickOutside = true),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 320.dp)
                    .heightIn(max = 480.dp),
            ) {
                items(state.actions, key = { it.id }) { action ->
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        enabled = action.enabled,
                        modifier = Modifier.semantics {
                            if (action.checkable) {
                                toggleableState = if (action.checked) {
                                    ToggleableState.On
                                } else {
                                    ToggleableState.Off
                                }
                            }
                        },
                        leadingIcon = if (action.checked) {
                            { Icon(ShellIcons.Check, contentDescription = null) }
                        } else {
                            null
                        },
                        onClick = {
                            state.dismiss()
                            action.onSelect()
                        },
                    )
                }
            }
        }
    }
}
