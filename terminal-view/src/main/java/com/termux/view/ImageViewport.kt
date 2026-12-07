package com.termux.view

import com.termux.terminal.ImagePlacementInfo

/**
 * Pure geometry for image placements. Keeping this Android-free makes the absolute-row mapping,
 * source-rect clamping and z-pass split testable on a plain JVM.
 */
object ImageViewport {

    class Rect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    )

    class IntRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    )

    /** Kitty's z-order buckets, in paint order. */
    enum class Pass { UNDER_BG, UNDER_TEXT, OVER_TEXT }

    /**
     * -2^30 is the engine's cut for images drawn below cell backgrounds. Values in
     * [-2^30, 0) draw above backgrounds but below glyphs; zero and up draw over text.
     */
    @JvmStatic
    fun passFor(zIndex: Int): Pass = when {
        zIndex < -1_073_741_824 -> Pass.UNDER_BG
        zIndex < 0 -> Pass.UNDER_TEXT
        else -> Pass.OVER_TEXT
    }

    @JvmStatic
    fun isNegativeZ(placement: ImagePlacementInfo): Boolean = placement.zIndex < 0

    /**
     * Viewport rect for [placement], or null when it does not intersect rows
     * `[firstRow, lastRowExclusive)`. [anchorLine] is absolute; the viewport is relative to
     * [topRow], whose negative part is the transcript.
     */
    @JvmStatic
    fun destination(
        placement: ImagePlacementInfo,
        topRow: Int,
        transcriptRows: Int,
        origin: Float,
        cellWidth: Float,
        cellHeight: Float,
        firstRow: Int,
        lastRowExclusive: Int,
    ): Rect? {
        val externalRow = placement.anchorLine - transcriptRows
        if (externalRow + placement.rows <= firstRow || externalRow >= lastRowExclusive) return null
        if (cellWidth <= 0f || cellHeight <= 0f || placement.columns <= 0 || placement.rows <= 0) return null

        val left = placement.column * cellWidth + placement.cellOffsetX
        val top = origin + (externalRow - topRow) * cellHeight + placement.cellOffsetY
        return Rect(left, top, left + placement.columns * cellWidth, top + placement.rows * cellHeight)
    }

    /** Source rect clamped to the bitmap, with zero width/height meaning "to the edge". */
    @JvmStatic
    fun source(placement: ImagePlacementInfo, bitmapWidth: Int, bitmapHeight: Int): IntRect? {
        if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
        val x = placement.srcX.coerceIn(0, bitmapWidth)
        val y = placement.srcY.coerceIn(0, bitmapHeight)
        val width = (if (placement.srcWidth > 0) placement.srcWidth else bitmapWidth - x)
            .coerceIn(0, bitmapWidth - x)
        val height = (if (placement.srcHeight > 0) placement.srcHeight else bitmapHeight - y)
            .coerceIn(0, bitmapHeight - y)
        if (width <= 0 || height <= 0) return null
        return IntRect(x, y, x + width, y + height)
    }
}
