package com.termux.app.ui.theme

import android.graphics.drawable.Drawable
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.shared.theme.TermuxCornerDrawable

internal val LayoutSettings.isCutCorner: Boolean
    get() = cornerStyle == CornerStyle.CUT

internal val LayoutSettings.cornerOutlineArgb: Int
    get() = outlineColor ?: 0

internal fun LayoutSettings.cornerDrawable(color: Int, density: Float): Drawable =
    TermuxCornerDrawable.create(
        color,
        isCutCorner,
        cornerRadiusDp,
        cornerOutlineArgb,
        density,
    )
