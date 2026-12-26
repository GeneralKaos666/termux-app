package com.termux.app.ui.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.bubbleDiameterDp
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.app.ui.theme.floatEnterLayer
import kotlin.math.roundToInt

/**
 * The collapsed floating-terminal bubble: a circular drag target rendered in its own `ComposeView`
 * overlay.
 *
 * Drag reports the per-event pixel delta through [onDrag] as an [IntOffset], which the controller
 * adds to the bubble's `WindowManager.LayoutParams.x/y`. Tap (a down/up with no drag) fires [onTap]
 * to expand the bubble into the terminal window. The composable only detects gestures and reports
 * them; it never touches `WindowManager` itself.
 */
@Composable
fun FloatingBubble(
    onTap: () -> Unit,
    onDrag: (IntOffset) -> Unit,
    onReset: () -> Unit = {},
) {
    val openLabel = stringResource(R.string.float_open_terminal)
    val moveUp = stringResource(R.string.float_bubble_move_up)
    val moveDown = stringResource(R.string.float_bubble_move_down)
    val moveLeft = stringResource(R.string.float_bubble_move_left)
    val moveRight = stringResource(R.string.float_bubble_move_right)
    val resetLabel = stringResource(R.string.float_bubble_reset)
    val step = with(LocalDensity.current) { 24.dp.roundToPx() }
    TermuxShellTheme {
        val diameter = bubbleDiameterDp(LocalAppCustomization.current.layout.bubbleSize).dp
        Box(
            modifier = Modifier
                .size(diameter)
                .floatEnterLayer()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                // One merged node: the parent owns the click and the child's icon must not add a
                // second unlabelled focus stop.
                .semantics(mergeDescendants = true) {
                    contentDescription = openLabel
                    role = Role.Button
                    onClick { onTap(); true }
                    customActions = listOf(
                        CustomAccessibilityAction(moveUp) {
                            onDrag(IntOffset(0, -step)); true
                        },
                        CustomAccessibilityAction(moveDown) {
                            onDrag(IntOffset(0, step)); true
                        },
                        CustomAccessibilityAction(moveLeft) {
                            onDrag(IntOffset(-step, 0)); true
                        },
                        CustomAccessibilityAction(moveRight) {
                            onDrag(IntOffset(step, 0)); true
                        },
                        CustomAccessibilityAction(resetLabel) {
                            onReset(); true
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onTap() })
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(IntOffset(dragAmount.x.roundToInt(), dragAmount.y.roundToInt()))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ShellIcons.TerminalWindow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
