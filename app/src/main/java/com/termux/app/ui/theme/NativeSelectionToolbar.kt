package com.termux.app.ui.theme

import android.content.Context
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.shared.theme.TermuxCornerDrawable
import com.termux.view.SelectionToolbarStyle

/**
 * Builds the terminal selection toolbar's look from the same Appearance corner setting the
 * Compose shell and native dialogs use. The toolbar background keeps its own readable surface and
 * text colours; a custom outline colour applies as a 1 dp inner stroke.
 */
fun buildSelectionToolbarStyle(
    context: Context,
    layout: LayoutSettings = shellLayout(),
    colors: ShellColors = shellColors(context),
): SelectionToolbarStyle {
    val density = context.resources.displayMetrics.density
    val background = TermuxCornerDrawable.create(
        colors.surfaceVariant,
        layout.cornerStyle == CornerStyle.CUT,
        layout.cornerRadiusDp,
        layout.outlineColor ?: 0,
        density,
    )
    return SelectionToolbarStyle(background = background, textColor = colors.onSurface)
}
