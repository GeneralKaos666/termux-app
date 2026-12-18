package com.termux.app.ui.keys

import com.termux.R
import com.termux.app.domain.settings.ExtraKeysPreset

/** The label resource for an extra-keys preset id on [page]. */
internal fun extraKeysPresetLabelRes(presetId: String, page: Int = 1): Int = if (page == 1) {
    when (presetId) {
        ExtraKeysPreset.COMPACT -> R.string.termux_terminal_view_extra_keys_preset_entry_compact
        ExtraKeysPreset.VIM -> R.string.termux_terminal_view_extra_keys_preset_entry_vim
        ExtraKeysPreset.EMACS -> R.string.termux_terminal_view_extra_keys_preset_entry_emacs
        else -> R.string.termux_terminal_view_extra_keys_preset_entry_default
    }
} else {
    when (presetId) {
        ExtraKeysPreset.PAGE2_FUNCTION ->
            R.string.termux_terminal_view_extra_keys_page2_preset_entry_function
        else -> R.string.termux_terminal_view_extra_keys_page2_preset_entry_default
    }
}
