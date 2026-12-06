package com.termux.view

import com.termux.terminal.SearchMatch

/** Pure viewport math for search highlights; Android-free so it is unit-testable on a plain JVM. */
object SearchHighlights {

    /**
     * Viewport rects `{left, top, right, bottom}` for each visual row of [match] that intersects
     * `[firstRow, lastRowExclusive)`. [match] rows are absolute; [topRow] may be negative.
     */
    @JvmStatic
    fun rectsFor(
        match: SearchMatch,
        topRow: Int,
        transcriptRows: Int,
        firstRow: Int,
        lastRowExclusive: Int,
        cellWidth: Float,
        rowSpacing: Float,
        origin: Float,
        columns: Int,
    ): List<FloatArray> {
        val rects = ArrayList<FloatArray>()
        for (row in match.startRow..match.endRow) {
            val externalRow = row - transcriptRows
            if (externalRow < firstRow || externalRow >= lastRowExclusive) continue
            val startCol = if (row == match.startRow) match.startCol else 0
            val endCol = if (row == match.endRow) match.endCol else columns
            if (endCol <= startCol) continue
            val top = origin + (externalRow - topRow) * rowSpacing
            rects.add(
                floatArrayOf(
                    startCol * cellWidth,
                    top,
                    endCol * cellWidth,
                    top + rowSpacing,
                ),
            )
        }
        return rects
    }
}
