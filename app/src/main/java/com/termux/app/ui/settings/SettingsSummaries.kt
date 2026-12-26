package com.termux.app.ui.settings

import com.termux.R

/** Live summaries shown on the Settings hub for the Keyboard, Advanced and Floating rows. */
internal data class SettingsSummaries(
    val keyboard: String?,
    val advanced: String?,
    val floatSummary: String? = null,
    val floatAction: String? = null,
)

/** The displayed state of the floating terminal row. */
internal enum class FloatDisplayState { HIDDEN, RUNNING, BUBBLE, OPEN }

internal fun floatDisplayState(
    windowShown: Boolean,
    bubbleVisible: Boolean,
    sessionRunning: Boolean,
): FloatDisplayState = when {
    windowShown -> FloatDisplayState.OPEN
    bubbleVisible -> FloatDisplayState.BUBBLE
    sessionRunning -> FloatDisplayState.RUNNING
    else -> FloatDisplayState.HIDDEN
}

internal fun floatSummaryRes(state: FloatDisplayState): Int = when (state) {
    FloatDisplayState.HIDDEN -> R.string.settings_float_summary_off
    FloatDisplayState.RUNNING -> R.string.settings_float_summary_running
    FloatDisplayState.OPEN -> R.string.settings_float_summary_open
    FloatDisplayState.BUBBLE -> R.string.settings_float_summary_bubble
}

internal fun floatActionRes(state: FloatDisplayState): Int = when (state) {
    FloatDisplayState.HIDDEN -> R.string.settings_float_action_show
    FloatDisplayState.RUNNING -> R.string.settings_float_action_show
    FloatDisplayState.OPEN -> R.string.settings_float_action_hide
    FloatDisplayState.BUBBLE -> R.string.settings_float_action_expand
}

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
