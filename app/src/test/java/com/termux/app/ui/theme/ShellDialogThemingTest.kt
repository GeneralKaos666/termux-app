package com.termux.app.ui.theme

import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.termux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * A flattened Material dialog must hug its content. The AppCompat window background pads the decor
 * by its shadow insets (24dp sides, 80dp top and bottom), which used to survive the flat repaint and
 * inflated a one-line confirmation into a mostly empty card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
class ShellDialogThemingTest {

    @Test
    fun `flat dialog clears the window background shadow padding`() {
        val base = ApplicationProvider.getApplicationContext<android.content.Context>()
        val context = ContextThemeWrapper(base, R.style.Theme_TermuxActivity_DayNight_NoActionBar)
        val dialog = MaterialAlertDialogBuilder(context)
            .setIcon(android.R.drawable.ic_dialog_alert)
            .setMessage(R.string.title_confirm_close_session)
            .setPositiveButton(android.R.string.yes, null)
            .setNegativeButton(android.R.string.no, null)
            .create()
        dialog.show()

        ShellDialogTheming.apply(dialog, shellColors(context), flatBackground = true)

        val decor = dialog.window!!.decorView
        assertEquals(0, decor.paddingTop)
        assertEquals(0, decor.paddingBottom)
        assertEquals(0, decor.paddingLeft)
        assertEquals(0, decor.paddingRight)

        val density = base.resources.displayMetrics.density
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(
                (base.resources.displayMetrics.widthPixels * 0.95).toInt(),
                View.MeasureSpec.EXACTLY,
            ),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val heightDp = decor.measuredHeight / density
        assertTrue("flat confirm dialog measured ${heightDp}dp tall", heightDp < 160f)
        assertTrue((decor.findViewById<TextView>(android.R.id.message)?.text?.isNotEmpty()) == true)
        dialog.dismiss()
    }
}
