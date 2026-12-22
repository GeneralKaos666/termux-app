package com.termux.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.app.ui.sessions.SessionIcons
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.ShellMotion
import kotlin.math.roundToInt

/** Test tags of the two floating shell handles. */
internal object ShellHandleTags {
    const val SESSIONS = "shell_handle_sessions"
    const val KEYS = "shell_handle_keys"
}

/** Distance a screen-reader move action shifts a handle. */
private val HandleMoveStep = 24.dp

/** Saves a dropped handle corner across rotation; a null position means the default corner. */
private val HandlePositionSaver = listSaver<HandlePosition?, Float>(
    save = { position ->
        if (position == null) emptyList() else listOf(position.x, position.y)
    },
    restore = { saved ->
        if (saved.size == 2) HandlePosition(saved[0], saved[1]) else null
    },
)

/**
 * Both floating chevron handles (sessions restore and extra-keys restore) in one full-shell
 * overlay, so either can be dragged anywhere over the terminal and the bars.
 *
 * The dropped positions are saved across rotation and survive the bars' expand/collapse for the
 * life of the process; a fresh launch starts them in their corners again. A drag reports an
 * already clamped position, and the accessibility reset action returns the handle to its corner.
 *
 * The chevron still toggles its bar on tap; drag and tap share the button, like the floating
 * terminal bubble. Dragging is pointer-only, so each handle also exposes TalkBack/switch-access
 * move actions and a reset action.
 */
@Composable
internal fun ShellHandleLayer(
    sessionsVisible: () -> Boolean,
    keysVisible: () -> Boolean,
    sessionsAtTop: Boolean,
    extraKeysExpanded: Boolean,
    bottomObstructionPx: Int,
    keysBottomObstructionPx: Int = bottomObstructionPx,
    bellFlash: Boolean,
    onExpandSessions: () -> Unit,
    onToggleKeys: () -> Unit,
    animationsEnabled: Boolean,
) {
    // Above the AnimatedVisibility content, so a dropped spot survives the handle leaving
    // composition while its bar is expanded. Saved, so rotation keeps the spot instead of resetting
    // it to the corner.
    var sessionsPosition by rememberSaveable(stateSaver = HandlePositionSaver) {
        mutableStateOf<HandlePosition?>(null)
    }
    var keysPosition by rememberSaveable(stateSaver = HandlePositionSaver) {
        mutableStateOf<HandlePosition?>(null)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val baseFrame = HandleFrame(
            widthPx = constraints.maxWidth.toFloat(),
            heightPx = constraints.maxHeight.toFloat(),
            handleSizePx = with(density) { ShellHandleSize.toPx() },
            marginPx = with(density) { ShellHandleMargin.toPx() },
            // The bars at the bottom of the shell take that space, so a handle parked in the bottom
            // corner rests just above them instead of under them. A collapsed bar measures zero.
            bottomObstructionPx = bottomObstructionPx.toFloat(),
        )
        // The keys handle is the restore affordance only, so it rests at the bottom edge of the
        // terminal (above a bottom sessions bar when that is expanded) while the keys are collapsed.
        val frame = baseFrame
        val keysFrame = baseFrame.copy(bottomObstructionPx = keysBottomObstructionPx.toFloat())

        AnimatedVisibility(
            visible = sessionsVisible(),
            enter = if (animationsEnabled) {
                fadeIn(tween(120, delayMillis = 120, easing = ShellEaseOut))
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(80, easing = ShellEaseOut))
            } else {
                ExitTransition.None
            },
        ) {
            FloatingShellHandle(
                tag = ShellHandleTags.SESSIONS,
                icon = if (sessionsAtTop) SessionIcons.ChevronDown else SessionIcons.ChevronUp,
                contentDescription = stringResource(R.string.action_show_sessions_bar),
                frame = frame,
                position = sessionsPosition?.let(frame::clamp)
                    ?: frame.defaultPosition(atTop = sessionsAtTop),
                onMove = { sessionsPosition = frame.clamp(it) },
                onReset = { sessionsPosition = null },
                onClick = onExpandSessions,
                containerColor = if (bellFlash) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            )
        }

        AnimatedVisibility(
            visible = keysVisible(),
            enter = if (animationsEnabled) {
                fadeIn(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut))
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut))
            } else {
                ExitTransition.None
            },
        ) {
            FloatingShellHandle(
                tag = ShellHandleTags.KEYS,
                icon = if (extraKeysExpanded) QuickActionIcons.ChevronDown else QuickActionIcons.ChevronUp,
                contentDescription = stringResource(
                    if (extraKeysExpanded) R.string.action_hide_keys else R.string.action_show_keys,
                ),
                frame = keysFrame,
                position = keysPosition?.let(keysFrame::clamp)
                    ?: keysFrame.defaultPosition(atTop = false),
                onMove = { keysPosition = keysFrame.clamp(it) },
                onReset = { keysPosition = null },
                onClick = onToggleKeys,
                containerColor = MaterialTheme.colorScheme.surface,
            )
        }
    }
}

/**
 * One draggable shell handle: a [ShellHandleButton] whose offset is the top-start corner reported
 * by [position], plus drag detection and the accessibility move/reset actions.
 */
@Composable
private fun FloatingShellHandle(
    tag: String,
    icon: ImageVector,
    contentDescription: String,
    frame: HandleFrame,
    position: HandlePosition,
    onMove: (HandlePosition) -> Unit,
    onReset: () -> Unit,
    onClick: () -> Unit,
    containerColor: Color,
) {
    val current by rememberUpdatedState(position)
    val moveTo by rememberUpdatedState(onMove)
    val resetTo by rememberUpdatedState(onReset)
    val step = with(LocalDensity.current) { HandleMoveStep.roundToPx() }
    val moveUp = stringResource(R.string.float_move_up)
    val moveDown = stringResource(R.string.float_move_down)
    val moveLeft = stringResource(R.string.float_move_left)
    val moveRight = stringResource(R.string.float_move_right)
    val resetPosition = stringResource(R.string.shell_handle_reset_position)

    ShellHandleButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        containerColor = containerColor,
        modifier = Modifier
            .testTag(tag)
            .offset { IntOffset(current.x.roundToInt(), current.y.roundToInt()) }
            .pointerInput(Unit) {
                // Accumulate against the drag's own start: several move events can arrive before
                // the hoisted position has recomposed, and adding each delta to the last reported
                // position would then lose most of a fast drag.
                var dragged: HandlePosition? = null
                detectDragGestures(
                    onDragStart = { dragged = current },
                    onDragEnd = { dragged = null },
                    onDragCancel = { dragged = null },
                ) { change, dragAmount ->
                    change.consume()
                    val start = dragged ?: current
                    val next = HandlePosition(start.x + dragAmount.x, start.y + dragAmount.y)
                    dragged = next
                    moveTo(next)
                }
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(moveUp) { moveTo(current.offsetBy(0f, -step.toFloat())); true },
                    CustomAccessibilityAction(moveDown) { moveTo(current.offsetBy(0f, step.toFloat())); true },
                    CustomAccessibilityAction(moveLeft) { moveTo(current.offsetBy(-step.toFloat(), 0f)); true },
                    CustomAccessibilityAction(moveRight) { moveTo(current.offsetBy(step.toFloat(), 0f)); true },
                    CustomAccessibilityAction(resetPosition) { resetTo(); true },
                )
            },
    )
}

private fun HandlePosition.offsetBy(dx: Float, dy: Float) = HandlePosition(x + dx, y + dy)
