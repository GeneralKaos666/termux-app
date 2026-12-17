package com.termux.app.ui.sessions

import com.termux.app.domain.sessions.SessionItem
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.ResolvedSessionBarStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.composeSessionBarControls
import com.termux.app.domain.customization.component.resolveControlStyle
import com.termux.app.domain.sessions.StarterCommand
import com.termux.app.domain.sessions.TabBounds

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.shellSettleSpec
import com.termux.app.ui.theme.shellSpringSpec
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first

/** Upper bound on the one-viewport steps taken to reach a tab whose offset is not measured yet. */
private const val MAX_ACTIVE_TAB_SCROLL_STEPS = 8

/** Test tags exposed by the sessions bar. */
object SessionsBarTags {
    const val NEW_SESSION = "sessions_new_session"
    const val COLLAPSE = "sessions_collapse"
    const val TABS = "sessions_tabs"

    /** Tag for a configurable session-bar control. */
    fun control(id: String): String = "sessions_control_$id"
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
    val legacyControls = customization.controls == null
    val barOverride = customization.style.bar
    val hasBarOverride = barOverride.hasAnyToken()
    val barStyle = resolvedStyles.bar
    val barShape = barStyle.toShape()
    val barBackground = when {
        bellFlash -> MaterialTheme.colorScheme.primary.copy(alpha = BELL_FLASH_ALPHA * backgroundAlpha)
        hasBarOverride -> {
            val fill = if (barOverride.fill != null) {
                Color(barStyle.fill)
            } else {
                MaterialTheme.colorScheme.surface
            }
            val alpha = if (barOverride.transparencyPercent != null) {
                1f - barStyle.transparencyPercent.coerceIn(0, 70) / 100f
            } else {
                backgroundAlpha
            }
            fill.copy(alpha = alpha)
        }
        else -> MaterialTheme.colorScheme.surface.copy(alpha = backgroundAlpha)
    }
    val runControl: (SessionBarControl) -> Unit = { control ->
        if (control.action != SessionBarAction.NewSession) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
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

    Row(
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
                        .then(
                            if (barStyle.outlineWidthDp > 0) {
                                Modifier.border(
                                    barStyle.outlineWidthDp.dp,
                                    barStyle.outlineColor(),
                                    barShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .heightIn(min = barStyle.size.dp)
                } else {
                    Modifier.background(barBackground)
                },
            )
            // The bar is exactly one 48dp touch target tall: the controls carry the minimum size
            // themselves, so no extra vertical padding is needed.
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SESSION_CONTROL_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            plan.leading.forEach { control ->
                SessionBarControlButton(
                    control = control,
                    style = resolveControlStyle(
                        baseControlStyle(control.action, resolvedStyles),
                        control.style,
                    ),
                    onClick = { runControl(control) },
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
        }

        if (sessions.isEmpty()) {
            SessionsBarEmptyState(
                starterCommands = starterCommands,
                onNewSession = onNewSession,
                onStarterCommand = onStarterCommand,
                startSessionLabel = startSessionLabel,
                modifier = Modifier.weight(1f),
                backgroundAlpha = backgroundAlpha,
            )
        } else {
            val fadeColor = barBackground
            val fadeWidth = 16.dp
            if (plan.leading.isNotEmpty()) {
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
                    modifier = Modifier.matchParentSize(),
                )
            }
        }

        val showTrailing = plan.trailing.isNotEmpty() && (sessions.isNotEmpty() || !legacyControls)
        if (showTrailing) {
            Spacer(Modifier.width(SESSION_CONTROL_GAP))
            Row(
                horizontalArrangement = Arrangement.spacedBy(SESSION_CONTROL_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                plan.trailing.forEach { control ->
                    SessionBarControlButton(
                        control = control,
                        style = resolveControlStyle(
                            baseControlStyle(control.action, resolvedStyles),
                            control.style,
                        ),
                        onClick = { runControl(control) },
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
            }
        }
    }
}

/** Whether the sessions bar is laid out above the terminal. */
internal fun sessionsBarAboveTerminal(placement: SessionBarPlacement): Boolean =
    placement == SessionBarPlacement.TOP

/** The base resolved style a control inherits from its action role. */
private fun baseControlStyle(
    action: SessionBarAction,
    styles: ResolvedSessionBarStyle,
): ResolvedPartStyle = when (action) {
    SessionBarAction.Collapse -> styles.collapse
    SessionBarAction.NewSession -> styles.newSession
    else -> styles.actionButton
}

/** Keeps the legacy tags for the seeded built-ins and exposes a stable tag for custom controls. */
private fun controlTag(control: SessionBarControl): String = when (control.id) {
    "builtin.collapse" -> SessionsBarTags.COLLAPSE
    "builtin.new-session" -> SessionsBarTags.NEW_SESSION
    else -> SessionsBarTags.control(control.id)
}

private fun defaultControlLabelRes(action: SessionBarAction): Int = when (action) {
    SessionBarAction.Collapse -> R.string.action_hide_sessions_bar
    SessionBarAction.NewSession -> R.string.action_new_session
    SessionBarAction.NewFloat -> R.string.action_new_float_session
    SessionBarAction.OpenPalette -> R.string.action_open_command_palette
    is SessionBarAction.SendText -> R.string.session_bar_action_send_text
    is SessionBarAction.RunCommand -> R.string.session_bar_action_run_command
    is SessionBarAction.InsertSnippet -> R.string.session_bar_action_insert_snippet
}

/**
 * One data-driven control. The touch box stays 48dp while the glyph takes the resolved control
 * size, and the resolved fill, corner shape and outline follow the user's customization.
 */
@Composable
private fun SessionBarControlButton(
    control: SessionBarControl,
    style: ResolvedPartStyle,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val defaultLabel = stringResource(defaultControlLabelRes(control.action))
    val label = control.label ?: defaultLabel
    val icon = SessionBarIcons.forControl(control)
    val shape = style.toShape()
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .partStyle(style, shape, style.backgroundColor())
            .then(clickModifier)
            .testTag(controlTag(control))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = style.contentColor(),
            modifier = Modifier.size(style.size.dp),
        )
    }
}

/**
 * The pill under the active tab, in root pixels.
 *
 * Its input ([bounds]) is rewritten from layout on every scroll frame, so the read happens here
 * and not in [SessionsBar]: reading it in the row's scope would re-execute the row content (and
 * re-derive the LazyRow item content) once per frame while the strip is flung.
 */
@Composable
private fun ActiveTabIndicator(
    bounds: State<TabBounds?>,
    rowLeftPx: Int,
    listState: LazyListState,
    animationsEnabled: Boolean,
    style: ResolvedPartStyle,
    styleOverride: PartStyle,
    modifier: Modifier = Modifier,
) {
    val tabBounds = bounds.value ?: return
    val layout = LocalAppCustomization.current.layout
    val density = LocalDensity.current
    val indicatorColor = if (styleOverride.hasAnyToken()) style.backgroundColor() else Color(style.fill)
    val indicatorShape = if (
        styleOverride.cornerStyle != null || styleOverride.cornerRadiusDp != null
    ) {
        style.toShape()
    } else {
        RoundedCornerShape(1.dp)
    }
    val indicatorOutlineWidthDp = if (
        styleOverride.outline != null || styleOverride.outlineWidthDp != null
    ) {
        style.outlineWidthDp
    } else {
        0
    }
    // Inset by the tab's corner radius so the pill stays under the flat part of the capsule
    // instead of poking past its rounded ends. A square tab needs no inset at all.
    val insetDp = minOf(TabIndicatorInset, layout.cornerRadiusDp.dp)
    val insetPx = with(density) { insetDp.toPx() }.roundToInt()
    val targetOffset = IntOffset(tabBounds.startPx - rowLeftPx + insetPx, 0)
    val targetWidth = (tabBounds.endPx - tabBounds.startPx - 2 * insetPx).coerceAtLeast(0)
    // While the row scrolls, the measured bounds move every frame: snap so the pill stays glued to
    // its tab instead of trailing behind the fling. The settle spring is for the slide between
    // tabs, which only happens once scrolling has settled; critically damped, because a pill that
    // overshoots its tab edge reads as a miss.
    val offsetSpec = if (animationsEnabled && !listState.isScrollInProgress) {
        shellSettleSpec<IntOffset>()
    } else {
        snap<IntOffset>()
    }
    val offsetX by animateIntOffsetAsState(
        targetValue = targetOffset,
        animationSpec = offsetSpec,
        label = "activeTabIndicatorOffset",
    )
    // Same spring as the offset, so the pill's left edge and its width move on one beat and it
    // never briefly straddles two tabs. Critically damped, so it cannot grow wider than the tab.
    val indicatorWidth by animateDpAsState(
        targetValue = with(density) { targetWidth.toDp() },
        animationSpec = if (animationsEnabled) shellSettleSpec() else snap(),
        label = "activeTabIndicatorWidth",
    )
    // Clipped to the row so the pill never draws over the chevron or the "+" when the active tab
    // is scrolled out of view. Only this layer is clipped, not the row: a dragged tab must still
    // be drawn outside it while it is being moved.
    Box(modifier = modifier.clipToBounds()) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset { offsetX }
                .width(indicatorWidth)
                .height(style.size.dp)
                .clip(indicatorShape)
                .background(indicatorColor, indicatorShape)
                .then(
                    if (indicatorOutlineWidthDp > 0) {
                        Modifier.border(
                            indicatorOutlineWidthDp.dp,
                            style.outlineColor(),
                            indicatorShape,
                        )
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/** How strongly the visual bell tints the chrome. */
private const val BELL_FLASH_ALPHA = 0.45f

/** Horizontal inset of the active-tab pill, so it stays under the flat part of the tab capsule. */
private val TabIndicatorInset = 10.dp
