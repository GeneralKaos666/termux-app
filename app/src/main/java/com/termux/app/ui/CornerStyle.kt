package com.termux.app.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle

/**
 * The outline every customizable corner control shares: the floating handles, the sessions-bar
 * buttons and the session tabs. A radius of 0 is a rectangle; for [CornerStyle.ROUNDED] 24dp is
 * fully round on a 48dp control, and for [CornerStyle.CUT] it is the widest chamfer that control
 * takes without turning into a diamond.
 */
internal fun cornerShape(style: CornerStyle, radiusDp: Int): Shape = when (style) {
    CornerStyle.ROUNDED -> RoundedCornerShape(radiusDp.dp)
    CornerStyle.CUT -> ChamferCornerShape(radiusDp)
}

/**
 * A cut corner that stays a chamfer at the top of the radius slider.
 *
 * `CutCornerShape(r)` cuts every corner by `r` along both edges, so `r` at half the shorter side
 * turns a square control into a diamond — 24 dp on the 48 dp handles does exactly that. Here the
 * chamfer removes about the area a rounded corner of the same radius removes (`c²/2 = r²(1 − π/4)`,
 * so `c ≈ 0.655 r`), and [chamferCutDp] caps it below half the shorter side whatever the size.
 */
internal data class ChamferCornerShape(val radiusDp: Int) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cut = chamferCutDp(radiusDp, size.minDimension, density.density)
        return CutCornerShape(cut).createOutline(size, layoutDirection, density)
    }
}

/** Fraction of the radius that removes the same corner area as a rounded corner. */
internal const val CHAMFER_RATIO = 0.655f

/**
 * The chamfer for [radiusDp] on a control whose shorter side is [minSidePx].
 *
 * Capped one pixel below half the shorter side so two cuts can never meet at an edge midpoint and
 * collapse the outline into a diamond.
 */
internal fun chamferCutDp(radiusDp: Int, minSidePx: Float, density: Float): Dp {
    val limitDp = if (density > 0f) (minSidePx / 2f - 1f) / density else 0f
    return (radiusDp * CHAMFER_RATIO).coerceAtMost(limitDp).coerceAtLeast(0f).dp
}

/**
 * The 1dp outline colour: the user's override when set, otherwise the theme's subtle outline variant.
 * Custom values are forced opaque so the border never disappears into the control background.
 */
internal fun cornerOutlineColor(customColor: Int?, themeColor: Color): Color = when {
    customColor == null -> themeColor
    else -> Color(customColor or 0xFF000000.toInt())
}
