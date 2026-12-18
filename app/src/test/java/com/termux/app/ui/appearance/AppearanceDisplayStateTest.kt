package com.termux.app.ui.appearance

import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeDisplayPreferences : DisplayPreferences {
    var modeValue = "image"
    var imagePathValue: String? = "/tmp/bg.jpg"
    var dimValue = 70
    var blurValue = 10
    var opacityValue = 80
    var marginValue = true
    var imageValue = true
    var linkActionSheetValue = false
    var transparencyValue = 20
    override fun getMode() = modeValue
    override fun setMode(value: String) { modeValue = value }
    override fun getImagePath() = imagePathValue
    override fun setImagePath(value: String?) { imagePathValue = value }
    override fun getDim() = dimValue
    override fun setDim(value: Int) { dimValue = value }
    override fun getBlur() = blurValue
    override fun setBlur(value: Int) { blurValue = value }
    override fun getOpacity() = opacityValue
    override fun setOpacity(value: Int) { opacityValue = value }
    override fun isMarginEnabled() = marginValue
    override fun setMarginEnabled(value: Boolean) { marginValue = value }
    override fun isLinkActionSheetEnabled() = linkActionSheetValue
    override fun setLinkActionSheetEnabled(value: Boolean) { linkActionSheetValue = value }
    override fun getInterfaceTransparency() = transparencyValue
    override fun setInterfaceTransparency(value: Int) { transparencyValue = value }
    override fun imageExists(path: String) = imageValue
}

class AppearanceDisplayStateTest {

    private val appearance = TerminalAppearance(
        colors = TerminalColorSet(
            foreground = 0xffffffff.toInt(),
            background = 0xff000000.toInt(),
            cursor = 0xffffffff.toInt(),
            ansi = List(256) { it },
        ),
        fontPath = null,
        fontSize = 14,
        cursorStyle = null,
        cursorBlinkRate = null,
        ligatures = true,
    )

    private fun snapshot(display: com.termux.app.domain.appearance.DisplaySettings): AppearanceSnapshot =
        AppearanceSnapshot(appearance, display, ChromeThemeSettings(), LayoutSettings(), ComponentCustomization())

    @Test
    fun `display values load from the preferences`() {
        val display = readDisplaySettings(FakeDisplayPreferences())

        assertEquals("image", display.mode)
        assertEquals(70, display.dim)
        assertEquals(10, display.blur)
        assertEquals(80, display.opacity)
        assertTrue(display.marginEnabled)
        assertTrue(display.imagePresent)
        assertFalse(display.linkActionSheet)
        assertEquals(20, display.interfaceTransparency)
        assertEquals("/tmp/bg.jpg", display.imagePath)
    }

    @Test
    fun `image presence is corrected after the off-main-thread check`() {
        val state = AppearanceState(snapshot(readDisplaySettings(FakeDisplayPreferences())))

        assertTrue("a stored path is assumed present until checked", state.display.imagePresent)

        state.setImagePresent(false)

        assertFalse(state.display.imagePresent)
        assertFalse(state.isDirty)
    }

    @Test
    fun `display edits stay staged and do not write preferences`() {
        val preferences = FakeDisplayPreferences()
        val state = AppearanceState(snapshot(readDisplaySettings(preferences)))

        state.display = state.display.copy(
            mode = "solid",
            imagePresent = false,
            dim = 40,
            blur = 5,
            opacity = 90,
            marginEnabled = false,
            linkActionSheet = true,
            interfaceTransparency = 50,
        )

        assertEquals("image", preferences.modeValue)
        assertEquals(70, preferences.dimValue)
        assertEquals("solid", state.display.mode)
        assertEquals(40, state.display.dim)
        assertTrue(state.isDirty)
    }
}
