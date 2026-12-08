package com.termux.terminal

/**
 * Renderer-facing view of an engine image placement. The engine's own types stay inside
 * `:terminal-emulator`; `:terminal-view` consumes only this class.
 *
 * @property anchorLine absolute line: scrollback rows + screen row
 * @property column 0-based anchor column
 * @property columns cell span horizontally
 * @property rows cell span vertically
 * @property srcX source rectangle X offset in image pixels
 * @property srcY source rectangle Y offset in image pixels
 * @property srcWidth source rectangle width in pixels, 0 = to the right edge
 * @property srcHeight source rectangle height in pixels, 0 = to the bottom edge
 * @property cellOffsetX sub-cell horizontal pixel offset within the anchor cell
 * @property cellOffsetY sub-cell vertical pixel offset within the anchor cell
 * @property zIndex stacking order; values below -2^30 draw under non-default cell backgrounds,
 *   -2^30..-1 under text, non-negative over text
 * @property placementId kitty placement id; 0 when the payload carried none
 * @property isVirtual true for kitty unicode-placeholder placements, which describe the image span
 *   but are never drawn as a rectangle of their own
 */
data class ImagePlacementInfo @JvmOverloads constructor(
    val imageId: Int,
    val anchorLine: Int,
    val column: Int,
    val columns: Int,
    val rows: Int,
    val srcX: Int,
    val srcY: Int,
    val srcWidth: Int,
    val srcHeight: Int,
    val cellOffsetX: Int,
    val cellOffsetY: Int,
    val zIndex: Int,
    val placementId: Int = 0,
    val isVirtual: Boolean = false,
)
