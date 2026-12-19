package com.termux.app.domain.customization.indicator

import kotlin.math.max
import kotlin.math.roundToInt

/** Absolute pixel position of the indicator card inside its container. */
data class IndicatorPlacement(val leftPx: Int, val topPx: Int)

private enum class HorizontalSlot { START, CENTER, END }

private enum class VerticalSlot { TOP, CENTER, BOTTOM }

private fun IndicatorAnchor.horizontalSlot(): HorizontalSlot = when (this) {
    IndicatorAnchor.TOP_START,
    IndicatorAnchor.CENTER_START,
    IndicatorAnchor.BOTTOM_START,
    -> HorizontalSlot.START
    IndicatorAnchor.TOP_CENTER,
    IndicatorAnchor.CENTER,
    IndicatorAnchor.BOTTOM_CENTER,
    -> HorizontalSlot.CENTER
    IndicatorAnchor.TOP_END,
    IndicatorAnchor.CENTER_END,
    IndicatorAnchor.BOTTOM_END,
    -> HorizontalSlot.END
}

private fun IndicatorAnchor.verticalSlot(): VerticalSlot = when (this) {
    IndicatorAnchor.TOP_START,
    IndicatorAnchor.TOP_CENTER,
    IndicatorAnchor.TOP_END,
    -> VerticalSlot.TOP
    IndicatorAnchor.CENTER_START,
    IndicatorAnchor.CENTER,
    IndicatorAnchor.CENTER_END,
    -> VerticalSlot.CENTER
    IndicatorAnchor.BOTTOM_START,
    IndicatorAnchor.BOTTOM_CENTER,
    IndicatorAnchor.BOTTOM_END,
    -> VerticalSlot.BOTTOM
}

private fun placeAxis(
    slot: IndicatorSlotKind,
    safeStart: Int,
    safeEnd: Int,
    size: Int,
    offsetPx: Int,
    restingInsetPx: Int,
): Int {
    val safeSize = max(0, safeEnd - safeStart)
    val base = when (slot) {
        IndicatorSlotKind.START -> safeStart + restingInsetPx
        IndicatorSlotKind.CENTER -> safeStart + (safeSize - size) / 2
        IndicatorSlotKind.END -> safeEnd - size - restingInsetPx
    }
    val upper = max(safeStart, safeEnd - size)
    return (base + offsetPx).coerceIn(safeStart, upper)
}

private enum class IndicatorSlotKind { START, CENTER, END }

/** Computes the card position from safe bounds, anchor, resting inset, and signed offsets. */
fun placeIndicator(
    containerWidthPx: Int,
    containerHeightPx: Int,
    indicatorWidthPx: Int,
    indicatorHeightPx: Int,
    safeLeftPx: Int,
    safeTopPx: Int,
    safeRightInsetPx: Int,
    safeBottomInsetPx: Int,
    anchor: IndicatorAnchor,
    offsetXDp: Int,
    offsetYDp: Int,
    density: Float,
): IndicatorPlacement {
    val restingInsetPx = (IndicatorLimits.RESTING_INSET_DP * density).roundToInt()
    val offsetXPx = (offsetXDp * density).roundToInt()
    val offsetYPx = (offsetYDp * density).roundToInt()
    val horizontalSlot = when (anchor.horizontalSlot()) {
        HorizontalSlot.START -> IndicatorSlotKind.START
        HorizontalSlot.CENTER -> IndicatorSlotKind.CENTER
        HorizontalSlot.END -> IndicatorSlotKind.END
    }
    val verticalSlot = when (anchor.verticalSlot()) {
        VerticalSlot.TOP -> IndicatorSlotKind.START
        VerticalSlot.CENTER -> IndicatorSlotKind.CENTER
        VerticalSlot.BOTTOM -> IndicatorSlotKind.END
    }
    val left = placeAxis(
        slot = horizontalSlot,
        safeStart = safeLeftPx,
        safeEnd = containerWidthPx - safeRightInsetPx,
        size = indicatorWidthPx,
        offsetPx = offsetXPx,
        restingInsetPx = restingInsetPx,
    )
    val top = placeAxis(
        slot = verticalSlot,
        safeStart = safeTopPx,
        safeEnd = containerHeightPx - safeBottomInsetPx,
        size = indicatorHeightPx,
        offsetPx = offsetYPx,
        restingInsetPx = restingInsetPx,
    )
    return IndicatorPlacement(leftPx = left, topPx = top)
}
