// The inflated extra-key views are the root of their AndroidView hosts, so there is no parent
// to attach to and no layout params to resolve from one.
@file:SuppressLint("InflateParams")

package com.termux.app.ui.keys

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toDrawable
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.widget.EditText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.R
import kotlinx.coroutines.delay
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.keys.shouldHandBackFocus
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.onlyIfOverridden
import com.termux.app.ui.partBackground
import com.termux.app.ui.snippets.SnippetChipsRow
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.ShellMotion
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.view.KeyboardUtils

/** Natural height of the writing (text-send) page of the bar, in dp. */
internal val WritingPageHeight = 56.dp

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

/**
 * The bottom extra-keys bar: a pager with one or two key grids (each with an independent layout)
 * plus the text-send field. Pages are reached by swiping the pager. The bar has no collapse
 * control of its own: a floating handle in [com.termux.app.ui.ShellHandleLayer] sits just above it,
 * so it never covers a key, and while the keys are collapsed the bar has no height left and the
 * handle sits at the bottom edge.
 *
 * Both key grids are the shared `ExtraKeysView` engine, embedded through [AndroidView] so a user's
 * custom `extra-keys` / `extra-keys-page2` layouts, modifier buttons, swipe-up popups and long-press
 * repeat keep working unchanged. All pages stay composed while the bar is up, so the field
 * keeps its draft text and the view contracts below fire only on whole-bar hide or teardown.
 *
 * @param state Shell-owned bar state (visibility, grid heights, current page).
 * @param keysVisible Whether the pager is expanded; when false the whole bar collapses to nothing.
 * @param initialText Text to restore into the send field on first show (e.g. after rotation).
 * @param callbacks Bridge back into the activity.
 * @param onLeaveWritingPage The user paged or collapsed off the text-send field; hand focus back
 *   to the terminal so the keyboard follows it. Java handles the same when it hides the field.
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
    snippets: List<Snippet> = emptyList(),
    onInsertSnippet: (String) -> Unit = {},
) {
    // Hoisted above the pager so restored text is applied once when the writing page's view is
    // created, and not re-applied on every recomposition of the bar.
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
    val barStyle = resolvedStyles.bar.onlyIfOverridden(styleOverrides.bar)
    val writingFieldStyle = resolvedStyles.writingField.onlyIfOverridden(styleOverrides.writingField)
    val snippetChipStyle = resolvedStyles.snippetChip.onlyIfOverridden(styleOverrides.snippetChip)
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
    val pagerState = rememberPagerState(initialPage = pagerPage(state.page), pageCount = { writingPage + 1 })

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
    LaunchedEffect(pagerState, keysVisible, keyPages) {
        var previousWriting = false
        snapshotFlow {
            pagerState.settledPage == writingPage && keysVisible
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
    val showSnippets = snippets.isNotEmpty()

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
            ),
    ) {
        AnimatedVisibility(
            visible = showSnippets,
            enter = if (animationsEnabled) {
                fadeIn(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut)) +
                    expandVertically(tween(ShellMotion.MEDIUM_MS, easing = ShellEaseOut))
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut)) +
                    shrinkVertically(tween(ShellMotion.MEDIUM_MS, easing = ShellEaseOut))
            } else {
                ExitTransition.None
            },
        ) {
            SnippetChipsRow(
                items = snippets,
                onInsert = onInsertSnippet,
                style = snippetChipStyle,
            )
        }
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = keysVisible,
            // Keep every grid composed: the activity reads modifier state from page one while
            // another page is showing, and the shared map must not be torn down on a swipe.
            beyondViewportPageCount = writingPage,
            modifier = Modifier
                .fillMaxWidth()
                .height(pagerHeight)
                .clipToBounds()
                .graphicsLayer { alpha = pagerAlpha }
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
                )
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

/**
 * Page 3 of the pager (the old field above the keys): an [EditText] that writes a whole line to the
 * current session on send, with a back arrow that returns to the first key grid. Inflated from the
 * same layout as before so [com.termux.app.TermuxTerminalViewClient] can still find it by id. Focus
 * and the IME are driven by the bar when the pager settles here, not by the factory, which would
 * grab focus at bar creation while every page is composed.
 */
@Composable
private fun TextInputPage(
    pendingText: Ref<String?>,
    editTextRef: Ref<EditText?>,
    callbacks: ShellHostCallbacks,
    onBack: () -> Unit,
    backLabel: String,
    style: ResolvedPartStyle? = null,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        KeysBarIcon(
            label = backLabel,
            icon = QuickActionIcons.ArrowBack,
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(start = 4.dp),
        )

        // Always keep one WritingField and one wrapper call site: toggling the writing-field style
        // must not recompose into a different group and recreate the AndroidView (which would drop
        // the draft and let the old onRelease clear editTextRef).
        Box(
            modifier = Modifier
                .weight(1f)
                .then(if (style != null) Modifier.heightIn(min = style.size.dp) else Modifier)
                .fillMaxSize()
                .then(
                    if (style != null) {
                        Modifier
                            .partBackground(style)
                            .padding(horizontal = 8.dp)
                    } else {
                        Modifier
                    },
                ),
        ) {
            WritingField(
                pendingText = pendingText,
                editTextRef = editTextRef,
                callbacks = callbacks,
                style = style,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The text-send field. Keeps the inflated layout id and editor-action contract intact; when
 * [style] is set the text colour becomes the resolved content colour and the stock background is
 * replaced with a transparent one so the styled wrapper supplies the fill.
 */
@Composable
private fun WritingField(
    pendingText: Ref<String?>,
    editTextRef: Ref<EditText?>,
    callbacks: ShellHostCallbacks,
    style: ResolvedPartStyle?,
    modifier: Modifier,
) {
    val defaults = remember { Ref<Pair<Drawable?, Int>>(null) }
    AndroidView(
        factory = { context ->
            val editText = LayoutInflater.from(context)
                .inflate(R.layout.view_terminal_toolbar_text_input, null) as EditText
            defaults.value = editText.background to editText.currentTextColor
            editText.hint = context.getString(R.string.extra_keys_text_input_hint)
            pendingText.value?.takeIf { it.isNotEmpty() }?.let { editText.setText(it) }
            pendingText.value = null
            editText.setOnEditorActionListener { v, _, _ ->
                callbacks.onExtraKeysTextSend(v.text.toString())
                v.setText("")
                true
            }
            editTextRef.value = editText
            applyWritingFieldStyle(editText, style)
            editText
        },
        update = { editText ->
            if (style != null) {
                applyWritingFieldStyle(editText, style)
            } else {
                defaults.value?.let { (background, textColor) ->
                    editText.background = background
                    editText.setTextColor(textColor)
                }
            }
        },
        onRelease = { editTextRef.value = null },
        modifier = modifier,
    )
}

private fun applyWritingFieldStyle(editText: EditText, style: ResolvedPartStyle?) {
    if (style == null) return
    editText.setTextColor(style.content)
    editText.background = AndroidColor.TRANSPARENT.toDrawable()
}

/**
 * A clickable circled bar icon with a spoken label. A plain clickable [Icon] rather than an
 * IconButton: the 48dp touch target is explicit, while the glyph keeps its compact size.
 */
@Composable
private fun KeysBarIcon(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Simple observable holder for a value crossing a composition boundary. */
private class Ref<T>(var value: T?)
