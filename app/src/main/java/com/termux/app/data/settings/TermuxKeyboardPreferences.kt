package com.termux.app.data.settings

import com.termux.app.domain.settings.KeyboardPreferences
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences

/** [KeyboardPreferences] backed by the app preferences; the keys match the retired XML screen. */
class TermuxKeyboardPreferences(
    private val preferences: TermuxAppSharedPreferences,
) : KeyboardPreferences {
    override fun isSoftKeyboardEnabled(): Boolean = preferences.isSoftKeyboardEnabled()
    override fun setSoftKeyboardEnabled(value: Boolean) = preferences.setSoftKeyboardEnabled(value)
    override fun isSoftKeyboardEnabledOnlyIfNoHardware(): Boolean =
        preferences.isSoftKeyboardEnabledOnlyIfNoHardware()
    override fun setSoftKeyboardEnabledOnlyIfNoHardware(value: Boolean) =
        preferences.setSoftKeyboardEnabledOnlyIfNoHardware(value)
    override fun shouldShowExtraKeysHandle(): Boolean = preferences.shouldShowExtraKeysHandle()
    override fun setShowExtraKeysHandle(value: Boolean) = preferences.setShowExtraKeysHandle(value)
    override fun getExtraKeysPreset(): String? = preferences.getExtraKeysPreset()
    override fun setExtraKeysPreset(value: String?) = preferences.setExtraKeysPreset(value)
    override fun getExtraKeysPage2Preset(): String? = preferences.getExtraKeysPage2Preset()
    override fun setExtraKeysPage2Preset(value: String?) = preferences.setExtraKeysPage2Preset(value)
}
