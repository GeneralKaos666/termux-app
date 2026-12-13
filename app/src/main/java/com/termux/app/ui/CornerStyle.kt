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
internal fun cornerShape(style: CornerStyle, radiusDp: Int): CornerBasedShape = when (style) {
    CornerStyle.ROUNDED -> RoundedCornerShape(radiusDp.dp)
    CornerStyle.CUT -> ChamferCornerShape(radiusDp)
}

/**
 * A cut corner that stays a chamfer at the top of the radius slider.
 *
 * `CutCornerShape(r)` cuts every corner by `r` along both edges, so `r` at half the shorter side
 * turns a square control into a diamond — 24 dp on the 48 dp handles does exactly that. Here the
 * chamfer removes about the area a rounded corner of the same radius removes (`c²/2 = r²(1 − π/4)`,
 * so `c ≈ 0.655 r`), and [chamferCutPx] caps it below half the shorter side whatever the size.
 */
internal data class ChamferCornerShape(val radiusDp: Int) : CornerBasedShape(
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
        val cut = chamferCutPx(topStart, size.minDimension)
        if (cut <= 0f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val width = size.width
        val height = size.height
        val path = Path().apply {
            moveTo(cut, 0f)
            lineTo(width - cut, 0f)
            lineTo(width, cut)
            lineTo(width, height - cut)
            lineTo(width - cut, height)
            lineTo(cut, height)
            lineTo(0f, height - cut)
            lineTo(0f, cut)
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
 * Capped one pixel below half the shorter side so two cuts can never meet at an edge midpoint and
 * collapse the outline into a diamond.
 */
internal fun chamferCutPx(radiusPx: Float, minSidePx: Float): Float =
    (radiusPx * CHAMFER_RATIO).coerceAtMost((minSidePx / 2f - 1f).coerceAtLeast(0f))


/**
 * The 1dp outline colour: the user's override when set, otherwise the theme's subtle outline variant.
 * Custom values are forced opaque so the border never disappears into the control background.
 */
internal fun cornerOutlineColor(customColor: Int?, themeColor: Color): Color = when {
    customColor == null -> themeColor
    else -> Color(customColor or 0xFF000000.toInt())
}
