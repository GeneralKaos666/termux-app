package com.termux.app.ui.terminal

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.ui.ShellIcons

/** One row in the terminal's More menu. */
data class TerminalAction(
    val label: String,
    val enabled: Boolean = true,
    val checked: Boolean = false,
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

/** The terminal's long-press / MENU / More… menu, in the app-wide chrome theme. */
@Composable
internal fun TerminalActionsMenu(state: TerminalActionsState) {
    DropdownMenu(expanded = state.expanded, onDismissRequest = state::dismiss) {
        state.actions.forEach { action ->
            DropdownMenuItem(
                text = { Text(action.label) },
                enabled = action.enabled,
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
