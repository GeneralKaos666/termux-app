package com.termux.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.domain.settings.KeyboardPreferences

/**
 * State for the Compose keyboard settings screen. Every setter writes through immediately, because
 * the screen it replaces had no Apply button; the terminal picks the values up on its next resume.
 */
class KeyboardState(private val preferences: KeyboardPreferences) {

    var softKeyboardEnabled: Boolean by mutableStateOf(preferences.isSoftKeyboardEnabled())
        private set

    var softKeyboardOnlyIfNoHardware: Boolean by mutableStateOf(preferences.isSoftKeyboardEnabledOnlyIfNoHardware())
        private set

    var pageOnePreset: String by mutableStateOf(
        preferences.getExtraKeysPreset()?.takeIf { it in ExtraKeysPreset.PAGE1_VALUES }
            ?: ExtraKeysPreset.DEFAULT,
    )
        private set

    var pageTwoPreset: String by mutableStateOf(
        preferences.getExtraKeysPage2Preset()?.takeIf { it in ExtraKeysPreset.PAGE2_VALUES }
            ?: ExtraKeysPreset.PAGE2_DEFAULT,
    )
        private set

    /** Re-reads the stored values, for example after the key-layout gallery changed a preset. */
    fun refresh() {
        softKeyboardEnabled = preferences.isSoftKeyboardEnabled()
        softKeyboardOnlyIfNoHardware = preferences.isSoftKeyboardEnabledOnlyIfNoHardware()
        pageOnePreset = preferences.getExtraKeysPreset()?.takeIf { it in ExtraKeysPreset.PAGE1_VALUES }
            ?: ExtraKeysPreset.DEFAULT
        pageTwoPreset = preferences.getExtraKeysPage2Preset()?.takeIf { it in ExtraKeysPreset.PAGE2_VALUES }
            ?: ExtraKeysPreset.PAGE2_DEFAULT
    }

    fun updateSoftKeyboardEnabled(enabled: Boolean) {
        softKeyboardEnabled = enabled
        preferences.setSoftKeyboardEnabled(enabled)
    }

    fun updateSoftKeyboardOnlyIfNoHardware(enabled: Boolean) {
        softKeyboardOnlyIfNoHardware = enabled
        preferences.setSoftKeyboardEnabledOnlyIfNoHardware(enabled)
    }

    fun choosePageOnePreset(value: String) {
        if (value !in ExtraKeysPreset.PAGE1_VALUES) return
        pageOnePreset = value
        preferences.setExtraKeysPreset(value)
    }

    fun choosePageTwoPreset(value: String) {
        if (value !in ExtraKeysPreset.PAGE2_VALUES) return
        pageTwoPreset = value
        preferences.setExtraKeysPage2Preset(value)
    }
}
