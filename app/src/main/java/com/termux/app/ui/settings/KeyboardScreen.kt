package com.termux.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.ui.keys.QuickActionIcons

/** Test tags for the keyboard settings screen. */
object KeyboardTags {
    const val BACK = "keyboard_back"
    const val SOFT_KEYBOARD = "keyboard_soft_keyboard"
    const val SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE = "keyboard_soft_keyboard_only_if_no_hardware"
    const val PRESET_PAGE1 = "keyboard_preset_page1"
    const val PRESET_PAGE2 = "keyboard_preset_page2"
    const val KEY_LAYOUTS = "keyboard_key_layouts"

    fun presetChip(page: Int, value: String) = "keyboard_preset_$page${'_'}$value"
}

@Composable
internal fun KeyboardScreen(
    state: KeyboardState,
    onBack: () -> Unit,
    onOpenKeyLayouts: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag(KeyboardTags.BACK)) {
                Icon(
                    imageVector = QuickActionIcons.ArrowBack,
                    contentDescription = stringResource(R.string.settings_back),
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = stringResource(R.string.termux_keyboard_preferences_title),
                style = MaterialTheme.typography.titleLarge,
            )
        }

        SectionHeader(R.string.termux_keyboard_soft_keyboard_header)

        SwitchRow(
            title = R.string.termux_soft_keyboard_enabled_title,
            summary = if (state.softKeyboardEnabled) R.string.termux_soft_keyboard_enabled_on
            else R.string.termux_soft_keyboard_enabled_off,
            checked = state.softKeyboardEnabled,
            tag = KeyboardTags.SOFT_KEYBOARD,
            onChange = state::updateSoftKeyboardEnabled,
        )
        SwitchRow(
            title = R.string.termux_soft_keyboard_enabled_only_if_no_hardware_title,
            summary = if (state.softKeyboardOnlyIfNoHardware)
                R.string.termux_soft_keyboard_enabled_only_if_no_hardware_on
            else R.string.termux_soft_keyboard_enabled_only_if_no_hardware_off,
            checked = state.softKeyboardOnlyIfNoHardware,
            tag = KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE,
            onChange = state::updateSoftKeyboardOnlyIfNoHardware,
        )

        SectionHeader(R.string.termux_keyboard_extra_keys_header)

        PresetPicker(
            title = R.string.termux_terminal_view_extra_keys_preset_title,
            page = 1,
            values = ExtraKeysPreset.PAGE1_VALUES,
            selected = state.pageOnePreset,
            label = { it.entryLabel(page = 1) },
            onSelect = state::choosePageOnePreset,
            tag = KeyboardTags.PRESET_PAGE1,
        )
        PresetPicker(
            title = R.string.termux_terminal_view_extra_keys_page2_preset_title,
            page = 2,
            values = ExtraKeysPreset.PAGE2_VALUES,
            selected = state.pageTwoPreset,
            label = { it.entryLabel(page = 2) },
            onSelect = state::choosePageTwoPreset,
            tag = KeyboardTags.PRESET_PAGE2,
        )

        TextButton(
            onClick = onOpenKeyLayouts,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(KeyboardTags.KEY_LAYOUTS),
        ) {
            Text(stringResource(R.string.termux_keyboard_key_layouts_title))
        }
        Text(
            text = stringResource(R.string.termux_keyboard_key_layouts_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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

@Composable
private fun SectionHeader(title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SwitchRow(
    title: Int,
    summary: Int,
    checked: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title))
            Text(
                text = stringResource(summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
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

/** The label resource for a preset value on [page]. */
internal fun String.entryLabel(page: Int): Int = if (page == 1) {
    when (this) {
        ExtraKeysPreset.COMPACT -> R.string.termux_terminal_view_extra_keys_preset_entry_compact
        ExtraKeysPreset.VIM -> R.string.termux_terminal_view_extra_keys_preset_entry_vim
        ExtraKeysPreset.EMACS -> R.string.termux_terminal_view_extra_keys_preset_entry_emacs
        else -> R.string.termux_terminal_view_extra_keys_preset_entry_default
    }
} else {
    when (this) {
        ExtraKeysPreset.PAGE2_FUNCTION -> R.string.termux_terminal_view_extra_keys_page2_preset_entry_function
        else -> R.string.termux_terminal_view_extra_keys_page2_preset_entry_default
    }
}
