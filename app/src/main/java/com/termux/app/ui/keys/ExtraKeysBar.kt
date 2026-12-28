// The inflated extra-key views are the root of their AndroidView hosts, so there is no parent
// to attach to and no layout params to resolve from one.
@file:SuppressLint("InflateParams")

package com.termux.app.ui.keys

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.widget.EditText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.R
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.ResolvedExtraKeysStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.keys.shouldHandBackFocus
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.onlyIfOverridden
import com.termux.app.ui.partBackground
import com.termux.app.ui.partContentColor
import com.termux.app.ui.partOutlineColor
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.ShellMotion
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.view.KeyboardUtils
import kotlinx.coroutines.delay

/** Natural height of the writing (text-send) page of the bar, in dp. */
internal val WritingPageHeight = 56.dp

/** Test tags for the parts of the extra-keys bar that carry interaction or state semantics. */
internal object ExtraKeysBarTags {
    const val PAGER = "extra_keys_pager"
    const val PAGE_DOTS = "extra_keys_page_dots"
}

/**
 * Target height of the extra-keys bar's pager for the given [page]: each key grid page uses its own
 * configured grid height ([gridHeight] for [ExtraKeysState.PAGE_KEYS], [grid2Height] for
 * [ExtraKeysState.PAGE_KEYS_2]), the writing page uses [writingPageHeight] (its natural height, or
 * the resolved writing-field size when overridden), and the whole pager collapses to nothing while
 * the keys are hidden (only the floating chevron restore handle stays visible).
 */
internal fun extraKeysPageHeight(
    page: Int,
    keysVisible: Boolean,
    gridHeight: Dp,
    grid2Height: Dp = gridHeight,
    writingPageHeight: Dp = WritingPageHeight,
): Dp = when {
    !keysVisible -> 0.dp
    page == ExtraKeysState.PAGE_KEYS -> gridHeight
    page == ExtraKeysState.PAGE_KEYS_2 -> grid2Height
    else -> writingPageHeight
}

/** Part styles resolved only for parts whose override carries an applicable token. */
internal data class ExtraKeysBarStyles(
    val bar: ResolvedPartStyle?,
    val writingField: ResolvedPartStyle?,
    val pageDots: ResolvedPartStyle?,
)

/** Resolves the styled parts of the bar, ignoring override tokens the part does not consume. */
internal fun resolveExtraKeysBarStyles(
    resolved: ResolvedExtraKeysStyle,
    overrides: ExtraKeysStyle,
): ExtraKeysBarStyles = ExtraKeysBarStyles(
    bar = resolved.bar.onlyIfOverridden(overrides.bar, ComponentPart.EXTRA_BAR),
    writingField = resolved.writingField.onlyIfOverridden(
        overrides.writingField,
        ComponentPart.EXTRA_WRITING_FIELD,
    ),
    pageDots = resolved.pageDots.onlyIfOverridden(
        overrides.pageDots,
        ComponentPart.EXTRA_PAGE_DOTS,
    ),
)

