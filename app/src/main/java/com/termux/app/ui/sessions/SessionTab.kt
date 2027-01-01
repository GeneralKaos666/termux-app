package com.termux.app.ui.sessions

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.termux.R
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.domain.sessions.SessionStatus
import com.termux.app.domain.sessions.TabBounds
import com.termux.app.domain.sessions.dropIndex
import com.termux.app.domain.sessions.sessionStatus
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.SessionStatusCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.fillColor
import com.termux.app.ui.partContentColor
import com.termux.app.ui.partOutline
import com.termux.app.ui.partShape
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.ui.theme.shellSettleSpec
import com.termux.app.ui.theme.shellSpringSpec
import kotlin.math.roundToInt

@Composable
internal fun SessionTab(
    item: SessionItem,
    unseen: Boolean,
    fromIndex: Int,
    sessionCount: Int,
    onSelect: (Int) -> Unit,
    onRename: (Int) -> Unit,
    onClose: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onTabBoundsChanged: (Int, TabBounds) -> Unit,
    snapshotTabBounds: () -> List<TabBounds>,
    animationsEnabled: Boolean,
    onDragStateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    density: SessionBarDensity = SessionBarDensity.REGULAR,
    statusCustomization: SessionStatusCustomization = LocalComponentCustomization.current.sessionBar.status,
    activeStyle: ResolvedPartStyle = LocalResolvedComponentStyles.current.sessionBar.tabActive,
    inactiveStyle: ResolvedPartStyle = LocalResolvedComponentStyles.current.sessionBar.tabInactive,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val view = LocalView.current
    val localDensity = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val tabStyle = if (item.active) activeStyle else inactiveStyle
    val tabShape = tabStyle.partShape()

    val status = sessionStatus(item.running, item.exitCode, item.busy, unseen)
    val baseStateLabel = stringResource(
        when {
            !item.running && item.exitCode != 0 -> R.string.session_state_exited_error
            !item.running -> R.string.session_state_exited
            item.busy -> R.string.session_state_busy
            else -> R.string.session_state_idle
        }
    )

    // Colours fade between tabs instead of snapping. A tween, not the shell spring: a bouncy spec
    // would overshoot the blend past the target colour and flash brighter than either end state.
    val colorSpec = if (animationsEnabled) tween<Color>(durationMillis = 200, easing = ShellEaseOut) else snap<Color>()
    val containerColor by animateColorAsState(
        targetValue = tabStyle.fillColor(),
        animationSpec = colorSpec,
        label = "sessionTabContainerColor",
    )
    val contentColor by animateColorAsState(
        targetValue = tabStyle.partContentColor(),
        animationSpec = colorSpec,
        label = "sessionTabContentColor",
    )

    val menuLabel = stringResource(R.string.action_session_menu)
    val unseenLabel = stringResource(R.string.session_unseen_output)
    val spokenState = if (unseen) "$baseStateLabel, $unseenLabel" else baseStateLabel

    val titleStyle = MaterialTheme.typography.titleSmall
    val textMotion = sessionTabTextMotion(LocalShellAnimationsEnabled.current)
    val textModifier = if (textMotion == SessionTabTextMotion.Marquee) {
        Modifier.basicMarquee()
    } else {
        Modifier
    }
    val textOverflow = if (textMotion == SessionTabTextMotion.Marquee) {
        TextOverflow.Clip
    } else {
        TextOverflow.Ellipsis
    }
    val measuredTitleWidth = with(localDensity) {
        textMeasurer.measure(
            text = AnnotatedString(item.title),
            style = titleStyle,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = 1,
            density = localDensity,
        ).size.width.toDp()
    }
    val horizontalPadding = sessionTabHorizontalPadding(tabStyle.size, density)
    val chromeWidth = horizontalPadding * 2f + SessionTabFixedChromeWidth
    val maxTextWidth = sessionTabMaxWidth(density) - chromeWidth
    val textWidth = measuredTitleWidth.coerceIn(0.dp, maxTextWidth)

    // The gesture handler is created once per session and outlives a composition, so read the
    // values it needs through rememberUpdatedState rather than capturing a stale snapshot of them.
    val currentFromIndex by rememberUpdatedState(fromIndex)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnTabBoundsChanged by rememberUpdatedState(onTabBoundsChanged)
    val currentSnapshotTabBounds by rememberUpdatedState(snapshotTabBounds)

    var dragOffsetX by remember(item.id) { mutableFloatStateOf(0f) }
    var isDragging by remember(item.id) { mutableStateOf(false) }
    val liftSpec = if (animationsEnabled) shellSpringSpec() else snap<Float>()
    val lift by animateFloatAsState(
        targetValue = if (isDragging) 1.04f else 1f,
        animationSpec = liftSpec,
        label = "sessionTabLift",
    )
    val liftShadowPx = with(LocalDensity.current) { 8.dp.toPx() }
    // Residual drag translation after release. The tab is placed in its new slot the moment the
    // order changes, so without this it would snap back to its pre-drag slot before gliding out;
    // instead the finger's offset decays to 0 over the settle spring, so the drop continues from
    // where the tab was let go without overshooting the slot.
    var releaseOffsetX by remember(item.id) { mutableFloatStateOf(0f) }
    var releaseTick by remember(item.id) { mutableIntStateOf(0) }
    // Tab extent captured when the drag starts. The drop maths measures the dragged centre against
    // the layout as it was before the drag, so the tab changing place mid-drag cannot skew it.
    var boundsAtDragStart by remember(item.id) { mutableStateOf(emptyList<TabBounds>()) }

    LaunchedEffect(releaseTick) {
        if (releaseOffsetX == 0f) return@LaunchedEffect
        if (!animationsEnabled) {
            releaseOffsetX = 0f
            return@LaunchedEffect
        }
        animate(releaseOffsetX, 0f, animationSpec = shellSettleSpec()) { value, _ ->
            releaseOffsetX = value
        }
    }

    Box(
        modifier = modifier
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationX = if (isDragging) dragOffsetX else releaseOffsetX
                scaleX = lift
                scaleY = lift
                shadowElevation = if (isDragging) liftShadowPx else 0f
                shape = tabShape
                clip = false
            }
            .clickable { onSelect(item.id) }
            .semantics {
                contentDescription = item.title
                selected = item.active
                stateDescription = spokenState
            },
    ) {
        Row(
            modifier = Modifier
                .clip(tabShape)
                .background(containerColor)
                .partOutline(tabStyle, tabShape)
                // The capsule follows the title width up to the density cap and always stays
                // wider than a 48dp touch target. A subtitle never widens it, and overflow is
                // ellipsized.
                .width(textWidth + chromeWidth)
                .heightIn(min = 48.dp)
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    // The index is fixed up by SessionsBar from the session order; only the extent
                    // is meaningful here.
                    currentOnTabBoundsChanged(
                        item.id,
                        TabBounds(
                            index = currentFromIndex,
                            startPx = bounds.left.roundToInt(),
                            endPx = bounds.right.roundToInt(),
                        ),
                    )
                }
                .pointerInput(item.id) {
                    fun finishDrag(): Float {
                        val draggedBy = dragOffsetX
                        isDragging = false
                        dragOffsetX = 0f
                        releaseOffsetX = draggedBy
                        releaseTick++
                        onDragStateChanged(false)
                        return draggedBy
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            boundsAtDragStart = currentSnapshotTabBounds()
                            isDragging = true
                            dragOffsetX = 0f
                            onDragStateChanged(true)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetX += dragAmount.x
                        },
                        onDragEnd = {
                            val draggedBy = finishDrag()
                            val from = currentFromIndex
                            val own = boundsAtDragStart.firstOrNull { it.index == from }
                            val target = if (own == null) {
                                from
                            } else {
                                dropIndex(boundsAtDragStart, (own.startPx + own.endPx) / 2f + draggedBy)
                            }
                            if (target != from) currentOnMove(item.id, target)
                        },
                        onDragCancel = { finishDrag() },
                    )
                }
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SessionStateDot(
                status = status,
                customization = statusCustomization,
                modifier = Modifier.testTag(SessionsBarTags.statusIcon(item.id)),
            )
            Spacer(Modifier.width(6.dp))
            // Wide enough for the measured title. Longer text never widens the tab: it scrolls
            // when shell motion is enabled, and is ellipsized when motion is off. The subtitle
            // fits this same width without affecting it.
            Column(modifier = Modifier.width(textWidth)) {
                Text(
                    text = item.title,
                    style = titleStyle,
                    color = contentColor,
                    maxLines = 1,
                    overflow = textOverflow,
                    modifier = textModifier,
                )
                if (item.subtitle != null) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor,
                        maxLines = 1,
                        overflow = textOverflow,
                        modifier = textModifier,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            // A 48dp clickable box around a 20dp glyph: the menu reaches the Android target size
            // without an IconButton's own padding doubling the capsule height.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable { menuExpanded = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SessionIcons.MoreVert,
                    contentDescription = menuLabel,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        SessionActionsMenu(
            expanded = menuExpanded,
            onDismiss = { menuExpanded = false },
            sessionId = item.id,
            fromIndex = fromIndex,
            sessionCount = sessionCount,
            onRename = onRename,
            onClose = onClose,
            onMove = onMove,
        )
    }
}

