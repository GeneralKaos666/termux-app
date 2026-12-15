package com.termux.app.ui.theme

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.R
import com.termux.app.domain.customization.CornerStyle
import com.termux.shared.theme.TermuxCornerDrawable

/**
 * Paints a platform/AppCompat dialog with the chrome scheme.
 *
 * Dialogs use fixed theme colours (`Theme.TermuxDialog*`), so their text and surface are re-tinted
 * after creation. [flatBackground] is for framework `AlertDialog`s whose theme already uses a flat
 * background; AppCompat dialogs keep their rounded drawable and are tinted instead.
 */
object ShellDialogTheming {

    fun apply(dialog: Dialog, colors: ShellColors, flatBackground: Boolean = false) {
        val window = dialog.window ?: return
        val decor = window.decorView
        if (flatBackground) {
            val layout = shellLayout()
            val density = dialog.context.resources.displayMetrics.density
            // The decor carries the shaped surface; the window behind it must not paint a square
            // rectangle into the cut or rounded corners.
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            decor.background = TermuxCornerDrawable.create(
                colors.surface,
                layout.cornerStyle == CornerStyle.CUT,
                layout.cornerRadiusDp,
                layout.outlineColor ?: 0,
                density,
            )
            // AppCompat's dialog window background is a nine-patch with 24dp horizontal and 80dp
            // vertical transparent shadow insets. They become decor padding, so painting the decor
            // flat while keeping them leaves a short confirmation dialog inside a tall empty card.
            decor.setPadding(0, 0, 0, 0)
        } else {
            decor.background?.setTintList(ColorStateList.valueOf(colors.surface))
        }
        tint(decor, colors)
    }

    private fun tint(view: View, colors: ShellColors) {
        when (view) {
            is ImageView -> if (view.id == android.R.id.icon) {
                view.imageTintList = ColorStateList.valueOf(colors.primary)
            }
            is RadioButton -> view.buttonTintList = ColorStateList.valueOf(colors.primary)
            is CheckedTextView -> {
                view.setTextColor(colors.onSurface)
                view.checkMarkTintList = ColorStateList.valueOf(colors.primary)
            }
            is EditText -> {
                view.setTextColor(colors.onSurface)
                view.setHintTextColor(colors.onSurfaceVariant)
                view.backgroundTintList = ColorStateList.valueOf(colors.primary)
            }
            is TextView -> when (view.id) {
                R.id.alertTitle -> view.setTextColor(colors.onSurface)
                android.R.id.message -> view.setTextColor(colors.onSurfaceVariant)
                android.R.id.title -> view.setTextColor(colors.onSurface)
                android.R.id.text1 -> view.setTextColor(colors.onSurface)
                android.R.id.button1, android.R.id.button2, android.R.id.button3 ->
                    view.setTextColor(colors.primary)
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) tint(view.getChildAt(index), colors)
        }
    }
}
