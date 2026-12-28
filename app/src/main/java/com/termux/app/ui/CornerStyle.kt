package com.termux.app.ui

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle

/**
 * The outline every customizable corner control shares: the floating handles, the sessions-bar
 * buttons and the session tabs. A radius of 0 is a rectangle; for [CornerStyle.ROUNDED] 24dp is
 * fully round on a 48dp control, and for [CornerStyle.CUT] it is the widest chamfer that control
 * takes without turning into a diamond.
 *
 * Returns a [CornerBasedShape] so the same value can populate `Shapes`, which every Material
 * component reads.
 */
internal fun cornerShape(
    style: CornerStyle,
    radiusDp: Int,
    topStart: Boolean = true,
    topEnd: Boolean = true,
    bottomEnd: Boolean = true,
    bottomStart: Boolean = true,
): CornerBasedShape = when (style) {
    CornerStyle.ROUNDED -> RoundedCornerShape(
        topStart = if (topStart) radiusDp.dp else 0.dp,
        topEnd = if (topEnd) radiusDp.dp else 0.dp,
        bottomEnd = if (bottomEnd) radiusDp.dp else 0.dp,
        bottomStart = if (bottomStart) radiusDp.dp else 0.dp,
    )
    CornerStyle.CUT -> ChamferCornerShape(radiusDp, topStart, topEnd, bottomEnd, bottomStart)
}

/** Shape for one segment of a segmented button: only the row's outer corners are styled. */
internal fun segmentedButtonShape(
    index: Int,
    count: Int,
    style: CornerStyle,
    radiusDp: Int,
): CornerBasedShape = cornerShape(
    style = style,
    radiusDp = radiusDp,
    topStart = index == 0,
    bottomStart = index == 0,
    topEnd = index == count - 1,
    bottomEnd = index == count - 1,
)

/**
 * A cut corner that stays a chamfer at the top of the radius slider.
 *
 * `CutCornerShape(r)` cuts every corner by `r` along both edges, so `r` at half the shorter side
 * turns a square control into a diamond — 24 dp on the 48 dp handles does exactly that. Here the
 * chamfer clamps the radius to half the shorter side first (as rounded corners do) and removes
 * about the area a rounded corner of that radius removes (`c²/2 = r²(1 − π/4)`, so `c ≈ 0.655 r`);
 * [chamferCutPx] also caps the cut below half the shorter side whatever the size.
 */
internal data class ChamferCornerShape(
    val radiusDp: Int,
    val cutTopStart: Boolean = true,
    val cutTopEnd: Boolean = true,
    val cutBottomEnd: Boolean = true,
    val cutBottomStart: Boolean = true,
) : CornerBasedShape(
    topStart = CornerSize(radiusDp.dp),
    topEnd = CornerSize(radiusDp.dp),
    bottomEnd = CornerSize(radiusDp.dp),
    bottomStart = CornerSize(radiusDp.dp),
) {

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val minSide = size.minDimension
        val topStartCut = if (cutTopStart) chamferCutPx(topStart, minSide) else 0f
        val topEndCut = if (cutTopEnd) chamferCutPx(topEnd, minSide) else 0f
        val bottomEndCut = if (cutBottomEnd) chamferCutPx(bottomEnd, minSide) else 0f
        val bottomStartCut = if (cutBottomStart) chamferCutPx(bottomStart, minSide) else 0f
        if (topStartCut <= 0f && topEndCut <= 0f && bottomEndCut <= 0f && bottomStartCut <= 0f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val width = size.width
        val height = size.height
        val path = Path().apply {
            moveTo(topStartCut, 0f)
            lineTo(width - topEndCut, 0f)
            lineTo(width, topEndCut)
            lineTo(width, height - bottomEndCut)
            lineTo(width - bottomEndCut, height)
            lineTo(bottomStartCut, height)
            lineTo(0f, height - bottomStartCut)
            lineTo(0f, topStartCut)
            close()
        }
        return Outline.Generic(path)
    }

    /**
     * The chamfer is uniform by construction, so every copy is this shape. The corner sizes are
     * deliberately ignored: [createOutline] derives one cut from the requested radius and the
     * control's shorter side, which is what keeps a copy from producing four different cuts.
     */
    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): CornerBasedShape = this
}

/** Fraction of the radius that removes the same corner area as a rounded corner. */
internal const val CHAMFER_RATIO = 0.655f

/**
 * The chamfer, in pixels, for a requested corner radius of [radiusPx] on a control whose shorter
 * side is [minSidePx].
 *
 * The radius is clamped to half the shorter side first, matching rounded corners, then cut by
 * [CHAMFER_RATIO] and capped one pixel below half the shorter side so two cuts can never meet at
 * an edge midpoint and collapse the outline into a diamond.
 */
internal fun chamferCutPx(radiusPx: Float, minSidePx: Float): Float {
    val halfSide = (minSidePx / 2f).coerceAtLeast(0f)
    val cut = radiusPx.coerceIn(0f, halfSide) * CHAMFER_RATIO
    return cut.coerceAtMost((halfSide - 1f).coerceAtLeast(0f))
}


/**
 * The 1dp outline colour: the user's override when set, otherwise the theme's subtle outline variant.
 * Custom values are forced opaque so the border never disappears into the control background.
 */
internal fun cornerOutlineColor(customColor: Int?, themeColor: Color): Color = when {
    customColor == null -> themeColor
    else -> Color(customColor or 0xFF000000.toInt())
}
