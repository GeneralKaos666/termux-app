package com.termux.app.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Dialog properties for full-screen shell overlays that draw their own insets. */
internal val FullscreenShellDialogProperties = DialogProperties(
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false,
)

/**
 * A dialog that stays composed until its exit transition finishes.
 *
 * Conditional composition (`if (!visible) return`) removes a Dialog in the same frame that the
 * state flips, which makes every exit animation unreachable. This wrapper owns the visibility
 * transition; callers keep it in the tree and pass [visible].
 */
@Composable
fun AnimatedShellDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    val transition = remember { MutableTransitionState(visible) }
    LaunchedEffect(visible) {
        if (transition.targetState != visible) transition.targetState = visible
    }
    if (!transition.currentState && !transition.targetState) return

    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        AnimatedVisibility(
            visibleState = transition,
            enter = shellEnterTransition(),
            exit = shellExitTransition(),
        ) {
            content()
        }
    }
}
