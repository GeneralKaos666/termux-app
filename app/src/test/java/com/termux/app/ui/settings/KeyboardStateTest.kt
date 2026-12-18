package com.termux.app.ui.settings

import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.domain.settings.KeyboardPreferences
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
    fun `initial soft keyboard values come from preferences`() {
        val state = KeyboardState(FakeKeyboardPreferences(softEnabled = true, onlyIfNoHardware = true))

        assertTrue(state.softKeyboardEnabled)
        assertTrue(state.softKeyboardOnlyIfNoHardware)
    }

    @Test
    fun `every setter persists immediately and stored extra-keys values stay untouched`() {
        val preferences = FakeKeyboardPreferences(
            extraKeysHandle = false,
            preset = "vim",
            preset2 = "function",
        )
        val state = KeyboardState(preferences)

        state.updateSoftKeyboardEnabled(true)
        state.updateSoftKeyboardOnlyIfNoHardware(true)

        assertTrue(preferences.softEnabled)
        assertTrue(preferences.onlyIfNoHardware)
        assertFalse(preferences.extraKeysHandle)
        assertTrue(preferences.preset == "vim")
        assertTrue(preferences.preset2 == "function")
    }
}
