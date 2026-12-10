package com.termux.app.ui.settings

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.settings.LogLevels
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.shared.logger.Logger

/** Test tags for the advanced settings screen. */
object AdvancedTags {
    const val BACK = "advanced_back"
    const val LOG_LEVEL = "advanced_log_level"
    const val KEY_LOGGING = "advanced_key_logging"
    const val PLUGIN_ERRORS = "advanced_plugin_errors"
    const val CRASH_REPORTS = "advanced_crash_reports"
    const val BACKUP = "advanced_backup"

    fun logLevelOption(value: Int) = "advanced_log_level_$value"
}

@Composable
internal fun AdvancedScreen(
    state: AdvancedState,
    onBack: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    var showLogLevelDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag(AdvancedTags.BACK)) {
                Icon(
                    imageVector = QuickActionIcons.ArrowBack,
                    contentDescription = stringResource(R.string.settings_back),
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = stringResource(R.string.termux_advanced_preferences_title),
                style = MaterialTheme.typography.titleLarge,
            )
        }

        SettingsSectionHeader(R.string.termux_logging_header)

        LogLevelRow(
            value = state.logLevel,
            label = { logLevelLabel(context, it) },
            onClick = { showLogLevelDialog = true },
        )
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

        SettingsSectionHeader(R.string.termux_notifications_header)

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

        SettingsSectionHeader(R.string.termux_backup_preferences_title)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onOpenBackup)
                .padding(vertical = 8.dp)
                .testTag(AdvancedTags.BACKUP),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.termux_backup_preferences_title))
                Text(
                    text = stringResource(R.string.termux_backup_preferences_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showLogLevelDialog) {
        LogLevelDialog(
            selected = state.logLevel,
            label = { logLevelLabel(context, it) },
            onSelect = {
                state.chooseLogLevel(it)
                showLogLevelDialog = false
            },
            onDismiss = { showLogLevelDialog = false },
        )
    }
}

@Composable
private fun LogLevelRow(value: Int, label: (Int) -> String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(AdvancedTags.LOG_LEVEL),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.termux_log_level_title))
            Text(
                text = label(value),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LogLevelDialog(
    selected: Int,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.termux_log_level_title)) },
        text = {
            Column {
                LogLevels.VALUES.forEach { value ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = value == selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(value) },
                            )
                            .testTag(AdvancedTags.logLevelOption(value)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(label(value))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

/** The label for a stored log level, matching the retired XML screen's "(default)" suffix. */
private fun logLevelLabel(context: Context, value: Int): String =
    Logger.getLogLevelLabel(context, value, true)
