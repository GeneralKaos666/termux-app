package com.termux.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The 48dp touch target of a floating shell handle, matching the old IconButton default. */
internal val ShellHandleSize: Dp = 48.dp

/** Gap between a shell handle at rest and its edge. */
internal val ShellHandleMargin: Dp = 4.dp

/** Space reserved between snippet chips and the extra keys so the chevron sits between them. */
internal val KeysChevronGap: Dp = ShellHandleSize + ShellHandleMargin

/**
 * Top-start corner of a floating shell handle, in pixels, inside the shell box. Plain data so the
 * corner and clamp maths stay free of Compose and are unit-testable.
 */
internal data class HandlePosition(val x: Float, val y: Float)

/**
 * The box a floating shell handle moves in, with the margins and bottom obstruction it must respect.
 *
 * [bottomObstructionPx] is the height of whatever sits at the bottom of the shell while the handle
 * is shown (the extra-keys bar), so a handle parked in the bottom corner still sits above it.
 */
internal data class HandleFrame(
    val widthPx: Float,
    val heightPx: Float,
    val handleSizePx: Float,
    val marginPx: Float,
    val bottomObstructionPx: Float = 0f,
) {

    /** The corner position a handle starts at before the user drags it. */
    fun defaultPosition(atTop: Boolean): HandlePosition = clamp(
        HandlePosition(
            x = widthPx - handleSizePx - marginPx,
            y = if (atTop) marginPx else heightPx - handleSizePx - marginPx - bottomObstructionPx,
        ),
    )

    /** Keeps a dragged position inside the margins, even when the box is smaller than the handle. */
    fun clamp(position: HandlePosition): HandlePosition = HandlePosition(
        x = position.x.coerceIn(marginPx, maxX()),
        y = position.y.coerceIn(marginPx, maxY()),
    )

    private fun maxX(): Float = (widthPx - handleSizePx - marginPx).coerceAtLeast(marginPx)

    private fun maxY(): Float =
        (heightPx - handleSizePx - marginPx - bottomObstructionPx).coerceAtLeast(marginPx)
}

/**
 * Height at the bottom of the shell a handle parked there must stay above.
 *
 * A hidden bar keeps the height it last measured: its exit is a fade, and `onSizeChanged` never
 * reports the collapsed `0` once the content is disposed. Visibility therefore decides here, not
 * the measurement, so a handle can reach the bottom edge after the bar leaves.
 */
internal fun bottomObstructionPx(
    extraKeysVisible: Boolean,
    extraKeysBarHeightPx: Int,
    sessionsExpanded: Boolean,
    sessionsAtTop: Boolean,
    sessionsBarHeightPx: Int,
): Int = (if (extraKeysVisible) extraKeysBarHeightPx else 0) +
    if (!sessionsAtTop && sessionsExpanded) sessionsBarHeightPx else 0
