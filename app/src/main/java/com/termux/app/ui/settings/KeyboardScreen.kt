package com.termux.app.ui.settings

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.keys.extraKeysPresetLabelRes

/** Test tags for the keyboard settings screen. */
object KeyboardTags {
    const val BACK = "keyboard_back"
    const val SOFT_KEYBOARD = "keyboard_soft_keyboard"
    const val SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE = "keyboard_soft_keyboard_only_if_no_hardware"
    const val EXTRA_KEYS_HANDLE = "keyboard_extra_keys_handle"
    const val PRESET_PAGE1 = "keyboard_preset_page1"
    const val PRESET_PAGE2 = "keyboard_preset_page2"

    fun presetChip(page: Int, value: String) = "keyboard_preset_$page${'_'}$value"
}

@Composable
internal fun KeyboardScreen(
    state: KeyboardState,
    onBack: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.termux_keyboard_preferences_title),
        onBack = onBack,
        backTestTag = KeyboardTags.BACK,
    ) { bodyModifier ->
        SettingsScrollColumn(bodyModifier) {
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
                    summary = if (state.softKeyboardOnlyIfNoHardware)
                        R.string.termux_soft_keyboard_enabled_only_if_no_hardware_on
                    else R.string.termux_soft_keyboard_enabled_only_if_no_hardware_off,
                    checked = state.softKeyboardOnlyIfNoHardware,
                    tag = KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE,
                    onChange = state::updateSoftKeyboardOnlyIfNoHardware,
                )
            }

            SettingsSectionHeader(R.string.termux_keyboard_extra_keys_header)

            SettingsGroup {
                SettingsSwitchRow(
                    title = R.string.termux_extra_keys_handle_title,
                    summary = if (state.showExtraKeysHandle) {
                        R.string.termux_extra_keys_handle_on
                    } else {
                        R.string.termux_extra_keys_handle_off
                    },
                    checked = state.showExtraKeysHandle,
                    tag = KeyboardTags.EXTRA_KEYS_HANDLE,
                    onChange = state::updateShowExtraKeysHandle,
                )
                SettingsDivider()
                PresetPicker(
                    title = R.string.termux_terminal_view_extra_keys_preset_title,
                    page = 1,
                    values = ExtraKeysPreset.PAGE1_VALUES,
                    selected = state.pageOnePreset,
                    label = { extraKeysPresetLabelRes(it, page = 1) },
                    onSelect = state::choosePageOnePreset,
                    tag = KeyboardTags.PRESET_PAGE1,
                )
                SettingsDivider()
                PresetPicker(
                    title = R.string.termux_terminal_view_extra_keys_page2_preset_title,
                    page = 2,
                    values = ExtraKeysPreset.PAGE2_VALUES,
                    selected = state.pageTwoPreset,
                    label = { extraKeysPresetLabelRes(it, page = 2) },
                    onSelect = state::choosePageTwoPreset,
                    tag = KeyboardTags.PRESET_PAGE2,
                )
            }

            Text(
                text = stringResource(R.string.termux_terminal_view_extra_keys_preset_note_title),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                text = stringResource(R.string.termux_terminal_view_extra_keys_preset_note_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetPicker(
    title: Int,
    page: Int,
    values: List<String>,
    selected: String,
    label: (String) -> Int,
    onSelect: (String) -> Unit,
    tag: String,
) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
    FlowRow(modifier = Modifier.testTag(tag)) {
        values.forEach { value ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(stringResource(label(value))) },
                modifier = Modifier
                    .padding(end = 8.dp)
                    .testTag(KeyboardTags.presetChip(page, value)),
            )
        }
    }
}
