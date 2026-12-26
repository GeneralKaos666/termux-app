package com.termux.app.ui.floating

import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.R
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.materialIcon
import com.termux.app.ui.theme.LocalChromeTransparency
import com.termux.app.ui.theme.chromeSurfaceAlpha
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.app.ui.theme.floatEnterLayer
import kotlin.math.roundToInt

/**
 * The expanded floating terminal window: a header (drag handle + collapse/keyboard/close icons)
 * over the embedded [terminalView] (a `com.termux.view.TerminalView`), with a resize corner at the
 * bottom-end.
 *
 * Gestures are detected and reported only — the controller applies them to `WindowManager.LayoutParams`:
 * a header drag reports the per-event pixel delta through [onDrag] (added to `x/y`), and the resize
 * corner reports the per-event size delta through [onResize] (added to `width/height`, then clamped
 * via [FloatWindowGeometry]). [onCollapse], [onClose] and [onToggleKeyboard] fire on their header icons.
 *
 * The embedded terminal is the single leaf Android view, so the Compose host is made non-focusable
 * (the same [SideEffect] as [com.termux.app.ui.ShellHost]) to keep the IME input connection bound to
 * the terminal rather than the host.
 */
@Composable
fun FloatingWindow(
    terminalView: View,
    onDrag: (IntOffset) -> Unit,
    onDragEnd: () -> Unit,
    onResize: (IntSize) -> Unit,
    onResizeEnd: () -> Unit,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    onToggleKeyboard: () -> Unit,
) {
    val hostView = LocalView.current
    var confirmClose by remember { mutableStateOf(false) }

    TermuxShellTheme {
        val surfaceAlpha = chromeSurfaceAlpha(LocalChromeTransparency.current)
        val windowShape = MaterialTheme.shapes.large
        Box(
            modifier = Modifier
                .fillMaxSize()
                .floatEnterLayer()
                .clip(windowShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha))
                .border(1.dp, MaterialTheme.colorScheme.outline, windowShape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (confirmClose) {
                            Modifier.semantics { hideFromAccessibility() }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                FloatingWindowHeader(
                    onDrag = onDrag,
                    onDragEnd = onDragEnd,
                    onCollapse = onCollapse,
                    onToggleKeyboard = onToggleKeyboard,
                    // Closing ends the floating session, so ask first: the close glyph sits next to
                    // the keyboard and collapse actions.
                    onClose = { confirmClose = true },
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    AndroidView(factory = { terminalView }, modifier = Modifier.fillMaxSize())

                    ResizeHandle(
                        onResize = onResize,
                        onResizeEnd = onResizeEnd,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }

            FloatCloseConfirmation(
                visible = confirmClose,
                onCancel = {
                    confirmClose = false
                    terminalView.requestFocus()
                },
                onClose = {
                    confirmClose = false
                    onClose()
                },
            )
        }
    }

    SideEffect {
        // Hand focus to descendants (see ShellHost): the AndroidComposeView host would otherwise
        // keep focus and steal the terminal's IME input connection, so the soft keyboard would
        // never bind to the embedded terminal.
        hostView.isFocusable = false
        hostView.isFocusableInTouchMode = false
        (hostView as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
    }

}

/** The window header: a drag handle and the collapse/keyboard/close actions. */
@Composable
private fun FloatingWindowHeader(
    onDrag: (IntOffset) -> Unit,
    onDragEnd: () -> Unit,
    onCollapse: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onClose: () -> Unit,
) {
    val step = with(LocalDensity.current) { MOVE_STEP.roundToPx() }
    val moveUp = stringResource(R.string.float_move_up)
    val moveDown = stringResource(R.string.float_move_down)
    val moveLeft = stringResource(R.string.float_move_left)
    val moveRight = stringResource(R.string.float_move_right)
    val moveWindowLabel = stringResource(R.string.float_move_window)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HeaderHeight)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                ) { change, dragAmount ->
                    change.consume()
                    onDrag(IntOffset(dragAmount.x.roundToInt(), dragAmount.y.roundToInt()))
                }
            }
            // Dragging is the fast path; these actions give switch-access and TalkBack users a
            // way to move the window without a pointer gesture.
            .semantics {
                contentDescription = moveWindowLabel
                customActions = listOf(
                    CustomAccessibilityAction(moveUp) { onDrag(IntOffset(0, -step)); onDragEnd(); true },
                    CustomAccessibilityAction(moveDown) { onDrag(IntOffset(0, step)); onDragEnd(); true },
                    CustomAccessibilityAction(moveLeft) { onDrag(IntOffset(-step, 0)); onDragEnd(); true },
                    CustomAccessibilityAction(moveRight) { onDrag(IntOffset(step, 0)); onDragEnd(); true },
                )
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = WindowIcons.DragHandle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.weight(1f))
        HeaderButton(WindowIcons.Minimize, contentDescription = stringResource(R.string.float_collapse), onClick = onCollapse)
        Spacer(Modifier.width(8.dp))
        HeaderButton(ShellIcons.Keyboard, contentDescription = stringResource(R.string.float_keyboard), onClick = onToggleKeyboard)
        Spacer(Modifier.width(8.dp))
        HeaderButton(ShellIcons.Close, contentDescription = stringResource(R.string.float_close), onClick = onClose)
    }
}

