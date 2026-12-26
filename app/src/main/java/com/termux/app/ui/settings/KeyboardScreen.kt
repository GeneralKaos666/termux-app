package com.termux.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.termux.R
import com.termux.app.ui.ScreenScaffold

/** Test tags for the keyboard settings screen. */
object KeyboardTags {
    const val BACK = "keyboard_back"
    const val SOFT_KEYBOARD = "keyboard_soft_keyboard"
    const val SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE = "keyboard_soft_keyboard_only_if_no_hardware"
}

@Composable
internal fun KeyboardScreen(
    state: KeyboardState,
    onBack: () -> Unit,
    onHelp: (() -> Unit)? = null,
) {
    ScreenScaffold(
        title = stringResource(R.string.termux_keyboard_preferences_title),
        onBack = onBack,
        backTestTag = KeyboardTags.BACK,
        onHelp = onHelp,
    ) { bodyModifier ->
        SettingsScrollColumn(bodyModifier) {
            SettingsScreenIntro(stringResource(R.string.settings_keyboard_intro))
            SettingsSectionHeader(R.string.termux_keyboard_soft_keyboard_header)

            SettingsGroup {
                SettingsSwitchRow(
                    title = R.string.termux_soft_keyboard_enabled_title,
                    summary = if (state.softKeyboardEnabled) R.string.termux_soft_keyboard_enabled_on
                    else R.string.termux_soft_keyboard_enabled_off,
                    checked = state.softKeyboardEnabled,
                    tag = KeyboardTags.SOFT_KEYBOARD,
                    onChange = state::updateSoftKeyboardEnabled,
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = R.string.termux_soft_keyboard_enabled_only_if_no_hardware_title,
                    summary = when {
                        !state.softKeyboardEnabled ->
                            R.string.termux_soft_keyboard_enabled_only_if_no_hardware_unavailable
                        state.softKeyboardOnlyIfNoHardware ->
                            R.string.termux_soft_keyboard_enabled_only_if_no_hardware_on
                        else -> R.string.termux_soft_keyboard_enabled_only_if_no_hardware_off
                    },
                    checked = state.softKeyboardOnlyIfNoHardware,
                    tag = KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE,
                    enabled = state.softKeyboardEnabled,
                    onChange = { state.updateSoftKeyboardOnlyIfNoHardware(it) },
                )
            }
        }
    }
}
