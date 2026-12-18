package com.termux.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.termux.R
import com.termux.app.domain.settings.PluginKind
import com.termux.app.ui.ScreenScaffold

/** Test tags for the companion app settings screen. */
object PluginSettingsTags {
    const val BACK = "plugin_settings_back"
    const val LOG_LEVEL = "plugin_settings_log_level"

    fun option(value: Int) = "plugin_settings_log_level_$value"
}

/** One companion app's settings, currently its logging level. */
@Composable
internal fun PluginSettingsScreen(state: PluginSettingsState, onBack: () -> Unit) {
    ScreenScaffold(
        title = stringResource(titleRes(state.kind)),
        onBack = onBack,
        backTestTag = PluginSettingsTags.BACK,
    ) { bodyModifier ->
        SettingsScrollColumn(bodyModifier) {
            SettingsSectionHeader(R.string.termux_logging_header)

            SettingsGroup {
                LogLevelSetting(
                    value = state.logLevel,
                    label = rememberLogLevelLabel(),
                    onChoose = state::chooseLogLevel,
                    enabled = state.enabled,
                    rowTestTag = PluginSettingsTags.LOG_LEVEL,
                    optionTestTag = PluginSettingsTags::option,
                )
            }
        }
    }
}

private fun titleRes(kind: PluginKind): Int = when (kind) {
    PluginKind.API -> R.string.termux_api_preferences_title
    PluginKind.TASKER -> R.string.termux_tasker_preferences_title
    PluginKind.WIDGET -> R.string.termux_widget_preferences_title
}
