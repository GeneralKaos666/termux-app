package com.termux.app.ui.terminal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.terminal.LinkAction
import kotlinx.coroutines.launch

/**
 * The bottom sheet shown when a link is tapped and the user asked to confirm first: the URL, then
 * one row per action that applies to it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
fun LinkActionSheet(
    state: LinkActionState,
    onAction: (LinkAction, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    if (!state.visible && !sheetState.isVisible) return

    // The scrim and back gesture call this, not the action rows: hide the sheet state first, or the
    // sheet stays composed while only the activity's visible flag flips.
    val dismissSheet: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = dismissSheet, sheetState = sheetState) {
        Column(modifier = Modifier) {
            Text(
                text = state.url,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .semantics { contentDescription = state.url },
            )
            state.actions.forEach { action ->
                Text(
                    text = stringResource(action.labelRes()),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                            scope.launch {
                                sheetState.hide()
                                onAction(action, state.url)
                            }
                        }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                )
            }
        }
    }
}

private fun LinkAction.labelRes(): Int = when (this) {
    LinkAction.OPEN -> R.string.link_action_open
    LinkAction.COPY -> R.string.link_action_copy
    LinkAction.SHARE -> R.string.link_action_share
}
