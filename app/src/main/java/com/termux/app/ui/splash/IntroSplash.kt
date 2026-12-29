package com.termux.app.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import kotlinx.coroutines.delay

private const val WORD = "termux"
private const val TYPING_MS = 420

/** The splash follows the resolved shell scheme so Light brightness does not flash a black screen. */
internal data class IntroSplashColors(
    val background: Color,
    val onBackground: Color,
    val primary: Color,
)

internal fun introSplashColors(scheme: ColorScheme): IntroSplashColors = IntroSplashColors(
    background = scheme.background,
    onBackground = scheme.onBackground,
    primary = scheme.primary,
)

/**
 * The cold-start intro: a terminal prompt with the word `termux` typed out, then the whole overlay
 * fades away. Skipped entirely when animations are disabled, so it never delays a user who asked
 * for no motion.
 *
 * @param onDone Called once the intro has run; the caller clears its visible flag.
 */
@Composable
fun IntroSplash(visible: Boolean, onDone: () -> Unit) {
    val animationsEnabled = LocalShellAnimationsEnabled.current
    val duration = splashDurationMs(animationsEnabled)
    val currentOnDone by rememberUpdatedState(onDone)
    val colors = introSplashColors(MaterialTheme.colorScheme)

    // Back during the intro leaves it the same way the timer does instead of closing the app.
    BackHandler(enabled = visible) { currentOnDone() }

    AnimatedVisibility(
        visible = visible,
        // Reduced motion must not flash the intro in either direction.
        enter = if (animationsEnabled) fadeIn(tween(120, easing = ShellEaseOut)) else EnterTransition.None,
        exit = fadeOut(tween(if (animationsEnabled) 180 else 0, easing = ShellEaseOut)),
    ) {
        var typedCount by remember { mutableIntStateOf(if (duration == 0) WORD.length else 0) }

        LaunchedEffect(duration) {
            if (duration == 0) {
                onDone()
                return@LaunchedEffect
            }
            animate(0f, WORD.length.toFloat(), animationSpec = tween(TYPING_MS)) { value, _ ->
                typedCount = value.toInt()
            }
            delay((duration - TYPING_MS).coerceAtLeast(0).toLong())
            onDone()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                // The intro is painted over the shell, so it must consume touches or a tap during
                // the animation reaches the Install/Skip buttons or the terminal below. A
                // completed tap still finishes the intro at once instead of waiting out the timer.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        down.consume()
                        val up = waitForUpOrCancellation(PointerEventPass.Initial)
                        if (up != null) {
                            up.consume()
                            currentOnDone()
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = "> ",
                    color = colors.primary,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = WORD.take(typedCount),
                    color = colors.onBackground,
                    style = MaterialTheme.typography.titleLarge,
                )
                Cursor(animationsEnabled, colors.onBackground)
            }
        }
    }
}

/** A block cursor that blinks while the word is typed; solid when animations are off. */
@Composable
private fun Cursor(animationsEnabled: Boolean, color: Color) {
    val alpha = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "splashCursor")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable<Float>(tween(480), RepeatMode.Reverse),
            label = "splashCursorAlpha",
        )
        value
    } else {
        val value by animateFloatAsState(1f, label = "splashCursorStatic")
        value
    }
    Box(
        modifier = Modifier
            .padding(start = 2.dp)
            .width(10.dp)
            .height(20.dp)
            .background(color.copy(alpha = alpha)),
    )
}
