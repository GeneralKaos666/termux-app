package com.termux.app.domain.settings

/** The extra-keys preset values; shared with the terminal's key-grid loading. */
object ExtraKeysPreset {
    const val DEFAULT = "default"
    const val COMPACT = "compact"
    const val VIM = "vim"
    const val EMACS = "emacs"

    const val PAGE2_DEFAULT = "default"
    const val PAGE2_FUNCTION = "function"

    val PAGE1_VALUES = listOf(DEFAULT, COMPACT, VIM, EMACS)
    val PAGE2_VALUES = listOf(PAGE2_DEFAULT, PAGE2_FUNCTION)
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
    fun getExtraKeysPreset(): String?
    fun setExtraKeysPreset(value: String?)
    fun getExtraKeysPage2Preset(): String?
    fun setExtraKeysPage2Preset(value: String?)
}
