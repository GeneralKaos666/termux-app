package com.termux.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.backup.BackupCommand

@Composable
internal fun CreateCard(
    state: BackupUiState,
    enabled: Boolean,
    onCreate: (BackupCommand.Backup) -> Unit,
) {
    var label by rememberSaveable { mutableStateOf("") }
    var compressionOverride by rememberSaveable { mutableStateOf<String?>(null) }
    var keepOverride by rememberSaveable { mutableStateOf<String?>(null) }
    var includeHome by rememberSaveable { mutableStateOf(true) }
    var includeConfig by rememberSaveable { mutableStateOf(true) }
    var excludeSecrets by rememberSaveable { mutableStateOf(false) }
    var labelError by rememberSaveable { mutableStateOf<String?>(null) }

    val compression = compressionOverride ?: state.status?.compression ?: "gz"
    val keepText = keepOverride ?: (state.status?.keep ?: 5).toString()
    val invalidLabel = stringResource(R.string.backup_invalid_label)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.backup_create_header),
                style = MaterialTheme.typography.titleMedium,
            )
            OutlinedTextField(
                value = label,
                onValueChange = {
                    label = it
                    labelError = null
                },
                isError = labelError != null,
                supportingText = labelError?.let { error ->
                    {
                        Text(
                            text = error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                },
                label = { Text(stringResource(R.string.backup_label_hint)) },
                singleLine = true,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("gz", "bz2", "xz").forEach { option ->
                    FilterChip(
                        selected = compression == option,
                        onClick = { compressionOverride = option },
                        enabled = enabled,
                        label = { Text(option) },
                    )
                }
            }
            OutlinedTextField(
                value = keepText,
                onValueChange = { keepOverride = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.backup_keep_label)) },
                singleLine = true,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow(
                text = stringResource(R.string.backup_include_home),
                checked = includeHome,
                enabled = enabled,
                onCheckedChange = { includeHome = it },
            )
            SwitchRow(
                text = stringResource(R.string.backup_include_config),
                checked = includeConfig,
                enabled = enabled,
                onCheckedChange = { includeConfig = it },
            )
            SwitchRow(
                text = stringResource(R.string.backup_exclude_secrets),
                checked = excludeSecrets,
                enabled = enabled,
                onCheckedChange = { excludeSecrets = it },
            )
            Button(
                onClick = {
                    val trimmed = label.trim()
                    val error = if (trimmed.isEmpty()) null else BackupCommand.labelError(trimmed)
                    if (error != null) {
                        labelError = invalidLabel
                        return@Button
                    }
                    onCreate(
                        BackupCommand.Backup(
                            label = trimmed.ifBlank { null },
                            compression = compression,
                            keep = keepText.toIntOrNull(),
                            excludeSecrets = excludeSecrets,
                            includeHome = includeHome,
                            includeConfig = includeConfig,
                        ),
                    )
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.backup_create_action))
            }
        }
    }
}
