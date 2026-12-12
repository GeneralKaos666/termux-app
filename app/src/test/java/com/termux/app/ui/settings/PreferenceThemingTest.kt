package com.termux.app.ui.settings

import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.view.ContextThemeWrapper
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.termux.R
import com.termux.app.ui.theme.ShellColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** The XML settings rows must use the chosen chrome colours, not only the theme's day/night ones. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PreferenceThemingTest {

    private val colors = ShellColors(
        background = 0xFF1A1D23.toInt(),
        onBackground = 0xFFECEFF4.toInt(),
        surface = 0xFF22262E.toInt(),
        onSurface = 0xFFE5E9F0.toInt(),
        onSurfaceVariant = 0xFFB8C0CC.toInt(),
        primary = 0xFF88C0D0.toInt(),
        onPrimary = 0xFF101418.toInt(),
    )

    @Test
    fun `row title summary icon and ripple follow the chrome colours`() {
        val row = LinearLayout(RuntimeEnvironment.getApplication()).apply {
            addView(TextView(context).apply { id = android.R.id.title })
            addView(TextView(context).apply { id = android.R.id.summary })
            addView(ImageView(context).apply { id = android.R.id.icon })
        }
        val title = row.getChildAt(0) as TextView
        val summary = row.getChildAt(1) as TextView
        val icon = row.getChildAt(2) as ImageView

        PreferenceTheming.applyRow(row, colors)

        assertEquals(colors.onBackground, title.currentTextColor)
        assertEquals(colors.onSurfaceVariant, summary.currentTextColor)
        assertEquals(ColorStateList.valueOf(colors.primary), icon.imageTintList)
        assertTrue("row must keep a scheme-coloured press ripple", row.background is RippleDrawable)
    }

    @Test
    fun `dialog title and message follow the chrome colours`() {
        val context = ContextThemeWrapper(
            RuntimeEnvironment.getApplication(),
            R.style.Theme_TermuxSettingsActivity,
        )
        val dialog = AlertDialog.Builder(context)
            .setTitle("Title")
            .setMessage("Message")
            .create()
        dialog.show()

        PreferenceTheming.applyDialog(dialog, colors)

        assertEquals(
            colors.onSurface,
            dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!.currentTextColor,
        )
        assertEquals(
            colors.onSurfaceVariant,
            dialog.findViewById<TextView>(android.R.id.message)!!.currentTextColor,
        )
        dialog.dismiss()
    }
}
