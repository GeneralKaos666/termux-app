package com.termux.app.ui.indicator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.indicator.IndicatorSettings
import com.termux.app.domain.customization.indicator.placeIndicator
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.ShellMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Semantics test tags of the session indicator overlay and its parts. */
object SessionIndicatorTags {
    const val ROOT = "session_indicator_overlay"
    const val CARD = "session_indicator_card"
    const val ICON = "session_indicator_icon"
    const val EVENT_GLYPH = "session_indicator_event_glyph"
}

/**
 * Safe bounds for the indicator, excluding the IME inset: the activity root already shrinks above
 * the keyboard, so keeping the IME bottom inset would subtract the keyboard twice and push a
 * bottom anchor up to the top.
 */
internal fun indicatorSafeDrawingInsets(safeDrawing: WindowInsets, ime: WindowInsets): WindowInsets =
    safeDrawing.exclude(ime)

/**
 * Non-interactive session indicator overlay hosted at the root of the terminal shell.
 *
 * The card is positioned inside the safe drawing area from [settings] and dismissed locally after
 * [IndicatorSettings.durationMs] without clearing [SessionIndicatorState.payload], so a new event
 * always restarts the timer. When [autoDismiss] is false (settings preview), the card stays until
 * the payload changes or [suppressed] hides it.
 */
@Composable
internal fun SessionIndicatorOverlay(
    state: SessionIndicatorState,
    modifier: Modifier = Modifier,
    settings: IndicatorSettings = LocalAppCustomization.current.indicator,
    animationsEnabled: Boolean = LocalShellAnimationsEnabled.current,
    suppressed: () -> Boolean = { false },
    autoDismiss: Boolean = true,
    useWindowInsets: Boolean = true,
) {
    val payload = state.payload
    var visible by remember { mutableStateOf(false) }
    var handledSequence by remember { mutableIntStateOf(0) }
    val eligible = payload != null && settings.enabled && !suppressed()
    // Key on eligibility so a preview opened while disabled appears when Show is turned on.
    // Handled sequences are remembered so disabling after dismissal never replays an old event.
    LaunchedEffect(state.sequence, eligible) {
        if (state.sequence <= 0 || !eligible || state.sequence == handledSequence) {
            return@LaunchedEffect
        }
        handledSequence = state.sequence
        visible = true
    }
    // Keep the dismiss timer independent of eligibility changes so suppressing/re-enabling the
    // shell does not restart or cancel an in-flight duration.
    LaunchedEffect(state.sequence, visible, autoDismiss) {
        if (!visible || !autoDismiss || handledSequence != state.sequence) {
            return@LaunchedEffect
        }
        delay(settings.durationMs.toLong())
        if (handledSequence == state.sequence) visible = false
    }
    if (payload == null || !settings.enabled || suppressed()) return

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = if (useWindowInsets) {
        indicatorSafeDrawingInsets(
            safeDrawing = WindowInsets.safeDrawing,
            ime = WindowInsets.ime,
        ).asPaddingValues()
    } else {
        null
    }
    val safeLeftPx = if (safePadding == null) 0 else with(density) {
        safePadding.calculateLeftPadding(layoutDirection).roundToPx()
    }
    val safeTopPx = if (safePadding == null) 0 else with(density) {
        safePadding.calculateTopPadding().roundToPx()
    }
    val safeRightPx = if (safePadding == null) 0 else with(density) {
        safePadding.calculateRightPadding(layoutDirection).roundToPx()
    }
    val safeBottomPx = if (safePadding == null) 0 else with(density) {
        safePadding.calculateBottomPadding().roundToPx()
    }
    val animate = animationsEnabled && settings.animate

    BoxWithConstraints(modifier.fillMaxSize()) {
        val containerWidthPx = constraints.maxWidth
        val maxWidthPx = ((containerWidthPx - safeLeftPx - safeRightPx)
            .coerceAtLeast(0) * settings.maxWidthPercent.coerceIn(0, 100) / 100f)
            .roundToInt()
            .coerceIn(0, containerWidthPx)

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .testTag(SessionIndicatorTags.ROOT),
            content = {
                AnimatedVisibility(
                    visible = visible,
                    enter = if (animate) {
                        fadeIn(tween(ShellMotion.MEDIUM_MS, easing = ShellEaseOut)) +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec = tween(ShellMotion.MEDIUM_MS, easing = ShellEaseOut),
                            )
                    } else {
                        EnterTransition.None
                    },
                    exit = if (animate) {
                        fadeOut(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut))
                    } else {
                        ExitTransition.None
                    },
                ) {
                    SessionIndicatorCard(
                        payload = payload,
                        settings = settings,
                        modifier = Modifier.widthIn(max = with(density) { maxWidthPx.toDp() }),
                    )
                }
            },
        ) { measurables, layoutConstraints ->
            val placeables = measurables.map { measurable ->
                measurable.measure(
                    layoutConstraints.copy(
                        minWidth = 0,
                        maxWidth = maxWidthPx.coerceAtMost(layoutConstraints.maxWidth),
                        minHeight = 0,
                    ),
                )
            }
            layout(layoutConstraints.maxWidth, layoutConstraints.maxHeight) {
                val card = placeables.firstOrNull() ?: return@layout
                val placement = placeIndicator(
                    containerWidthPx = layoutConstraints.maxWidth,
                    containerHeightPx = layoutConstraints.maxHeight,
                    indicatorWidthPx = card.width,
                    indicatorHeightPx = card.height,
                    safeLeftPx = safeLeftPx,
                    safeTopPx = safeTopPx,
                    safeRightInsetPx = safeRightPx,
                    safeBottomInsetPx = safeBottomPx,
                    anchor = settings.anchor,
                    offsetXDp = settings.offsetXdp,
                    offsetYDp = settings.offsetYdp,
                    density = density.density,
                )
                card.placeRelative(placement.leftPx, placement.topPx)
            }
        }
    }
}
