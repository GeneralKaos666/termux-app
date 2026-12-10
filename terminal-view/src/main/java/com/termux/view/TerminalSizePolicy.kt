package com.termux.view

/**
 * How many columns and rows fit a terminal view.
 *
 * The grid is clamped to [MIN_COLUMNS_OR_ROWS] because a smaller PTY cannot host a prompt, and the
 * row math subtracts the font's ascent first so the last visible line is not half cut off. Integer
 * truncation is intentional: a partial glyph or line is not addressable.
 */
object TerminalSizePolicy {

    /** The smallest grid the view will request, in both directions. */
    const val MIN_COLUMNS_OR_ROWS = 4

    /** The number of columns that fit [viewWidth] at [fontWidth]. */
    fun columns(viewWidth: Int, fontWidth: Float): Int =
        Math.max(MIN_COLUMNS_OR_ROWS, (viewWidth / fontWidth).toInt())

    /**
     * The number of rows that fit [viewHeight], where [lineSpacingAndAscent] is what the first row
     * does not have available.
     */
    fun rows(viewHeight: Int, lineSpacingAndAscent: Int, lineSpacing: Int): Int =
        Math.max(MIN_COLUMNS_OR_ROWS, (viewHeight - lineSpacingAndAscent) / lineSpacing)

    /**
     * The scrollback row to show after the session or emulator was rebound.
     *
     * A cached row is expressed relative to the top of the viewport, so it stays valid only while
     * the transcript is still at least that deep. Restoring an out-of-range row would leave the
     * viewport above the oldest line and paint nothing, so it falls back to the bottom.
     */
    fun restoredTopRow(cachedTopRow: Int, transcriptRows: Int): Int =
        if (cachedTopRow >= -transcriptRows) cachedTopRow else 0
}