/**
 * The bottom extra-keys bar: a pager with one or two key grids (each with an independent layout)
 * plus the text-send field. Pages are reached by swiping the pager or tapping the page-dots pill.
 * Its compact dots float just above the bar's top edge without taking height, and their 48dp
 * targets clear the key grid below. Tapping the dots advances the page, and when collapsible the
 * dots carry the hide-keys chevron. A downward swipe still hides the keys as a shortcut, and the
 * floating handle at the bottom edge restores them.
 *
 * Both key grids are the shared `ExtraKeysView` engine, embedded through [AndroidView] so a user's
 * custom `extra-keys` / `extra-keys-page2` layouts, modifier buttons, swipe-up popups and long-press
 * repeat keep working unchanged. All pages stay composed while the bar is up, so the field
 * keeps its draft text and the view contracts below fire only on whole-bar hide or teardown.
 *
 * @param state Shell-owned bar state (visibility, grid heights, current page).
 * @param keysVisible Whether the pager is expanded; when false the whole bar collapses to nothing.
 * @param initialText Text to restore into the send field on first show (e.g. after rotation or
 *   hiding the whole toolbar).
 * @param callbacks Bridge back into the activity.
 * @param onLeaveWritingPage The user paged or collapsed off the text-send field; hand focus back
 *   to the terminal so the keyboard follows it. Java handles the same when it hides the field.
 * @param keysCollapsible Whether the pill's hide chevron and downward swipe may hide the keys; off
 *   when the user disabled the floating chevron, because the grid then cannot be restored.
 * @param onHideKeys Collapses the key grid from the pill chevron, downward swipe or accessibility
 *   action.
 * @param onDraftTextChanged Reports every edit of the writing field so the draft can outlive the
 *   bar's composition.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExtraKeysBar(
    state: ExtraKeysState,
    keysVisible: Boolean,
    initialText: String?,
    animationsEnabled: Boolean,
    callbacks: ShellHostCallbacks,
    onLeaveWritingPage: () -> Unit,
    modifier: Modifier = Modifier,
    keysCollapsible: Boolean = false,
    onHideKeys: () -> Unit = {},
    onKeysHeightChanged: (Int) -> Unit = {},
    onDraftTextChanged: (String) -> Unit = {},
) {
    // Hoisted above the pager so the live draft is applied when a writing page's view is created
    // and restored if that view is recreated while the bar stays composed.
    val pendingText = remember { Ref<String?>(initialText) }
    // The writing page's EditText, set once its AndroidView factory has run (which happens at bar
    // creation since every page stays composed).
    val editTextRef = remember { Ref<EditText?>(null) }
    val density = LocalDensity.current
    val gridHeight = with(density) { state.gridHeightPx.toDp() }
    val grid2Height = with(density) { state.grid2HeightPx.toDp() }
    val keyPages = LocalAppCustomization.current.layout.extraKeysPages.coerceIn(1, 2)
    val styleOverrides = LocalComponentCustomization.current.extraKeys.style
    val resolvedStyles = LocalResolvedComponentStyles.current.extraKeys
    val barStyles = resolveExtraKeysBarStyles(resolvedStyles, styleOverrides)
    val barStyle = barStyles.bar
    val writingFieldStyle = barStyles.writingField
    val writingPageHeight = writingFieldStyle?.size?.dp ?: WritingPageHeight
    val writingPage = if (keyPages == 1) 1 else 2
    fun pagerPage(statePage: Int): Int = when {
        statePage == ExtraKeysState.PAGE_KEYS -> ExtraKeysState.PAGE_KEYS
        keyPages == 2 && statePage == ExtraKeysState.PAGE_KEYS_2 -> ExtraKeysState.PAGE_KEYS_2
        statePage == ExtraKeysState.PAGE_WRITING -> writingPage
        // A stale second-grid page after the setting dropped to one keys page maps to the first
        // grid instead of the writing page (which shares index 1 in a two-page pager).
        else -> ExtraKeysState.PAGE_KEYS
    }

    fun statePage(pagerPage: Int): Int = when {
        pagerPage == ExtraKeysState.PAGE_KEYS -> ExtraKeysState.PAGE_KEYS
        keyPages == 2 && pagerPage == ExtraKeysState.PAGE_KEYS_2 -> ExtraKeysState.PAGE_KEYS_2
        pagerPage == writingPage -> ExtraKeysState.PAGE_WRITING
        else -> ExtraKeysState.PAGE_KEYS
    }

    // Not rememberSaveable: the activity-owned state resets to the keys page when the activity is
    // recreated (rotation, process death — the draft text is restored separately through
    // initialText), so a pager that saved its own position would disagree with the state on the
    // first frame and animate back. Both sides always start on the keys page.
    //
    // Recreate the pager when the page count changes: with one key page, pager index 1 is the
    // writing page, while with two key pages the same index is the second grid. Keeping the old
    // settled index after 2 -> 1 would otherwise make the collector treat the second grid as the
    // writing page and focus the field / show the IME.
    val pagerState = key(keyPages) {
        rememberPagerState(initialPage = pagerPage(state.page), pageCount = { writingPage + 1 })
    }

    // Removing the second grid while it is showing moves the state back to the first grid.
    LaunchedEffect(keyPages) {
        if (keyPages == 1 && state.page == ExtraKeysState.PAGE_KEYS_2) {
            state.page = ExtraKeysState.PAGE_KEYS
        }
    }

    // Collapsing returns to the first keys page: the pager is hidden behind the strip, and leaving
    // the writing page behind it would keep the IME bound to an invisible field. The settle effect
    // below then hands focus back to the terminal.
    LaunchedEffect(keysVisible) {
        if (!keysVisible && state.page != ExtraKeysState.PAGE_KEYS) {
            state.page = ExtraKeysState.PAGE_KEYS
        }
    }

    // External writes (Java's setExtraKeysTextInputVisible, the back arrow) move the pager. While
    // it is collapsed there is nothing to animate, so jump instead.
    LaunchedEffect(state.page) {
        val target = pagerPage(state.page)
        if (pagerState.settledPage != target) {
            if (keysVisible) pagerState.animateScrollToPage(target)
            else pagerState.scrollToPage(target)
        }
    }

    // The pager is the source of truth while the user drives it: adopt the settled page into the
    // state so text-input visibility and the IME input-mode logic in TermuxActivity follow.
    // Arriving on a *visible* writing page focuses the field and shows the IME; leaving it hands
    // focus back to the terminal (mirroring setExtraKeysTextInputVisible(false), which handles the
    // Java-initiated direction). Visibility is part of the key: the writing page can also be reached
    // while the keys are collapsed, so the page index alone does not change and the field would stay
    // unfocused behind the keyboard binding to the terminal.
    val currentKeysVisible by rememberUpdatedState(keysVisible)
    LaunchedEffect(pagerState, keyPages) {
        var previousWriting = false
        snapshotFlow {
            pagerState.settledPage == writingPage && currentKeysVisible
        }.collect { writing ->
            val page = statePage(pagerState.settledPage)
            if (state.page != page) state.page = page
            if (shouldHandBackFocus(previousWriting, writing)) {
                onLeaveWritingPage()
            }
            if (writing) {
                editTextRef.value?.let { editText ->
                    // Posted, not called directly: the pages stay composed beyond the viewport, so
                    // the writing page's AndroidView can still be unattached when the pager settles
                    // here. A focus request made then is dropped and the IME stays bound to the
                    // terminal; posted, it runs once the view is in the window.
                    editText.post {
                        editText.requestFocus()
                        KeyboardUtils.showSoftKeyboard(editText.context, editText)
                    }
                }
            }
            previousWriting = writing
        }
    }

    // Target height of the pager (collapse, page changes), applied without animation: the bar is a
    // sibling of the terminal, so an animated height resizes the terminal every frame, and each
    // size change resizes the pty and repaints. The alpha still eases so the content does not cut
    // out.
    // Fade first, then collapse once: an animated height would resize the pty every frame.
    var collapsePager by remember { mutableStateOf(!keysVisible) }
    LaunchedEffect(keysVisible) {
        if (keysVisible) {
            collapsePager = false
        } else {
            delay(if (animationsEnabled) ShellMotion.SHORT_MS.toLong() else 0L)
            collapsePager = true
        }
    }
    val pagerHeight = extraKeysPageHeight(
        statePage(pagerState.settledPage),
        keysVisible || !collapsePager,
        gridHeight,
        grid2Height,
        writingPageHeight,
    )
    val pagerAlpha by animateFloatAsState(
        targetValue = if (keysVisible) 1f else 0f,
        animationSpec = if (animationsEnabled) tween(ShellMotion.SHORT_MS, easing = ShellEaseOut) else snap(),
        label = "extraKeysPagerAlpha",
    )

    val backLabel = stringResource(R.string.action_back_to_keys)
    // The strip and header belong to the keys: they leave with the pager's fade instead of
    // shrinking the bar in a separate frame, so collapsing resizes the terminal once.
    val chromeVisible = keysVisible || !collapsePager
    val settledPage = statePage(pagerState.settledPage)
    val indicatorPage = pagerState.settledPage
    val pageCount = writingPage + 1
    val pageName = stringResource(
        when (settledPage) {
            ExtraKeysState.PAGE_KEYS -> R.string.extra_keys_page_keys
            ExtraKeysState.PAGE_KEYS_2 -> R.string.extra_keys_page_keys_2
            else -> R.string.extra_keys_page_writing
        },
    )
    val pageStateLabel = stringResource(
        R.string.extra_keys_page_state,
        pageName,
        indicatorPage + 1,
        pageCount,
    )
    val hideLabel = stringResource(R.string.action_hide_keys)
    val nextPageLabel = stringResource(R.string.extra_keys_next_page)

    Column(
        modifier = modifier
            .fillMaxWidth()
            // Without an explicit override the bar stays opaque: keys and labels must never sit on
            // arbitrary terminal pixels. An override applies its resolved fill, shape and outline.
            .then(
                if (barStyle != null) {
                    Modifier.partBackground(barStyle)
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surface)
                },
            )
            .downwardSwipeToHide(enabled = keysCollapsible && keysVisible, onHide = onHideKeys),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = keysVisible,
                // Keep every grid composed: the activity reads modifier state from page one while
                // another page is showing, and the shared map must not be torn down on a swipe.
                beyondViewportPageCount = writingPage,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pagerHeight)
                    .onSizeChanged { onKeysHeightChanged(it.height) }
                    .clipToBounds()
                    .graphicsLayer { alpha = pagerAlpha }
                    .testTag(ExtraKeysBarTags.PAGER)
                    .semantics {
                        stateDescription = pageStateLabel
                        if (keysCollapsible) {
                            customActions = listOf(
                                CustomAccessibilityAction(hideLabel) {
                                    onHideKeys()
                                    true
                                },
                            )
                        }
                    }
                    .then(
                        if (pagerHeight > 0.dp) Modifier else Modifier.semantics { hideFromAccessibility() },
                    ),
            ) { page ->
                when {
                    page == ExtraKeysState.PAGE_KEYS -> KeysPage(
                        page = page,
                        gridHeight = gridHeight,
                        callbacks = callbacks,
                    )

                    keyPages == 2 && page == ExtraKeysState.PAGE_KEYS_2 -> KeysPage(
                        page = page,
                        gridHeight = grid2Height,
                        callbacks = callbacks,
                    )

                    else -> TextInputPage(
                        pendingText = pendingText,
                        editTextRef = editTextRef,
                        callbacks = callbacks,
                        // The back arrow leaves the writing page for the first key grid; the settle
                        // effect above then hands focus (and so the IME) back to the terminal.
                        onBack = { state.page = ExtraKeysState.PAGE_KEYS },
                        backLabel = backLabel,
                        style = writingFieldStyle,
                        onDraftTextChanged = { draft ->
                            pendingText.value = draft
                            onDraftTextChanged(draft)
                        },
                    )
                }
            }
            if (chromeVisible && pageCount > 1) {
                PageDots(
                    page = indicatorPage,
                    pageCount = pageCount,
                    style = barStyles.pageDots,
                    inactiveColorOverridden = styleOverrides.pageDots.outline != null,
                    hideLabel = hideLabel,
                    nextPageLabel = nextPageLabel,
                    onNextPage = if (keysVisible) {
                        {
                            val nextPage = (pagerState.settledPage + 1) % pageCount
                            state.page = statePage(nextPage)
                        }
                    } else {
                        null
                    },
                    onHideKeys = if (keysCollapsible && keysVisible) onHideKeys else null,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = pagerAlpha },
                )
            }
        }
    }
}

/**
 * Compact interactive page dots floating transparently just above the bar's top edge. Tapping the
 * dots advances to the next page; when keys are collapsible they also carry the hide-keys chevron,
 * so collapsing never depends on a hidden swipe. The overlay sits outside the bar's measured height
 * and its 28dp-thick targets match the pill and end at the bar's top edge: it never changes
 * terminal space or covers keys.
 */
