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
}
