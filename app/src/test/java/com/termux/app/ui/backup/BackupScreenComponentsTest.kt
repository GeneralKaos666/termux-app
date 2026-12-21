package com.termux.app.ui.backup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.termux.app.data.backup.ProvisionResult
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupScreenComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    private fun actions(): BackupActions = BackupActions(
        onCreate = {},
        onVerify = {},
        onDelete = {},
        onPrune = {},
        onUndoRestore = {},
        onRestore = {},
        onExport = {},
        onShare = {},
        onConfirmRestore = { _, _, _ -> },
        onConfirmDelete = {},
        onDismissDialog = {},
        onCancelTransfer = {},
        onImport = {},
        onCancel = {},
        onRetry = {},
        onReinstallScript = {},
        onGrantStorage = {},
        onRestart = {},
        onRestartHandled = {},
    )

    @Test
    fun `tapping the backup switch label toggles the row`() {
        var toggled = false
        compose.setContent {
            SwitchRow(
                text = "Include home directory",
                checked = false,
                enabled = true,
                onCheckedChange = { toggled = it },
            )
        }

        compose.onNodeWithText("Include home directory").performClick()

        assertTrue(toggled)
    }

    @Test
    fun `partial restore result still offers undo`() {
        compose.setContent {
            BackupScreen(
                state = BackupUiState(
                    loading = false,
                    provision = ProvisionResult.UpToDate,
                    result = RunResult.Partial("packages failed"),
                    undoSafety = "safety_pre_restore",
                ),
                actions = actions(),
                onBack = {},
            )
        }

        compose.onNodeWithText("Undo restore").assertExists()
    }

    @Test
    fun `create label survives a status message appearing above it`() {
        var state by mutableStateOf(
            BackupUiState(
                loading = false,
                provision = ProvisionResult.UpToDate,
            ),
        )
        compose.setContent {
            BackupScreen(
                state = state,
                actions = actions(),
                onBack = {},
            )
        }
        compose.onNodeWithTag("backup_label_field").performTextInput("keep-me")
        compose.waitForIdle()

        state = state.copy(message = "Refresh failed", messageIsError = true)
        compose.waitForIdle()

        compose.onNodeWithTag("backup_label_field").assertTextContains("keep-me")
    }
}
