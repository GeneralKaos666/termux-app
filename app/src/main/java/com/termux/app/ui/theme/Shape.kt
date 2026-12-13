package com.termux.app.ui.theme

import androidx.compose.material3.Shapes
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.ui.cornerShape

/**
 * The Material shape scale, driven by the Appearance corner setting.
 *
 * Every role receives the same shape: the slider states a radius, and Compose clamps it to half a
 * control's shorter side, so chips and buttons become pills instead of breaking. Circles are not
 * corners and stay `CircleShape` at their own call sites.
 */
internal fun termuxShapes(style: CornerStyle, radiusDp: Int): Shapes {
    val shape = cornerShape(style, radiusDp)
    return Shapes(
        extraSmall = shape,
        small = shape,
        medium = shape,
        large = shape,
        extraLarge = shape,
    )
}