/** How overflowed session-tab text is drawn. */
internal enum class SessionTabTextMotion { Marquee, Static }

/** Long tab text scrolls only while shell motion is enabled; otherwise it is static. */
internal fun sessionTabTextMotion(shellAnimationsEnabled: Boolean): SessionTabTextMotion =
    if (shellAnimationsEnabled) SessionTabTextMotion.Marquee else SessionTabTextMotion.Static

/** Status dot (16dp) + its gap (6dp) + text gap (4dp) + menu (48dp); padding comes from style. */
private val SessionTabFixedChromeWidth = 74.dp

private const val COMPACT_PADDING_TRIM_DP = 4f
private const val MIN_TAB_PADDING_DP = 4f

/**
 * Horizontal padding for the capsule. Compact density trims each side of the style padding so
 * every tab narrows, not only titles long enough to hit the width cap.
 */
private fun sessionTabHorizontalPadding(stylePadding: Float, density: SessionBarDensity): Dp =
    when (density) {
        SessionBarDensity.REGULAR -> stylePadding.dp
        SessionBarDensity.COMPACT -> (stylePadding - COMPACT_PADDING_TRIM_DP)
            .coerceAtLeast(MIN_TAB_PADDING_DP)
            .dp
    }

/** Maximum capsule width for each density, including the fixed chrome. */
private fun sessionTabMaxWidth(density: SessionBarDensity): Dp = when (density) {
    SessionBarDensity.COMPACT -> 200.dp
    SessionBarDensity.REGULAR -> 240.dp
}
