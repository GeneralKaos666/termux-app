package com.termux.app.domain.customization.statusindicator

import kotlin.math.max
import kotlin.math.roundToInt

/** Absolute pixel position of the status indicator card inside its container. */
data class StatusIndicatorPlacement(val leftPx: Int, val topPx: Int)

private enum class HorizontalSlot { START, CENTER, END }

private enum class VerticalSlot { TOP, CENTER, BOTTOM }

private fun StatusIndicatorAnchor.horizontalSlot(): HorizontalSlot = when (this) {
    StatusIndicatorAnchor.TOP_START,
    StatusIndicatorAnchor.CENTER_START,
    StatusIndicatorAnchor.BOTTOM_START,
    -> HorizontalSlot.START
    StatusIndicatorAnchor.TOP_CENTER,
    StatusIndicatorAnchor.CENTER,
    StatusIndicatorAnchor.BOTTOM_CENTER,
    -> HorizontalSlot.CENTER
    StatusIndicatorAnchor.TOP_END,
    StatusIndicatorAnchor.CENTER_END,
    StatusIndicatorAnchor.BOTTOM_END,
    -> HorizontalSlot.END
}

private fun StatusIndicatorAnchor.verticalSlot(): VerticalSlot = when (this) {
    StatusIndicatorAnchor.TOP_START,
    StatusIndicatorAnchor.TOP_CENTER,
    StatusIndicatorAnchor.TOP_END,
    -> VerticalSlot.TOP
    StatusIndicatorAnchor.CENTER_START,
    StatusIndicatorAnchor.CENTER,
    StatusIndicatorAnchor.CENTER_END,
    -> VerticalSlot.CENTER
    StatusIndicatorAnchor.BOTTOM_START,
    StatusIndicatorAnchor.BOTTOM_CENTER,
    StatusIndicatorAnchor.BOTTOM_END,
    -> VerticalSlot.BOTTOM
}

private fun placeAxis(
    slot: StatusIndicatorSlotKind,
    safeStart: Int,
    safeEnd: Int,
    size: Int,
    offsetPx: Int,
    restingInsetPx: Int,
): Int {
    val safeSize = max(0, safeEnd - safeStart)
    val base = when (slot) {
        StatusIndicatorSlotKind.START -> safeStart + restingInsetPx
        StatusIndicatorSlotKind.CENTER -> safeStart + (safeSize - size) / 2
        StatusIndicatorSlotKind.END -> safeEnd - size - restingInsetPx
    }
    val upper = max(safeStart, safeEnd - size)
    return (base + offsetPx).coerceIn(safeStart, upper)
}

private enum class StatusIndicatorSlotKind { START, CENTER, END }

/** Computes the card position from safe bounds, anchor, resting inset, and signed offsets. */
fun placeStatusIndicator(
    containerWidthPx: Int,
    containerHeightPx: Int,
    statusIndicatorWidthPx: Int,
    statusIndicatorHeightPx: Int,
    safeLeftPx: Int,
    safeTopPx: Int,
    safeRightInsetPx: Int,
    safeBottomInsetPx: Int,
    anchor: StatusIndicatorAnchor,
    offsetXDp: Int,
    offsetYDp: Int,
    density: Float,
    topObstructionPx: Int = 0,
    bottomObstructionPx: Int = 0,
): StatusIndicatorPlacement {
    val restingInsetPx = (StatusIndicatorLimits.RESTING_INSET_DP * density).roundToInt()
    val offsetXPx = (offsetXDp * density).roundToInt()
    val offsetYPx = (offsetYDp * density).roundToInt()
    val horizontalSlot = when (anchor.horizontalSlot()) {
        HorizontalSlot.START -> StatusIndicatorSlotKind.START
        HorizontalSlot.CENTER -> StatusIndicatorSlotKind.CENTER
        HorizontalSlot.END -> StatusIndicatorSlotKind.END
    }
    val verticalSlot = when (anchor.verticalSlot()) {
        VerticalSlot.TOP -> StatusIndicatorSlotKind.START
        VerticalSlot.CENTER -> StatusIndicatorSlotKind.CENTER
        VerticalSlot.BOTTOM -> StatusIndicatorSlotKind.END
    }
    val left = placeAxis(
        slot = horizontalSlot,
        safeStart = safeLeftPx,
        safeEnd = containerWidthPx - safeRightInsetPx,
        size = statusIndicatorWidthPx,
        offsetPx = offsetXPx,
        restingInsetPx = restingInsetPx,
    )
    val top = placeAxis(
        slot = verticalSlot,
        safeStart = safeTopPx + topObstructionPx.coerceAtLeast(0),
        safeEnd = containerHeightPx - safeBottomInsetPx - bottomObstructionPx.coerceAtLeast(0),
        size = statusIndicatorHeightPx,
        offsetPx = offsetYPx,
        restingInsetPx = restingInsetPx,
    )
    return StatusIndicatorPlacement(leftPx = left, topPx = top)
}