@Composable
private fun PageDots(
    page: Int,
    pageCount: Int,
    style: ResolvedPartStyle?,
    inactiveColorOverridden: Boolean,
    hideLabel: String,
    nextPageLabel: String,
    onNextPage: (() -> Unit)?,
    onHideKeys: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val activeColor = style?.partContentColor() ?: MaterialTheme.colorScheme.primary
    val inactiveColor = if (style == null) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    } else {
        style.partOutlineColor().let { if (inactiveColorOverridden) it else it.copy(alpha = 0.55f) }
    }
    val pillThickness = 28.dp
    val activeSize = (style?.size ?: 5f).coerceIn(2f, 8f).dp
    val inactiveSize = ((style?.size ?: 5f) - 1f).coerceIn(2f, 8f).dp

    // The overlay fills the bar's Box (matchParentSize) so it never contributes measured height.
    // Each target is as thick as the visual pill and ends at the bar's top edge, so it neither
    // overlaps the key grid nor intercepts terminal touches above the pill.
    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .offset(y = -pillThickness)
                .requiredHeight(pillThickness),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val dots: @Composable () -> Unit = {
                Row(
                    modifier = Modifier
                        .height(pillThickness)
                        .testTag(ExtraKeysBarTags.PAGE_DOTS)
                        .padding(start = 6.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(pageCount) { index ->
                        val active = index == page
                        Box(
                            modifier = Modifier
                                .size(if (active) activeSize else inactiveSize)
                                .clip(CircleShape)
                                .background(if (active) activeColor else inactiveColor),
                        )
                    }
                }
            }
            if (onNextPage != null) {
                Box(
                    modifier = Modifier
                        .requiredWidth(48.dp)
                        .requiredHeight(pillThickness)
                        .clickable(role = Role.Button) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onNextPage()
                        }
                        .semantics {
                            contentDescription = nextPageLabel
                            role = Role.Button
                        },
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    dots()
                }
            } else {
                Box(
                    modifier = Modifier
                        .requiredWidth(48.dp)
                        .requiredHeight(pillThickness),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    dots()
                }
            }
            if (onHideKeys != null) {
                Box(
                    modifier = Modifier
                        .requiredWidth(48.dp)
                        .requiredHeight(pillThickness)
                        .clickable(role = Role.Button) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onHideKeys()
                        }
                        .semantics {
                            contentDescription = hideLabel
                            role = Role.Button
                        },
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .height(pillThickness),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Icon(
                            imageVector = QuickActionIcons.ChevronDown,
                            contentDescription = null,
                            tint = activeColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Distance a downward drag must cover before hiding the extra keys. */
private val HideKeysSwipeThreshold = 24.dp

/**
 * Hides the bar after a downward drag of at least [HideKeysSwipeThreshold]. Never consumes the
 * pointer stream: horizontal pager swipes and native key swipe-up popups keep their gestures.
 */
private fun Modifier.downwardSwipeToHide(enabled: Boolean, onHide: () -> Unit): Modifier {
    if (!enabled) return this
    return pointerInput(enabled, onHide) {
        val threshold = HideKeysSwipeThreshold.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            var dragged = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dy = change.position.y - change.previousPosition.y
                if (dy > 0f) {
                    dragged += dy
                    if (dragged >= threshold) {
                        onHide()
                        break
                    }
                } else if (dy < 0f) {
                    dragged = 0f
                }
            }
        }
    }
}

