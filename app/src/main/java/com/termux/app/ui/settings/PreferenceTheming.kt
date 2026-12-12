package com.termux.app.ui.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.termux.app.ui.theme.ShellColors
import com.termux.app.ui.theme.ShellDialogTheming

/**
 * Paints the XML preference stack with the Compose shell colours.
 *
 * `PreferenceFragmentCompat` inflates rows with the activity theme, which only follows day/night.
 * Rows are therefore re-tinted after binding so their title, summary, icon and ripple follow the
 * chrome scheme chosen in Appearance.
 */
internal object PreferenceTheming {

    private const val RIPPLE_ALPHA_PERCENT = 20

    /** Re-tints every attached row; call after a scheme change and after first layout. */
    fun applyList(list: RecyclerView, colors: ShellColors) {
        for (index in 0 until list.childCount) {
            applyRow(list.getChildAt(index), colors)
        }
    }

    /** Applies the scheme to one preference row. Safe to call again after re-binding. */
    fun applyRow(row: View, colors: ShellColors) {
        row.background = RippleDrawable(
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(colors.primary, rippleAlpha())),
            ColorDrawable(Color.TRANSPARENT),
            ColorDrawable(Color.WHITE),
        )
        tintTree(row, colors)
    }

    /** Applies the scheme to the settings search field and its icons. */
    fun applySearchView(view: SearchView, colors: ShellColors) {
        val icons = intArrayOf(
            androidx.appcompat.R.id.search_mag_icon,
            androidx.appcompat.R.id.search_close_btn,
            androidx.appcompat.R.id.search_go_btn,
            androidx.appcompat.R.id.search_voice_btn,
        )
        for (id in icons) {
            view.findViewById<ImageView>(id)?.imageTintList = ColorStateList.valueOf(colors.onBackground)
        }
        view.findViewById<TextView>(androidx.appcompat.R.id.search_src_text)?.apply {
            setTextColor(colors.onBackground)
            setHintTextColor(colors.onSurfaceVariant)
        }
    }

    /** Applies the scheme to a list-preference dialog after it was created. */
    fun applyDialog(dialog: Dialog, colors: ShellColors) =
        ShellDialogTheming.apply(dialog, colors)

    private fun tintTree(view: View, colors: ShellColors) {
        when (view) {
            is TextView -> when (view.id) {
                android.R.id.title -> view.setTextColor(colors.onBackground)
                android.R.id.summary -> view.setTextColor(colors.onSurfaceVariant)
            }
            is ImageView -> if (view.id == android.R.id.icon) {
                view.imageTintList = ColorStateList.valueOf(colors.primary)
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) tintTree(view.getChildAt(index), colors)
        }
    }

    private fun rippleAlpha(): Int = RIPPLE_ALPHA_PERCENT * 255 / 100
}
