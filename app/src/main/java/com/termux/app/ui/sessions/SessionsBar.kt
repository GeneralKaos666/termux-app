package com.termux.app.ui.sessions

import com.termux.app.domain.sessions.SessionItem
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarBuiltInIds
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.ResolvedSessionBarStyle
import com.termux.app.domain.customization.component.composeSessionBarControls
import com.termux.app.domain.customization.component.resolveControlStyle
import com.termux.app.domain.sessions.StarterCommand
import com.termux.app.domain.sessions.TabBounds

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.partOutline
import com.termux.app.ui.partShape
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.shellSpringSpec
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first

/** Upper bound on the one-viewport steps taken to reach a tab whose offset is not measured yet. */
private const val MAX_ACTIVE_TAB_SCROLL_STEPS = 8

/** Test tags exposed by the sessions bar. */
object SessionsBarTags {
    private const val CONTROL_PREFIX = "sessions_control_"
    const val NEW_SESSION = CONTROL_PREFIX + SessionBarBuiltInIds.NEW_SESSION
    const val COLLAPSE = CONTROL_PREFIX + SessionBarBuiltInIds.COLLAPSE
    const val TABS = "sessions_tabs"
    const val EMPTY_STATE = "sessions_empty_state"
    const val INDICATOR = "sessions_indicator"
    const val OVERFLOW = "sessions_overflow_controls"

    /** Tag for a configurable session-bar control. */
    fun control(id: String): String = CONTROL_PREFIX + id

    /** Tag for one session tab's status icon. */
    fun statusIcon(id: Int): String = "sessions_status_$id"
}

/**
 * Gap between the collapse control and the tab strip. Without it the two rounded controls share an
 * edge and read as one merged shape; 8 dp matches the spacing between tabs.
 */
internal val SESSION_CONTROL_GAP = 8.dp

/**
 * Top strip of terminal sessions.
 *
 * Renders one tab per [SessionItem]: the title plus a status indicator (running / exited
 * successfully / exited with an error). Tapping a tab switches to that session; long-pressing one
 * and dragging reorders it. Every tab carries a menu button for rename / close / move, so those
 * actions reach background sessions too. A leading chevron collapses the whole bar (a floating
 * [com.termux.app.ui.ShellHandleLayer] handle brings it back), a trailing "+" starts a new session on tap and opens
 * the command palette on long-press. With many sessions the row scrolls, and the active tab is
 * always scrolled into view.
 *
 * This replaces the old navigation drawer session list.
 */
