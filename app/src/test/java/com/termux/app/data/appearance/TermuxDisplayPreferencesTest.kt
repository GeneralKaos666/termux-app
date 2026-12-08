package com.termux.app.data.appearance

import com.termux.app.data.ui.AndroidUiPreferences
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode
import java.io.File

/** The Compose bridge still writes the persisted display keys the XML screen owned. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxDisplayPreferencesTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private fun preferences(): TermuxDisplayPreferences {
        val shared = TermuxAppSharedPreferences.build(context, true)!!
        return TermuxDisplayPreferences(shared, AndroidUiPreferences(context))
    }

    @Test
    fun `display values round-trip through the app preferences`() {
        val display = preferences()
        val image = File(context.filesDir, "terminal_background.jpg").apply { writeText("x") }

        display.setMode("image")
        display.setImagePath(image.absolutePath)
        display.setDim(42)
        display.setBlur(12)
        display.setOpacity(40)
        display.setMarginEnabled(true)
        display.setLinkActionSheetEnabled(false)
        display.setInterfaceTransparency(55)

        val reloaded = preferences()
        assertEquals("image", reloaded.getMode())
        assertEquals(image.absolutePath, reloaded.getImagePath())
        assertTrue(reloaded.imageExists(image.absolutePath))
        assertEquals(42, reloaded.getDim())
        assertEquals(12, reloaded.getBlur())
        assertEquals(40, reloaded.getOpacity())
        assertTrue(reloaded.isMarginEnabled())
        assertFalse(reloaded.isLinkActionSheetEnabled())
        assertEquals(55, reloaded.getInterfaceTransparency())
    }

    @Test
    fun `removing the image clears the path`() {
        val display = preferences()
        display.setImagePath("/tmp/background.jpg")

        display.setImagePath(null)

        assertEquals(null, preferences().getImagePath())
    }
}
