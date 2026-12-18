package com.termux.app.ui.settings

import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.domain.settings.KeyboardPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeKeyboardPreferences(
    var softEnabled: Boolean = false,
    var onlyIfNoHardware: Boolean = false,
    var extraKeysHandle: Boolean = true,
    var preset: String? = ExtraKeysPreset.DEFAULT,
    var preset2: String? = ExtraKeysPreset.PAGE2_DEFAULT,
) : KeyboardPreferences {
    override fun isSoftKeyboardEnabled(): Boolean = softEnabled
    override fun setSoftKeyboardEnabled(value: Boolean) { softEnabled = value }
    override fun isSoftKeyboardEnabledOnlyIfNoHardware(): Boolean = onlyIfNoHardware
    override fun setSoftKeyboardEnabledOnlyIfNoHardware(value: Boolean) { onlyIfNoHardware = value }
    override fun shouldShowExtraKeysHandle(): Boolean = extraKeysHandle
    override fun setShowExtraKeysHandle(value: Boolean) { extraKeysHandle = value }
    override fun getExtraKeysPreset(): String? = preset
    override fun setExtraKeysPreset(value: String?) { preset = value }
    override fun getExtraKeysPage2Preset(): String? = preset2
    override fun setExtraKeysPage2Preset(value: String?) { preset2 = value }
}

class KeyboardStateTest {

    @Test
    fun `initial values come from the preferences`() {
        val state = KeyboardState(
            FakeKeyboardPreferences(
                softEnabled = true,
                onlyIfNoHardware = true,
                extraKeysHandle = false,
                preset = "vim",
                preset2 = "function",
            ),
        )

        assertTrue(state.softKeyboardEnabled)
        assertTrue(state.softKeyboardOnlyIfNoHardware)
        assertFalse(state.showExtraKeysHandle)
        assertEquals("vim", state.pageOnePreset)
        assertEquals("function", state.pageTwoPreset)
    }

    @Test
    fun `an unknown stored preset falls back to default`() {
        val state = KeyboardState(FakeKeyboardPreferences(preset = "bogus", preset2 = "bogus"))

        assertEquals(ExtraKeysPreset.DEFAULT, state.pageOnePreset)
        assertEquals(ExtraKeysPreset.PAGE2_DEFAULT, state.pageTwoPreset)
    }

    @Test
    fun `every setter persists immediately`() {
        val preferences = FakeKeyboardPreferences()
        val state = KeyboardState(preferences)

        state.updateSoftKeyboardEnabled(true)
        state.updateSoftKeyboardOnlyIfNoHardware(true)
        state.updateShowExtraKeysHandle(false)
        state.choosePageOnePreset("emacs")
        state.choosePageTwoPreset("function")

        assertTrue(preferences.softEnabled)
        assertTrue(preferences.onlyIfNoHardware)
        assertFalse(preferences.extraKeysHandle)
        assertEquals("emacs", preferences.preset)
        assertEquals("function", preferences.preset2)
    }

    @Test
    fun `an unsupported preset value is ignored`() {
        val preferences = FakeKeyboardPreferences()
        val state = KeyboardState(preferences)

        state.choosePageOnePreset("bogus")
        state.choosePageTwoPreset("vim")

        assertEquals(ExtraKeysPreset.DEFAULT, state.pageOnePreset)
        assertEquals(ExtraKeysPreset.PAGE2_DEFAULT, state.pageTwoPreset)
        assertEquals(ExtraKeysPreset.DEFAULT, preferences.preset)
        assertFalse(preferences.softEnabled)
    }
}
