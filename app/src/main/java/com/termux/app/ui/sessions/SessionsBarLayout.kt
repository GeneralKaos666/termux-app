package com.termux.app.ui.sessions

import com.termux.app.domain.customization.component.SessionBarControl

/** Width a tab strip keeps even when every configurable control is enabled. */
internal const val SESSION_BAR_MIN_TABS_WIDTH_DP = 96f
internal const val SESSION_CONTROL_SIZE_DP = 48f
internal const val SESSION_CONTROL_GAP_DP = 8f

/** Controls kept in each slot, plus the controls moved into the overflow menu. */
internal data class SessionBarControlLayout(
    val leading: List<SessionBarControl>,
    val trailing: List<SessionBarControl>,
    val overflow: List<SessionBarControl>,
)

/**
 * Fits the enabled session-bar controls around a minimum tab strip. When all controls do not fit,
 * the last control of whichever slot currently has more is moved into the overflow menu (ties move
 * trailing controls first), one at a time, until the layout fits with the overflow button.
 */
internal fun layoutSessionBarControls(
    leading: List<SessionBarControl>,
    trailing: List<SessionBarControl>,
    barWidthDp: Float,
    minTabsWidthDp: Float = SESSION_BAR_MIN_TABS_WIDTH_DP,
    controlSizeDp: Float = SESSION_CONTROL_SIZE_DP,
    gapDp: Float = SESSION_CONTROL_GAP_DP,
    horizontalPaddingDp: Float = 8f,
): SessionBarControlLayout {
    fun fixedWidth(leadCount: Int, trailCount: Int, overflow: Boolean): Float {
        var width = horizontalPaddingDp
        if (leadCount > 0) {
            width += leadCount * controlSizeDp + (leadCount - 1) * gapDp + gapDp
        }
        val trailItems = trailCount + if (overflow) 1 else 0
        if (trailItems > 0) {
            width += gapDp + trailItems * controlSizeDp + (trailItems - 1) * gapDp
        }
        return width
    }

    val budget = (barWidthDp - minTabsWidthDp).coerceAtLeast(0f)
    if (fixedWidth(leading.size, trailing.size, false) <= budget) {
        return SessionBarControlLayout(leading, trailing, emptyList())
    }

    val visibleLeading = leading.toMutableList()
    val visibleTrailing = trailing.toMutableList()
    val hiddenLeading = ArrayDeque<SessionBarControl>()
    val hiddenTrailing = ArrayDeque<SessionBarControl>()
    while (visibleLeading.isNotEmpty() || visibleTrailing.isNotEmpty()) {
        if (fixedWidth(visibleLeading.size, visibleTrailing.size, overflow = true) <= budget) break
        if (visibleLeading.size > visibleTrailing.size) {
            hiddenLeading.addFirst(visibleLeading.removeAt(visibleLeading.lastIndex))
        } else {
            hiddenTrailing.addFirst(visibleTrailing.removeAt(visibleTrailing.lastIndex))
        }
    }
    return SessionBarControlLayout(
        leading = visibleLeading,
        trailing = visibleTrailing,
        overflow = hiddenLeading + hiddenTrailing,
    )
}

/**
 * Strength of the scroll-edge fade (0 clear, 1 opaque).
 *
 * The fade exists only where content is hidden: an edge sitting at its scroll boundary draws
 * nothing, and a scroll of a pixel or two is below the ramp threshold, so the bar does not blink a
 * gradient while the user is just tapping tabs.
 */
internal fun edgeFadeAlpha(
    scrollFraction: Float,
    atStart: Boolean,
    atEnd: Boolean,
    leading: Boolean,
): Float {
    if (if (leading) atStart else atEnd) return 0f
    val fraction = scrollFraction.coerceIn(0f, 1f)
    if (fraction < 0.02f) return 0f
    return ((fraction - 0.02f) / 0.1f).coerceIn(0f, 1f)
}

/**
 * How far the row must scroll to bring a tab into view: `0` when it is fully visible, the negative
 * leading overlap when it starts before the viewport, and the positive trailing overlap when it ends
 * past it. A tab wider than the viewport therefore scrolls to its leading edge.
 */
internal fun minimalScrollDelta(tabOffset: Int, tabSize: Int, viewportStart: Int, viewportEnd: Int): Int {
    val leadingOverlap = tabOffset - viewportStart
    val trailingOverlap = tabOffset + tabSize - viewportEnd
    return when {
        leadingOverlap < 0 -> leadingOverlap
        trailingOverlap > 0 -> trailingOverlap
        else -> 0
    }
}
