package com.termux.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.settings.PluginKind
import com.termux.app.ui.ScreenScaffold
import com.termux.shared.logger.Logger

/** Test tags for the companion app settings screen. */
object PluginSettingsTags {
    const val BACK = "plugin_settings_back"
    const val LOG_LEVEL = "plugin_settings_log_level"

    fun option(value: Int) = "plugin_settings_log_level_$value"
}

/** One companion app's settings, currently its logging level. */
@Composable
internal fun PluginSettingsScreen(state: PluginSettingsState, onBack: () -> Unit) {
    var showLogLevelDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val label = { value: Int -> Logger.getLogLevelLabel(context, value, true) }

    ScreenScaffold(
        title = stringResource(titleRes(state.kind)),
        onBack = onBack,
        backTestTag = PluginSettingsTags.BACK,
    ) { bodyModifier ->
        Column(
            modifier = bodyModifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            SettingsSectionHeader(R.string.termux_logging_header)

            SettingsGroup {
                LogLevelRow(
                    value = state.logLevel,
                    label = label,
                    onClick = { showLogLevelDialog = true },
                    enabled = state.enabled,
                    rowTestTag = PluginSettingsTags.LOG_LEVEL,
                    optionTestTag = PluginSettingsTags::option,
                )
            }
        }
    }

    if (showLogLevelDialog && state.enabled) {
        LogLevelDialog(
            selected = state.logLevel,
            label = label,
            onConfirm = {
                state.chooseLogLevel(it)
                showLogLevelDialog = false
            },
            onDismiss = { showLogLevelDialog = false },
            optionTestTag = PluginSettingsTags::option,
        )
    }
}

private fun titleRes(kind: PluginKind): Int = when (kind) {
    PluginKind.API -> R.string.termux_api_preferences_title
    PluginKind.TASKER -> R.string.termux_tasker_preferences_title
    PluginKind.WIDGET -> R.string.termux_widget_preferences_title
}
