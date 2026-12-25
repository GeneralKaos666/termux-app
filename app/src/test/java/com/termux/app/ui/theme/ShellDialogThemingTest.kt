package com.termux.app.ui.theme

import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.termux.R
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.data.customization.CustomizationStore
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.shared.theme.TermuxCornerDrawable
import org.junit.After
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
            .setPositiveButton(R.string.appearance_action_confirm, null)
            .setNegativeButton(R.string.dialog_cancel, null)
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

    @Test
    fun `flat dialog follows the corner style radius and custom outline`() {
        val base = ApplicationProvider.getApplicationContext<android.content.Context>()
        val density = base.resources.displayMetrics.density
        val store = object : CustomizationStore {
            override fun load(defaultMode: AppearanceMode) = AppCustomization(
                layout = LayoutSettings(
                    cornerStyle = CornerStyle.CUT,
                    cornerRadiusDp = 8,
                    outlineColor = 0xFFB56CFF.toInt(),
                ),
            )
            override fun saveChrome(settings: ChromeThemeSettings) = Unit
            override fun saveLayout(settings: LayoutSettings) = Unit
            override fun saveStatusIndicator(settings: StatusIndicatorSettings) = Unit
        }
        CustomizationProvider.repository = CustomizationRepository(
            store = store,
            defaultMode = AppearanceMode.DARK,
            readTerminalColors = { ColorSchemes.TERMUX_DEFAULT.colors },
        )
        try {
            val context = ContextThemeWrapper(base, R.style.Theme_TermuxActivity_DayNight_NoActionBar)
            val dialog = MaterialAlertDialogBuilder(context)
                .setMessage(R.string.title_confirm_close_session)
                .setPositiveButton(R.string.appearance_action_confirm, null)
                .create()
            dialog.show()

            ShellDialogTheming.apply(dialog, shellColors(context), flatBackground = true)

            val background = dialog.window!!.decorView.background as TermuxCornerDrawable
            assertTrue(background.isCornerCut)
            assertEquals(8f * density, background.cornerRadiusPx, 0.01f)
            assertEquals(0xFFB56CFF.toInt(), background.outlineColor)
            dialog.dismiss()
        } finally {
            CustomizationProvider.repository = null
        }
    }

    @After
    fun clearCustomization() {
        CustomizationProvider.repository = null
    }
}
