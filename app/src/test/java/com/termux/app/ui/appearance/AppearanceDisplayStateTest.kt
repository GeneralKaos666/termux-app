package com.termux.app.ui.appearance

import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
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

    @Test
    fun `display values load from the preferences`() {
        val state = AppearanceState(appearance, FakeDisplayPreferences())

        assertEquals("image", state.display.mode)
        assertEquals(70, state.display.dim)
        assertEquals(10, state.display.blur)
        assertEquals(80, state.display.opacity)
        assertTrue(state.display.marginEnabled)
        assertTrue(state.display.imagePresent)
        assertFalse(state.display.linkActionSheet)
        assertEquals(20, state.display.interfaceTransparency)
    }

    @Test
    fun `image presence is corrected after the off-main-thread check`() {
        val preferences = FakeDisplayPreferences().apply { imageValue = false }
        val state = AppearanceState(appearance, preferences)

        assertTrue("a stored path is assumed present until checked", state.display.imagePresent)

        state.setImagePresent(false)

        assertFalse(state.display.imagePresent)
    }

    @Test
    fun `updateDisplay writes every value back`() {
        val preferences = FakeDisplayPreferences()
        val state = AppearanceState(appearance, preferences)

        state.updateDisplay(
            DisplaySettings(
                mode = "solid", imagePresent = false, dim = 40, blur = 5, opacity = 90,
                marginEnabled = false, linkActionSheet = true, interfaceTransparency = 50,
            ),
        )

        assertEquals("solid", preferences.modeValue)
        assertEquals(40, preferences.dimValue)
        assertEquals(5, preferences.blurValue)
        assertEquals(90, preferences.opacityValue)
        assertFalse(preferences.marginValue)
        assertTrue(preferences.linkActionSheetValue)
        assertEquals(50, preferences.transparencyValue)
        assertEquals("solid", state.display.mode)
    }
}