/** A header action button: a plain clickable icon in an explicit 48dp target. */
@Composable
private fun HeaderButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val view = LocalView.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * The bottom-end resize corner: a diagonal grip whose drag reports the per-event size delta through
 * [onResize].
 */
@Composable
private fun ResizeHandle(
    onResize: (IntSize) -> Unit,
    onResizeEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gripColor = MaterialTheme.colorScheme.onSurfaceVariant
    val resizeDescription = stringResource(R.string.float_resize)
    val growLabel = stringResource(R.string.float_resize_grow)
    val shrinkLabel = stringResource(R.string.float_resize_shrink)
    val step = with(LocalDensity.current) { MOVE_STEP.roundToPx() }
    Box(
        modifier = modifier
            .size(ResizeHandleSize)
            .semantics {
                contentDescription = resizeDescription
                customActions = listOf(
                    CustomAccessibilityAction(growLabel) {
                        onResize(IntSize(step, step)); onResizeEnd(); true
                    },
                    CustomAccessibilityAction(shrinkLabel) {
                        onResize(IntSize(-step, -step)); onResizeEnd(); true
                    },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onResizeEnd() },
                    onDragCancel = { onResizeEnd() },
                ) { change, dragAmount ->
                    change.consume()
                    onResize(IntSize(dragAmount.x.roundToInt(), dragAmount.y.roundToInt()))
                }
            }
            .drawBehind {
                val stroke = ResizeStrokeWidth.toPx()
                for (i in 0 until ResizeLineCount) {
                    val inset = (ResizeLineInset + ResizeLineStep * i).toPx()
                    drawLine(
                        color = gripColor,
                        start = Offset(size.width - inset, size.height),
                        end = Offset(size.width, size.height - inset),
                        strokeWidth = stroke,
                    )
                }
            },
    )
}

/**
 * The in-window close confirmation. It is not an [android.app.AlertDialog]: the floating terminal
 * lives in an overlay service window, and a Dialog built from that context fails with
 * BadTokenException ("token null is not valid"), so the panel stays inside the existing window.
 */
@Composable
internal fun FloatCloseConfirmation(
    visible: Boolean,
    onCancel: () -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val title = stringResource(R.string.float_close_title)
    LaunchedEffect(visible) {
        if (visible) runCatching { focusRequester.requestFocus() }
    }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.96f, animationSpec = tween(200)),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.96f, animationSpec = tween(120)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Consume every pointer event while the panel is up: the terminal below is a
                // separate Android view, and an unhandled tap would otherwise reach it.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        },
                )
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("float_close_confirmation")
                        .focusRequester(focusRequester)
                        .focusable()
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            if (event.key == Key.Escape ||
                                event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK
                            ) {
                                onCancel()
                                true
                            } else {
                                false
                            }
                        }
                        .semantics {
                            paneTitle = title
                            isTraversalGroup = true
                        },
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val stacked = maxWidth < 280.dp || maxHeight < 260.dp
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(if (stacked) 12.dp else 16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.float_close_message),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(if (stacked) 8.dp else 16.dp))
                            val buttons: @Composable () -> Unit = {
                                TextButton(
                                    onClick = onCancel,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.float_close_cancel))
                                }
                                TextButton(
                                    onClick = onClose,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.float_close))
                                }
                            }
                            if (stacked) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    buttons()
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    buttons()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Vector icons for the window header, drawn from 24x24 Material icon path data (Apache 2.0). */
private object WindowIcons {
    val DragHandle: ImageVector = materialIcon(
        "DragHandle",
        "M20 9H4v2h16V9zM4 15h16v-2H4v2z",
    )

    val Minimize: ImageVector = materialIcon(
        "Minimize",
        "M6 19h12v2H6z",
    )
}

private val HeaderHeight = 56.dp
private val ResizeHandleSize = 48.dp
private val ResizeStrokeWidth = 1.5.dp
private val ResizeLineInset = 7.dp
private val ResizeLineStep = 9.dp
private const val ResizeLineCount = 3

/** Step applied by the accessibility move/resize actions. */
private val MOVE_STEP = 24.dp