/**
 * A key-grid page of the pager ([ExtraKeysState.PAGE_KEYS] or [ExtraKeysState.PAGE_KEYS_2]): the
 * shared [ExtraKeysView] engine embedded through [AndroidView] so a user's custom layout for that
 * page, modifier buttons, swipe-up popups and long-press repeat keep working unchanged. All pages
 * stay composed (see [ExtraKeysBar]), so the create/release contract with the activity fires only
 * when the whole bar is hidden or the activity is torn down, not on page changes or key collapse.
 *
 * @param page The pager page this grid renders, so the activity can tell the two instances apart
 *   when it wires them to their own layout.
 */
@Composable
private fun KeysPage(page: Int, gridHeight: Dp, callbacks: ShellHostCallbacks) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // requiredHeight, not height: while the pager is collapsed the parent is 0px tall,
            // and measuring the weighted GridLayout at zero height makes Android GridLayout drop
            // its upper-bound arc. On expand every row then takes the full bar height. Keeping the
            // grid laid out at its configured height lets the pager clip it instead.
            .requiredHeight(gridHeight),
    ) {
        AndroidView(
            factory = { context ->
                val extraKeysView = LayoutInflater.from(context)
                    .inflate(R.layout.view_terminal_toolbar_extra_keys, null) as ExtraKeysView
                callbacks.onExtraKeysViewCreated(page, extraKeysView)
                extraKeysView
            },
            onRelease = { callbacks.onExtraKeysViewReleased(page) },
            modifier = Modifier
                .fillMaxWidth()
                // Fixed intrinsic height so the grid keeps re-flowing its keys only when the
                // preference changes, not while the pager's height animates above it.
                .height(gridHeight),
        )
    }
}
