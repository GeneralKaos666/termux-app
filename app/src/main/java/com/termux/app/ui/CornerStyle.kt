package com.termux.app.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle

/**
 * The outline every customizable corner control shares: the floating handles, the sessions-bar
 * buttons and the session tabs. A radius of 0 is a rectangle; 24dp is fully round on a 48dp control.
 */
internal fun cornerShape(style: CornerStyle, radiusDp: Int): Shape = when (style) {
    CornerStyle.ROUNDED -> RoundedCornerShape(radiusDp.dp)
    CornerStyle.CUT -> CutCornerShape(radiusDp.dp)
}

/**
 * The 1dp outline colour: the user's override when set, otherwise the theme's subtle outline variant.
 * Custom values are forced opaque so the border never disappears into the control background.
 */
internal fun cornerOutlineColor(customColor: Int?, themeColor: Color): Color = when {
    customColor == null -> themeColor
    else -> Color(customColor or 0xFF000000.toInt())
}
