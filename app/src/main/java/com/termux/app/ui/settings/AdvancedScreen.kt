package com.termux.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.termux.R
import com.termux.app.ui.ScreenScaffold

/** Test tags for the advanced settings screen. */
object AdvancedTags {
    const val BACK = "advanced_back"
    const val LOG_LEVEL = "advanced_log_level"
    const val KEY_LOGGING = "advanced_key_logging"
    const val PLUGIN_ERRORS = "advanced_plugin_errors"
    const val CRASH_REPORTS = "advanced_crash_reports"

    fun logLevelOption(value: Int) = "advanced_log_level_$value"
}

@Composable
internal fun AdvancedScreen(
    state: AdvancedState,
    onBack: () -> Unit,
    onHelp: (() -> Unit)? = null,
) {
    val logLevelLabel = rememberLogLevelLabel()

    ScreenScaffold(
        title = stringResource(R.string.termux_advanced_preferences_title),
        onBack = onBack,
        backTestTag = AdvancedTags.BACK,
        onHelp = onHelp,
    ) { bodyModifier ->
        SettingsScrollColumn(bodyModifier) {
            SettingsScreenIntro(stringResource(R.string.settings_advanced_intro))
            SettingsSectionHeader(R.string.termux_logging_header)

            SettingsGroup {
                LogLevelSetting(
                    value = state.logLevel,
                    label = logLevelLabel,
                    onChoose = state::chooseLogLevel,
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = R.string.termux_terminal_view_key_logging_enabled_title,
                    summary = if (state.terminalViewKeyLoggingEnabled)
                        R.string.termux_terminal_view_key_logging_enabled_on
                    else
                        R.string.termux_terminal_view_key_logging_enabled_off,
                    checked = state.terminalViewKeyLoggingEnabled,
                    tag = AdvancedTags.KEY_LOGGING,
                    onChange = state::updateTerminalViewKeyLoggingEnabled,
                )
            }

            SettingsSectionHeader(R.string.termux_notifications_header)

            SettingsGroup {
                SettingsSwitchRow(
                    title = R.string.termux_plugin_error_notifications_enabled_title,
                    summary = if (state.pluginErrorNotificationsEnabled)
                        R.string.termux_plugin_error_notifications_enabled_on
                    else
                        R.string.termux_plugin_error_notifications_enabled_off,
                    checked = state.pluginErrorNotificationsEnabled,
                    tag = AdvancedTags.PLUGIN_ERRORS,
                    onChange = state::updatePluginErrorNotificationsEnabled,
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = R.string.termux_crash_report_notifications_enabled_title,
                    summary = if (state.crashReportNotificationsEnabled)
                        R.string.termux_crash_report_notifications_enabled_on
                    else
                        R.string.termux_crash_report_notifications_enabled_off,
                    checked = state.crashReportNotificationsEnabled,
                    tag = AdvancedTags.CRASH_REPORTS,
                    onChange = state::updateCrashReportNotificationsEnabled,
                )
            }
        }
    }
}
