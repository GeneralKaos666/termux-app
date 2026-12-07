package com.termux.view

import com.termux.terminal.ImagePlacementInfo
import kotlin.math.ceil

/**
 * Pure geometry for kitty unicode placeholder cells, mirroring the engine renderer: the matching
 * virtual placement supplies the cell span and source rectangle when present; otherwise the bitmap
 * size over the cell size does.
 */
object PlaceholderSlices {

    /**
     * The virtual placement a placeholder cell points at: same image and, when [placementId] is
     * non-zero, the same placement id. Null when the image has no virtual placement.
     */
    @JvmStatic
    fun placementFor(
        imageId: Int,
        placementId: Int,
        placements: List<ImagePlacementInfo>,
    ): ImagePlacementInfo? = placements.firstOrNull {
        it.isVirtual && it.imageId == imageId && (placementId == 0 || it.placementId == placementId)
    }

    /** Columns the image spans: the placement's, else the bitmap rounded up over the cell width. */
    @JvmStatic
    fun columnCount(placement: ImagePlacementInfo?, bitmapWidth: Int, cellWidth: Float): Int {
        if (placement != null && placement.columns > 0) return placement.columns
        val cell = cellWidth.toInt().coerceAtLeast(1)
        return ceil(bitmapWidth.toDouble() / cell).toInt().coerceAtLeast(1)
    }

    /** Rows the image spans: the placement's, else the bitmap rounded up over the cell height. */
    @JvmStatic
    fun rowCount(placement: ImagePlacementInfo?, bitmapHeight: Int, cellHeight: Float): Int {
        if (placement != null && placement.rows > 0) return placement.rows
        val cell = cellHeight.toInt().coerceAtLeast(1)
        return ceil(bitmapHeight.toDouble() / cell).toInt().coerceAtLeast(1)
    }

    /**
     * Source rectangle for one placeholder cell, or null when the indexes fall outside
     * [totalCols] x [totalRows] or the slice would be empty. Missing indexes (-1) count as 0;
     * the caller advances consecutive placeholders before calling.
     */
    @JvmStatic
    fun sourceRect(
        rowIndex: Int,
        colIndex: Int,
        placement: ImagePlacementInfo?,
        bitmapWidth: Int,
        bitmapHeight: Int,
        totalCols: Int,
        totalRows: Int,
    ): ImageViewport.IntRect? {
        if (totalCols <= 0 || totalRows <= 0 || bitmapWidth <= 0 || bitmapHeight <= 0) return null
        val row = rowIndex.coerceAtLeast(0)
        val col = colIndex.coerceAtLeast(0)
        if (row >= totalRows || col >= totalCols) return null

        val baseX = (placement?.srcX ?: 0).coerceIn(0, bitmapWidth)
        val baseY = (placement?.srcY ?: 0).coerceIn(0, bitmapHeight)
        val spanWidth = if (placement != null && placement.srcWidth > 0) {
            placement.srcWidth
        } else {
            bitmapWidth - baseX
        }.coerceIn(0, bitmapWidth - baseX)
        val spanHeight = if (placement != null && placement.srcHeight > 0) {
            placement.srcHeight
        } else {
            bitmapHeight - baseY
        }.coerceIn(0, bitmapHeight - baseY)
        if (spanWidth <= 0 || spanHeight <= 0) return null

        val left = baseX + col * spanWidth / totalCols
        val top = baseY + row * spanHeight / totalRows
        val nextLeft = baseX + (col + 1) * spanWidth / totalCols
        val nextTop = baseY + (row + 1) * spanHeight / totalRows
        val finalLeft = left.coerceIn(0, bitmapWidth)
        val finalTop = top.coerceIn(0, bitmapHeight)
        if (finalLeft >= bitmapWidth || finalTop >= bitmapHeight) return null

        val width = (nextLeft - left).coerceAtLeast(1).coerceAtMost(bitmapWidth - finalLeft)
        val height = (nextTop - top).coerceAtLeast(1).coerceAtMost(bitmapHeight - finalTop)
        return ImageViewport.IntRect(finalLeft, finalTop, finalLeft + width, finalTop + height)
    }
}
