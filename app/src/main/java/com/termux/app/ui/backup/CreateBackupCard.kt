package com.termux.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.termux.R
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.ui.liveRegionPolite

@Composable
internal fun CreateCard(
    state: BackupUiState,
    enabled: Boolean,
    onCreate: (BackupCommand.Backup) -> Unit,
) {
    var label by rememberSaveable { mutableStateOf("") }
    var labelError by rememberSaveable { mutableStateOf<String?>(null) }
    val invalidLabel = stringResource(R.string.backup_invalid_label)

    BackupCard {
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
                        modifier = Modifier.liveRegionPolite(),
                    )
                }
            },
            label = { Text(stringResource(R.string.backup_label_hint)) },
            singleLine = true,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("backup_label_field"),
        )
        Button(
            onClick = {
                val trimmed = label.trim()
                val error = if (trimmed.isEmpty()) null else BackupCommand.labelError(trimmed)
                if (error != null) {
                    labelError = invalidLabel
                    return@Button
                }
                onCreate(BackupCommand.Backup(trimmed.ifBlank { null }))
            },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.backup_create_action))
        }
    }
}
