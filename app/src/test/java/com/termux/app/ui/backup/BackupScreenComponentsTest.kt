package com.termux.app.ui.backup

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.RestorePlan
import com.termux.app.domain.backup.BackupProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupScreenComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    private val entry = BackupEntry("termux_backup_1", "2026-12-10T07:00:04", 10, 2, "pre", "1.4.0", "gz")

    private fun actions() = BackupActions(
        onCreate = {},
        onRestore = {},
        onConfirmRestore = {},
        onDeclineRestore = {},
        onConfirmAutorun = {},
        onDeclineAutorun = {},
        onDelete = {},
        onExport = {},
        onShare = {},
        onConfirmDelete = {},
        onDismissDialog = {},
        onCancelTransfer = {},
        onImport = {},
        onCancel = {},
        onRetry = {},
        onReinstallScript = {},
        onGrantStorage = {},
        onInstallDependencies = {},
        onRestart = {},
        onRestartHandled = {},
    )

    private fun state(
        status: BackupStatus? = localStatus(),
        entries: List<BackupEntry> = emptyList(),
        dependency: DependencyStatus? = DependencyStatus.Ready,
        result: RunResult? = null,
        restorePlan: RestorePlan? = null,
        autorunFiles: List<String>? = null,
        confirmDelete: BackupEntry? = null,
    ) = BackupUiState(
        loading = false,
        provision = ProvisionResult.UpToDate,
        status = status,
        entries = entries,
        dependency = dependency,
        result = result,
        restorePlan = restorePlan,
        autorunFiles = autorunFiles,
        confirmDelete = confirmDelete,
    )

    private fun localStatus(backend: String = "local", target: String = "/home/termux-backups") =
        BackupStatus(backend, target, true, true, 1, "gz", 5, 100)

    @Test
    fun `create card sends only a label`() {
        var created: BackupCommand.Backup? = null
        compose.setContent {
            BackupScreen(state(), actions().copy(onCreate = { created = it }), onBack = {})
        }

        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasTestTag("backup_label_field"))
        compose.onNodeWithTag("backup_label_field").performTextInput("pre-upgrade")
        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasText("Create backup"))
        compose.onNodeWithText("Create backup").performClick()

        assertEquals(BackupCommand.Backup("pre-upgrade"), created)
        compose.onNodeWithText("Include home directory").assertDoesNotExist()
        compose.onNodeWithText("Exclude secrets").assertDoesNotExist()
    }

    @Test
    fun `dependency card reports missing rich and installs`() {
        var installed = false
        compose.setContent {
            BackupScreen(
                state(dependency = DependencyStatus.MissingRich),
                actions().copy(onInstallDependencies = { installed = true }),
                onBack = {},
            )
        }

        compose.onNodeWithTag(BackupListTag)
            .performScrollToNode(hasText("Python package 'rich' is missing."))
        compose.onNodeWithText("Python package 'rich' is missing.").assertExists()
        compose.onNodeWithText("Install dependencies").performClick()
        assertTrue(installed)
    }

    @Test
    fun `missing dependencies keep local export share and import usable`() {
        var exported = false
        var shared = false
        var imported = false
        compose.setContent {
            BackupScreen(
                state(entries = listOf(entry), dependency = DependencyStatus.MissingPython),
                actions().copy(
                    onExport = { exported = true },
                    onShare = { shared = true },
                    onImport = { imported = true },
                ),
                onBack = {},
            )
        }

        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasContentDescription("More backup actions"))
        compose.onNodeWithContentDescription("More backup actions").performClick()
        compose.onNodeWithText("Import backup…").performClick()
        assertTrue(imported)
        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasContentDescription("More actions for pre"))
        compose.onNodeWithContentDescription("More actions for pre").performClick()
        compose.onNodeWithText("Export…").performClick()
        assertTrue(exported)
        compose.onNodeWithContentDescription("More actions for pre").performClick()
        compose.onNodeWithText("Share as one file").performClick()
        assertTrue(shared)
    }

    @Test
    fun `dependency install card offers cancel while installing`() {
        var cancelled = false
        compose.setContent {
            BackupScreen(
                state().copy(
                    dependency = DependencyStatus.MissingPython,
                    installingDependencies = true,
                    busy = true,
                ),
                actions().copy(onCancel = { cancelled = true }),
                onBack = {},
            )
        }

        compose.onNodeWithTag(BackupListTag)
            .performScrollToNode(hasText("Installing dependencies…"))
        compose.onNodeWithText("Installing dependencies…").assertExists()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        assertTrue(cancelled)
    }

    @Test
    fun `restore plan dialog shows diff and calls confirm or decline`() {
        var confirmed = false
        var declined = false
        val plan = RestorePlan(
            "termux_backup_1", "2026-12-10T07:00:04", "pre", "local", 2, 1, 1, 0, true, 10,
            "1.4.0", "1.4.0",
        )
        compose.setContent {
            BackupScreen(
                state(restorePlan = plan),
                actions().copy(onConfirmRestore = { confirmed = true }, onDeclineRestore = { declined = true }),
                onBack = {},
            )
        }

        compose.onNodeWithText("Restore pre?").assertExists()
        compose.onNodeWithText("termux_backup_1").assertExists()
        compose.onNodeWithText("To install: 1 · Already installed: 1 · Device only: 0").assertExists()
        compose.onNodeWithText(
            "Files in \$HOME and \$PREFIX/etc are overwritten and packages are reinstalled. " +
                "No automatic backup is made first, and this restore cannot be undone.",
        ).assertExists()
        compose.onNodeWithText("Overwrite and restore").performClick()
        assertTrue(confirmed)
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(declined)
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp", fontScale = 2.0f)
    fun `restore plan dialog text scrolls at 200 percent font`() {
        val plan = RestorePlan(
            "termux_backup_1", "2026-12-10T07:00:04", "pre", "local", 2, 1, 1, 0, true, 10,
            "1.4.0", "1.4.0",
        )
        compose.setContent {
            BackupScreen(state(restorePlan = plan), actions(), onBack = {})
        }

        compose.onNodeWithTag("backup_restore_dialog_text").assert(hasScrollAction())
    }

    @Test
    fun `autorun dialog lists files and calls confirm or decline`() {
        var confirmed = false
        var declined = false
        compose.setContent {
            BackupScreen(
                state(autorunFiles = listOf("~/.bashrc", "\$PREFIX/etc/profile")),
                actions().copy(onConfirmAutorun = { confirmed = true }, onDeclineAutorun = { declined = true }),
                onBack = {},
            )
        }

        compose.onNodeWithText("Replace auto-running files?").assertExists()
        compose.onNodeWithText("~/.bashrc").assertExists()
        compose.onNodeWithText("\$PREFIX/etc/profile").assertExists()
        compose.onNodeWithText("Restore anyway").performClick()
        assertTrue(confirmed)
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(declined)
    }

    @Test
    fun `partial result shows summary without undo`() {
        compose.setContent {
            BackupScreen(state(result = RunResult.Partial("Restored with warnings")), actions(), onBack = {})
        }

        compose.onNodeWithText("Restored with warnings").assertExists()
        compose.onNodeWithText("Undo restore").assertDoesNotExist()
    }

    @Test
    fun `remote status hides local fields and transfer actions`() {
        compose.setContent {
            BackupScreen(
                state(status = localStatus("github", "me/backups (main)"), entries = listOf(entry)),
                actions(),
                onBack = {},
            )
        }

        compose.onNodeWithText("Storage").assertExists()
        compose.onNodeWithText("me/backups (main)").assertExists()
        compose.onNodeWithText("Free space").assertDoesNotExist()
        compose.onNodeWithText("Writable").assertDoesNotExist()
        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasContentDescription("More actions for pre"))
        compose.onNodeWithContentDescription("More actions for pre").performClick()
        compose.onNodeWithText("Export…").assertDoesNotExist()
        compose.onNodeWithText("Share as one file").assertDoesNotExist()
    }

    @Test
    fun `reinstall backup script lives in the backup actions overflow`() {
        var reinstalled = false
        compose.setContent {
            BackupScreen(
                state(),
                actions().copy(onReinstallScript = { reinstalled = true }),
                onBack = {},
            )
        }

        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasContentDescription("More backup actions"))
        compose.onNodeWithContentDescription("More backup actions").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Reinstall backup script").performClick()
        assertTrue(reinstalled)
    }

    @Test
    fun `local entry has export share delete but no verify and no prune`() {
        compose.setContent {
            BackupScreen(
                state(entries = listOf(entry)),
                actions(),
                onBack = {},
            )
        }

        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasContentDescription("More actions for pre"))
        compose.onNodeWithContentDescription("More actions for pre").performClick()
        compose.onNodeWithText("Export…").assertExists()
        compose.onNodeWithText("Share as one file").assertExists()
        compose.onNodeWithText("Delete").assertExists()
        compose.onNodeWithText("Verify").assertDoesNotExist()
        compose.onNodeWithText("Prune").assertDoesNotExist()
    }

    @Test
    fun `delete and restart confirmations still render`() {
        compose.setContent {
            BackupScreen(
                state(confirmDelete = entry),
                actions(),
                onBack = {},
            )
        }
        compose.onNodeWithText("Delete pre?").assertExists()
        compose.onNodeWithText("Restart required").assertDoesNotExist()
    }

    @Test
    fun `running card shows the stage label`() {
        val progress = BackupProgress(
            com.termux.app.domain.backup.BackupRunState.Running(
                "backup", com.termux.app.domain.backup.BackupStage.ARCHIVE,
            ),
        )
        compose.setContent {
            BackupScreen(
                state().copy(run = progress),
                actions(),
                onBack = {},
            )
        }

        compose.onNodeWithTag(BackupListTag).performScrollToNode(hasText("Archiving directories", substring = true))
        compose.onNodeWithText("Running: Archiving directories").assertExists()
    }
}
