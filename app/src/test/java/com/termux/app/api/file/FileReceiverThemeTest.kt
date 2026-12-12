package com.termux.app.api.file

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.data.customization.CustomizationStore
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.ui.theme.shellColors
import com.termux.shared.theme.TermuxThemeProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Before
    fun setUp() {
        CustomizationProvider.repository = CustomizationRepository(
            store = object : CustomizationStore {
                override fun load(defaultMode: AppearanceMode) = AppCustomization()
                override fun saveChrome(settings: ChromeThemeSettings) = Unit
                override fun saveLayout(settings: LayoutSettings) = Unit
            },
            defaultMode = AppearanceMode.DARK,
            readTerminalColors = { ColorSchemes.TOKYO_NIGHT.colors },
        )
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
            (dialog.window!!.decorView.background as ColorDrawable).color,
        )
        assertNotEquals("the dialog must not fall back to the fixed black theme", Color.BLACK, expected)
    }
}
