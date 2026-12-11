package com.termux.app.settings

import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.domain.keys.ExtraKeysPage2Presets
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The keyboard screen moved from XML to Compose; its stored values must not have moved with it.
 * These are the same frozen keys the retired `termux_keyboard_preferences.xml` declared.
 */
class KeyboardPreferenceKeysTest {

    @Test
    fun `page one preset values are the stored constants`() {
        assertEquals(TERMUX_APP.DEFAULT_IVALUE_EXTRA_KEYS_PRESET, ExtraKeysPreset.DEFAULT)
        assertEquals(TERMUX_APP.KEY_EXTRA_KEYS_PRESET, "extra_keys_preset")
        assertEquals(listOf("default", "compact", "vim", "emacs"), ExtraKeysPreset.PAGE1_VALUES)
    }

    @Test
    fun `page two preset values match the page two grid`() {
        assertEquals(
            ExtraKeysPage2Presets.ALL.map { it.id },
            ExtraKeysPreset.PAGE2_VALUES,
        )
        assertEquals(TERMUX_APP.KEY_EXTRA_KEYS_PAGE2_PRESET, "extra_keys_page2_preset")
    }

    @Test
    fun `the soft keyboard keys keep their names`() {
        assertEquals(TERMUX_APP.KEY_SOFT_KEYBOARD_ENABLED, "soft_keyboard_enabled")
        assertEquals(
            TERMUX_APP.KEY_SOFT_KEYBOARD_ENABLED_ONLY_IF_NO_HARDWARE,
            "soft_keyboard_enabled_only_if_no_hardware",
        )
    }
}
