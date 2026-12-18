package com.termux.app.domain.settings

import com.termux.app.domain.keys.KeySetPresets

/** The extra-keys preset values; shared with the terminal's key-grid loading. */
object ExtraKeysPreset {
    /** Page-one ids, derived so a preset added to the grid automatically appears in settings. */
    val PAGE1_VALUES: List<String> = KeySetPresets.ALL.map { it.id }

    /** Page-two ids. A unit test keeps this list equal to the page-two grid's presets. */
    val PAGE2_VALUES: List<String> = listOf(PAGE2_DEFAULT, PAGE2_FUNCTION)

    const val DEFAULT = KeySetPresets.PRESET_DEFAULT
    const val COMPACT = KeySetPresets.PRESET_COMPACT
    const val VIM = KeySetPresets.PRESET_VIM
    const val EMACS = KeySetPresets.PRESET_EMACS

    const val PAGE2_DEFAULT = "default"
    const val PAGE2_FUNCTION = "function"
}

/**
 * Keyboard values owned by the Compose keyboard screen. The keys behind them are unchanged from the
 * retired XML Keyboard screen.
 */
interface KeyboardPreferences {
    fun isSoftKeyboardEnabled(): Boolean
    fun setSoftKeyboardEnabled(value: Boolean)
    fun isSoftKeyboardEnabledOnlyIfNoHardware(): Boolean
    fun setSoftKeyboardEnabledOnlyIfNoHardware(value: Boolean)
    fun shouldShowExtraKeysHandle(): Boolean
    fun setShowExtraKeysHandle(value: Boolean)
    fun getExtraKeysPreset(): String?
    fun setExtraKeysPreset(value: String?)
    fun getExtraKeysPage2Preset(): String?
    fun setExtraKeysPage2Preset(value: String?)
}
