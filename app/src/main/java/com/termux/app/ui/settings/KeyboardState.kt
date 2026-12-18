package com.termux.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    fun updateSoftKeyboardEnabled(enabled: Boolean) {
        softKeyboardEnabled = enabled
        preferences.setSoftKeyboardEnabled(enabled)
    }

    fun updateSoftKeyboardOnlyIfNoHardware(enabled: Boolean) {
        softKeyboardOnlyIfNoHardware = enabled
        preferences.setSoftKeyboardEnabledOnlyIfNoHardware(enabled)
    }
}