@Composable
fun SessionsBar(
    sessions: List<SessionItem>,
    onSelect: (Int) -> Unit,
    onRename: (Int) -> Unit,
    onClose: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onNewSession: () -> Unit,
    onNewFloatSession: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    onStarterCommand: (String) -> Unit = {},
    onOpenPalette: () -> Unit = {},
    onSessionBarAction: (SessionBarAction) -> Unit = {},
    backgroundAlpha: Float = 1f,
    starterCommands: List<StarterCommand> = emptyList(),
    bellFlash: Boolean = false,
    density: SessionBarDensity = SessionBarDensity.REGULAR,
    customization: SessionBarCustomization = LocalComponentCustomization.current.sessionBar,
) {
    val view = LocalView.current
    val layout = LocalAppCustomization.current.layout
    val resolvedStyles = LocalResolvedComponentStyles.current.sessionBar
    val plan = remember(customization, layout) {
        composeSessionBarControls(customization, layout)
    }
    val barOverride = customization.style.bar
    val hasBarOverride = barOverride.hasBarOverrideToken()
    val barStyle = resolvedStyles.bar
    val barShape = barStyle.partShape()
    val barBackground = resolveBarBackground(
        style = barStyle,
        hasBarOverride = hasBarOverride,
        backgroundAlpha = backgroundAlpha,
        bellFlash = bellFlash,
        primary = MaterialTheme.colorScheme.primary,
        legacyFill = MaterialTheme.colorScheme.surface,
    )
    val runControl: (SessionBarControl) -> Unit = { control ->
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        when (val action = control.action) {
            SessionBarAction.Collapse -> onCollapse()
            SessionBarAction.NewSession -> onNewSession()
            SessionBarAction.NewFloat -> onNewFloatSession()
            SessionBarAction.OpenPalette -> onOpenPalette()
            else -> onSessionBarAction(action)
        }
    }
    val listState = rememberLazyListState()
    val activeIndex = sessions.indexOfFirst { it.active }
    // The collapse chevron points the way the bar leaves: up when the bar sits above the terminal,
    // down when it sits below it. A user-chosen icon still wins in SessionBarIcons.forControl.
    val collapseIcon = if (sessionsBarAboveTerminal(layout.sessionBarPlacement)) {
        SessionIcons.ChevronUp
    } else {
        SessionIcons.ChevronDown
    }

    val startSessionLabel = stringResource(R.string.action_start_session)

    // Horizontal extent of each tab in the root coordinate space, keyed by session id, recorded by
    // the tab itself once it has been laid out. Never read during composition — only from gesture
    // callbacks and from the indicator's snapshotFlow — so updating it does not invalidate any
    // composable and cannot schedule another layout on every write.
    val tabBounds = remember { mutableStateMapOf<Int, TabBounds>() }

    // Bounds in session order, for the drop-index maths. Tabs that have not been laid out yet are
    // skipped rather than guessed at, and the index is taken from the session order here because
    // that is the order a move is expressed in.
    //
    // The list is read through rememberUpdatedState so the lambda itself stays remembered: capturing
    // the unstable List directly would make it a new instance on every composition, and every tab
    // would then be handed a new parameter set and could never skip recomposition.
    val currentSessions by rememberUpdatedState(sessions)
    val snapshotTabBounds: () -> List<TabBounds> = remember {
        {
            currentSessions.mapIndexedNotNull { index, session ->
                tabBounds[session.id]?.copy(index = index)
            }
        }
    }

    // Keep the active session visible when it changes. Deliberately not keyed on the whole list:
    // session titles update constantly while commands run, and re-running this on every refresh
    // would keep yanking the row back and stop the user browsing the other tabs.
    //
    // Only the overlap is scrolled, so a tab that is already on screen stays where it is:
    // aligning it to the leading edge made every session switch slide the whole strip.
    LaunchedEffect(activeIndex) {
        if (activeIndex < 0) return@LaunchedEffect
        // Nothing can be measured before the row has its items, and the layout info changes on every
        // scroll, so the wait for the first layout happens here rather than in a composition key.
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        repeat(MAX_ACTIVE_TAB_SCROLL_STEPS) {
            val layout = listState.layoutInfo
            val viewportSize = layout.viewportEndOffset - layout.viewportStartOffset
            if (viewportSize <= 0) return@LaunchedEffect
            val tab = layout.visibleItemsInfo.firstOrNull { it.index == activeIndex }
            if (tab == null) {
                // The tab is outside the measured range, so its offset is unknown: move one
                // viewport towards it and measure again instead of aligning it to the edge.
                val lastVisibleIndex = layout.visibleItemsInfo.lastOrNull()?.index
                    ?: return@LaunchedEffect
                val step = if (activeIndex > lastVisibleIndex) viewportSize else -viewportSize
                listState.animateScrollBy(step.toFloat())
                return@repeat
            }
            val delta = minimalScrollDelta(
                tab.offset, tab.size, layout.viewportStartOffset, layout.viewportEndOffset,
            )
            if (delta != 0) listState.animateScrollBy(delta.toFloat())
            return@LaunchedEffect
        }
    }

    val animationsEnabled = LocalShellAnimationsEnabled.current

    // Which tab is being dragged, so its own graphicsLayer translation is the only thing that moves
    // it: an item placement animation on top of the drag would fight it.
    var draggingSessionId by remember { mutableStateOf<Int?>(null) }
    var overflowExpanded by remember { mutableStateOf(false) }

    // The active tab's extent, kept in its own state instead of reading tabBounds during
    // composition: that map is written from layout, so reading it there would schedule another
    // layout on every write. snapshotFlow also keeps the last known bounds until the newly active
    // tab has been measured, so switching tabs glides instead of blinking out and back.
    //
    // The state object is handed to the indicator rather than its value: it changes on every
    // scroll frame, and reading it here would recompose the row (and re-derive its item content)
    // once per frame.
    val activeTabBounds = remember { mutableStateOf<TabBounds?>(null) }
    // Left edge of the tab row in root coordinates, so the indicator's root-relative bounds can be
    // turned into an offset inside the row. Guarded on write, so layout cannot invalidate in a loop.
    var rowLeftPx by remember { mutableIntStateOf(0) }
    val activeSessionId = sessions.firstOrNull { it.active }?.id
    LaunchedEffect(activeSessionId) {
        if (activeSessionId == null) {
            activeTabBounds.value = null
        } else {
            snapshotFlow { tabBounds[activeSessionId] }.collect { bounds ->
                if (bounds != null) activeTabBounds.value = bounds
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // Only the bar's own background fades; tab labels, chips and indicators stay opaque.
            // A visual bell briefly tints that background instead, so the flash reads as the
            // chrome lighting up rather than as another tab.
            .then(
                if (hasBarOverride) {
                    Modifier
                        .clip(barShape)
                        .background(barBackground, barShape)
                        .partOutline(barStyle, barShape)
                        .heightIn(min = barStyle.size.dp)
                } else {
                    Modifier.background(barBackground)
                },
            ),
    ) {
    val controlLayout = remember(plan, maxWidth) {
        layoutSessionBarControls(plan.leading, plan.trailing, maxWidth.value)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The bar is exactly one 48dp touch target tall: the controls carry the minimum size
            // themselves, so no extra vertical padding is needed.
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SESSION_CONTROL_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            controlLayout.leading.forEach { control ->
                SessionBarControlSlot(
                    control = control,
                    resolvedStyles = resolvedStyles,
                    collapseIcon = collapseIcon,
                    onClick = { runControl(control) },
                    onOpenPalette = onOpenPalette,
                )
            }
        }

        if (sessions.isEmpty()) {
            SessionsBarEmptyState(
                starterCommands = starterCommands,
                onNewSession = onNewSession,
                onStarterCommand = onStarterCommand,
                startSessionLabel = startSessionLabel,
                modifier = Modifier.weight(1f),
            )
        } else {
            val fadeColor = barBackground
            val fadeWidth = 16.dp
            if (controlLayout.leading.isNotEmpty()) {
                Spacer(Modifier.width(SESSION_CONTROL_GAP))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .testTag(SessionsBarTags.TABS)
                    .onGloballyPositioned { coordinates ->
                        val left = coordinates.boundsInRoot().left.roundToInt()
                        if (left != rowLeftPx) rowLeftPx = left
                    },
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            drawContent()
                            // Read the scroll state here, in the draw phase: a scroll then redraws
                            // without recomposing the bar.
                            val atStart = listState.firstVisibleItemIndex == 0 &&
                                listState.firstVisibleItemScrollOffset == 0
                            val atEnd = !listState.canScrollForward
                            val firstInfo = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.index == listState.firstVisibleItemIndex }
                            val scrollFraction = if (atStart) {
                                0f
                            } else if (firstInfo != null && firstInfo.size > 0) {
                                (listState.firstVisibleItemScrollOffset.toFloat() / firstInfo.size)
                                    .coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                            val edge = fadeWidth.toPx()
                            val leadingAlpha = edgeFadeAlpha(scrollFraction, atStart, atEnd, true)
                            val trailingAlpha = edgeFadeAlpha(scrollFraction, atStart, atEnd, false)
                            if (leadingAlpha > 0f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        listOf(fadeColor.copy(alpha = fadeColor.alpha * leadingAlpha), Color.Transparent),
                                        startX = 0f,
                                        endX = edge,
                                    ),
                                    size = Size(edge, size.height),
                                )
                            }
                            if (trailingAlpha > 0f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        listOf(Color.Transparent, fadeColor.copy(alpha = fadeColor.alpha * trailingAlpha)),
                                        startX = size.width - edge,
                                        endX = size.width,
                                    ),
                                    topLeft = Offset(size.width - edge, 0f),
                                    size = Size(edge, size.height),
                                )
                            }
                        },
                    state = listState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(sessions, key = { _, item -> item.id }) { index, item ->
                        SessionTab(
                            item = item,
                            unseen = item.unseenOutput,
                            fromIndex = index,
                            sessionCount = sessions.size,
                            onSelect = onSelect,
                            onRename = onRename,
                            onClose = onClose,
                            onMove = onMove,
                            onTabBoundsChanged = { id, bounds -> tabBounds[id] = bounds },
                            snapshotTabBounds = snapshotTabBounds,
                            animationsEnabled = animationsEnabled,
                            density = density,
                            statusCustomization = customization.status,
                            activeStyle = resolvedStyles.tabActive,
                            inactiveStyle = resolvedStyles.tabInactive,
                            onDragStateChanged = { dragging ->
                                draggingSessionId = if (dragging) {
                                    item.id
                                } else {
                                    // Only clear our own drag: another tab's end/cancel must not
                                    // release the exclusion of a tab that is still being dragged.
                                    draggingSessionId.takeIf { it != item.id }
                                }
                            },
                            modifier = if (animationsEnabled && item.id != draggingSessionId) {
                                // A tween, not the shell spring: a fading tab must not carry a
                                // clamped alpha overshoot (the spring goes above 1). Placement keeps
                                // the spring so a reorder still reads as one motion language.
                                Modifier.animateItem(
                                    fadeInSpec = tween(durationMillis = 150, easing = ShellEaseOut),
                                    placementSpec = shellSpringSpec(),
                                    fadeOutSpec = tween(durationMillis = 120, easing = ShellEaseOut),
                                )
                            } else {
                                Modifier
                            },
                        )
                    }
                }

                // A sibling of the row, not an item, so its slide never relayouts the tabs. The
                // indicator reads the active tab's measured extent inside its own composable: that
                // state changes on every scroll frame, and reading it in this scope would
                // re-execute the row content once per frame.
                ActiveTabIndicator(
                    bounds = activeTabBounds,
                    rowLeftPx = rowLeftPx,
                    listState = listState,
                    animationsEnabled = animationsEnabled,
                    style = resolvedStyles.indicator,
                    styleOverride = customization.style.indicator,
                    tabStyle = resolvedStyles.tabActive,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }

        if (controlLayout.trailing.isNotEmpty() || controlLayout.overflow.isNotEmpty()) {
            Spacer(Modifier.width(SESSION_CONTROL_GAP))
            Row(
                horizontalArrangement = Arrangement.spacedBy(SESSION_CONTROL_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                controlLayout.trailing.forEach { control ->
                    SessionBarControlSlot(
                        control = control,
                        resolvedStyles = resolvedStyles,
                        collapseIcon = collapseIcon,
                        onClick = { runControl(control) },
                        onOpenPalette = onOpenPalette,
                    )
                }
                if (controlLayout.overflow.isNotEmpty()) {
                    Box {
                        SessionBarOverflowButton(
                            style = resolvedStyles.actionButton,
                            label = stringResource(R.string.session_bar_more_controls),
                            onClick = { overflowExpanded = true },
                        )
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false },
                        ) {
                            controlLayout.overflow.forEach { control ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            control.label
                                                ?: stringResource(defaultLabelRes(control.action)),
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        runControl(control)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/** Whether the sessions bar is laid out above the terminal. */
internal fun sessionsBarAboveTerminal(placement: SessionBarPlacement): Boolean =
    placement == SessionBarPlacement.TOP

@Composable
private fun SessionBarControlSlot(
    control: SessionBarControl,
    resolvedStyles: ResolvedSessionBarStyle,
    onClick: () -> Unit,
    onOpenPalette: () -> Unit,
    collapseIcon: ImageVector = SessionIcons.ChevronUp,
) {
    val view = LocalView.current
    SessionBarControlButton(
        control = control,
        style = resolveControlStyle(
            baseControlStyle(control.action, resolvedStyles),
            control.style,
        ),
        collapseIcon = collapseIcon,
        onClick = onClick,
        onLongClick = if (control.action == SessionBarAction.NewSession) {
            {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onOpenPalette()
            }
        } else {
            null
        },
    )
}
