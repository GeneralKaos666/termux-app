package com.termux.app.ui.sessions

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.sessions.TabBounds
import com.termux.app.ui.partOutlineColor
import com.termux.app.ui.partShape
import com.termux.app.ui.theme.shellSettleSpec
import kotlin.math.roundToInt

/** Horizontal inset of the active-tab pill, so it stays under the flat part of the tab capsule. */
private val TabIndicatorInset = 10.dp

/** The pill inset for a resolved active-tab style: capped by the tab's own corner radius. */
internal fun activeTabIndicatorInset(tabStyle: ResolvedPartStyle): Dp =
    minOf(TabIndicatorInset, tabStyle.cornerRadiusDp.dp)

/**
 * The pill under the active tab, in root pixels.
 *
 * Its input ([bounds]) is rewritten from layout on every scroll frame, so the read happens here
 * and not in [SessionsBar]: reading it in the row's scope would re-execute the row content (and
 * re-derive the LazyRow item content) once per frame while the strip is flung.
 */
@Composable
internal fun ActiveTabIndicator(
    bounds: State<TabBounds?>,
    rowLeftPx: Int,
    listState: LazyListState,
    animationsEnabled: Boolean,
    style: ResolvedPartStyle,
    styleOverride: PartStyle,
    tabStyle: ResolvedPartStyle,
    modifier: Modifier = Modifier,
) {
    val tabBounds = bounds.value ?: return
    val density = LocalDensity.current
    val indicatorColor = resolveIndicatorColor(style, styleOverride)
    val indicatorShape = if (
        styleOverride.cornerStyle != null || styleOverride.cornerRadiusDp != null
    ) {
        style.partShape()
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
    // Inset by the active tab's resolved corner radius so the pill stays under the flat part of
    // the capsule instead of poking past its rounded ends. A square tab needs no inset at all.
    val insetPx = with(density) { activeTabIndicatorInset(tabStyle).toPx() }.roundToInt()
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
                            style.partOutlineColor(),
                            indicatorShape,
                        )
                    } else {
                        Modifier
                    },
                )
                .testTag(SessionsBarTags.INDICATOR),
        )
    }
}
