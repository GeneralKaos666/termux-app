package com.termux.app.ui.backup

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        val actions = BackupActions(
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
        compose.setContent {
            BackupScreen(
                state = BackupUiState(
                    loading = false,
                    provision = ProvisionResult.UpToDate,
                    result = RunResult.Partial("packages failed"),
                    undoSafety = "safety_pre_restore",
                ),
                actions = actions,
                onBack = {},
            )
        }

        compose.onNodeWithText("Undo restore").assertExists()
    }
}
