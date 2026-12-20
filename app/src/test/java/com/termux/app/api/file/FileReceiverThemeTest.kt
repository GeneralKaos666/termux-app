package com.termux.app.api.file

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.os.Looper
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.data.customization.CustomizationStore
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.ui.theme.shellColors
import com.termux.shared.theme.TermuxCornerDrawable
import com.termux.shared.theme.TermuxThemeProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowDialog
import java.io.ByteArrayInputStream

/** The FileReceiver name dialog is painted with the chrome surface, not the fixed black theme. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FileReceiverThemeTest {

    private fun installRepository(chrome: ChromeThemeSettings, light: Boolean) {
        CustomizationProvider.repository = CustomizationRepository(
            store = object : CustomizationStore {
                override fun load(defaultMode: AppearanceMode) =
                    AppCustomization(chrome = chrome)
                override fun saveChrome(settings: ChromeThemeSettings) = Unit
                override fun saveLayout(settings: LayoutSettings) = Unit
                override fun saveStatusIndicator(settings: StatusIndicatorSettings) = Unit
            },
            defaultMode = if (light) AppearanceMode.LIGHT else AppearanceMode.DARK,
            readTerminalColors = { ColorSchemes.TOKYO_NIGHT.colors },
        )
    }

    @Before
    fun setUp() {
        installRepository(ChromeThemeSettings(), light = false)
    }

    @After
    fun tearDown() {
        CustomizationProvider.repository = null
        TermuxThemeProvider.setColors(null)
    }

    @Test
    fun `save file dialog uses the chrome surface`() {
        val controller = Robolectric.buildActivity(FileReceiverActivity::class.java).setup()
        val activity = controller.get()
        val expected = shellColors(activity).surface

        activity.promptNameAndSave(ByteArrayInputStream(ByteArray(1)), "a.txt")
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowDialog.getLatestDialog()
        assertEquals(
            expected,
            (dialog.window!!.decorView.background as TermuxCornerDrawable).fillColor,
        )
        assertNotEquals("the dialog must not fall back to the fixed black theme", Color.BLACK, expected)
    }

    @Test
    fun `light chrome keeps the input and buttons readable`() {
        installRepository(
            ChromeThemeSettings(mode = AppearanceMode.LIGHT, source = com.termux.app.domain.customization.ChromeThemeSource.FOLLOW_TERMINAL),
            light = true,
        )
        val activity = Robolectric.buildActivity(FileReceiverActivity::class.java).setup().get()
        val colors = shellColors(activity)
        assertTrue(
            "the test must exercise a light chrome scheme",
            androidx.core.graphics.ColorUtils.calculateLuminance(colors.background) > 0.5,
        )

        activity.promptNameAndSave(ByteArrayInputStream(ByteArray(1)), "a.txt")
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowDialog.getLatestDialog()
        val input = dialog.findFirst(EditText::class.java)!!
        val positive = dialog.findViewById<Button>(android.R.id.button1)!!

        assertEquals(colors.onSurface, input.currentTextColor)
        assertEquals(colors.primary, positive.currentTextColor)
    }

    private fun <T : View> android.app.Dialog.findFirst(type: Class<T>): T? {
        fun search(view: View): T? {
            if (type.isInstance(view)) return type.cast(view)
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    search(view.getChildAt(index))?.let { return it }
                }
            }
            return null
        }
        return search(window!!.decorView)
    }
}
