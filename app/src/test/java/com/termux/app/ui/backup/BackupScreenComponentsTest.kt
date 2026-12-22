package com.termux.app.ui.backup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupKind
import com.termux.app.domain.backup.BackupStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `prune asks for confirmation before running`() {
        var prunedKeep: Int? = null
        val backups = (1..3).map { index ->
            BackupEntry(
                name = "termux_backup_2026010${index}_000000",
                kind = BackupKind.BACKUP,
                createdAt = "2026-01-0${index}T00:00:00Z",
                sizeBytes = 10,
                packages = 2,
            )
        }
        compose.setContent {
            BackupScreen(
                state = BackupUiState(
                    loading = false,
                    provision = ProvisionResult.UpToDate,
                    status = BackupStatus("/r", true, true, 3, "gz", keep = 1, freeSpaceBytes = 100),
                    entries = backups,
                ),
                actions = actions().copy(onPrune = { prunedKeep = it }),
                onBack = {},
            )
        }

        compose.onNodeWithTag(BackupListTag)
            .performScrollToIndex(2)
        compose.onNodeWithContentDescription("More backup actions")
            .performClick()
        compose.onNodeWithText("Prune").performClick()

        compose.onNodeWithText("Prune old backups?").assertExists()
        assertNull(prunedKeep)
        compose.onNodeWithText("Delete older backups").performClick()

        assertEquals(1, prunedKeep)
    }

    @Test
    fun `prune removal count ignores safety archives and confirms nothing when keep covers all`() {
        val entries = listOf(
            BackupEntry("b1", BackupKind.BACKUP, "", 1, 1),
            BackupEntry("b2", BackupKind.BACKUP, "", 1, 1),
            BackupEntry("safety_pre_restore_1", BackupKind.SAFETY, "", 1, 1),
        )
        assertEquals(0, pruneRemovalCount(entries, keep = 2))
        assertEquals(1, pruneRemovalCount(entries, keep = 1))
        assertEquals(0, pruneRemovalCount(entries, keep = 0))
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
