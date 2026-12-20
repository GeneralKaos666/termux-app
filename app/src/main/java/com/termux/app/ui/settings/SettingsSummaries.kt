package com.termux.app.ui.settings

import com.termux.R

/** Live summaries shown on the Settings hub for the Keyboard and Advanced rows. */
internal data class SettingsSummaries(
    val keyboard: String?,
    val advanced: String?,
)

/** The string resource for the Keyboard row's current summary. */
internal fun keyboardSummaryRes(
    softKeyboardEnabled: Boolean,
    onlyIfNoHardware: Boolean,
): Int = when {
    !softKeyboardEnabled -> R.string.settings_keyboard_summary_off
    onlyIfNoHardware -> R.string.settings_keyboard_summary_only_no_hardware
    else -> R.string.settings_keyboard_summary_on
}

/**
 * Resolves displayed summaries from already-read preference values. Null inputs mean the
 * preference source was unavailable, so the catalog's static summary stays visible.
 */
internal fun buildSettingsSummaries(
    softKeyboardEnabled: Boolean?,
    onlyIfNoHardware: Boolean?,
    logLevel: Int?,
    formatKeyboard: (Int) -> String,
    formatLogLevel: (Int) -> String,
    formatAdvanced: (String) -> String,
): SettingsSummaries {
    val keyboard = softKeyboardEnabled?.let { enabled ->
        formatKeyboard(keyboardSummaryRes(enabled, onlyIfNoHardware == true))
    }
    val advanced = logLevel?.let { level ->
        formatAdvanced(formatLogLevel(level))
    }
    return SettingsSummaries(keyboard = keyboard, advanced = advanced)
}
