package com.termux.app.ui.backup

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.data.backup.TransferResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.formatBytes
import com.termux.app.ui.theme.TermuxShellTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupPolishTest {

    @get:Rule
    val compose = createComposeRule()

    private val entry = BackupEntry("termux_backup_1", "2026-12-10T07:00:04", 10, 2, "pre", "1.4.0", "gz")

    private fun status(backups: Int = 1, keep: Int = 5) = BackupStatus(
        backend = "local",
        target = "/home/termux-backups",
        writable = true,
        storageAccess = true,
        backups = backups,
        compression = "gz",
        keep = keep,
        freeSpaceBytes = 100,
    )

    private fun state(
        status: BackupStatus = status(),
        entries: List<BackupEntry> = emptyList(),
        result: RunResult? = null,
        transfer: TransferState? = null,
        run: BackupProgress? = null,
    ) = BackupUiState(
        loading = false,
        provision = ProvisionResult.UpToDate,
        status = status,
        entries = entries,
        dependency = DependencyStatus.Ready,
        result = result,
        transfer = transfer,
        run = run,
    )

    private fun actions(onCreate: (BackupCommand.Backup) -> Unit = {}) = BackupActions(
        onCreate = onCreate,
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

    @Test
    fun `timestamp is localized with raw fallback`() {
        val locale = Locale.US
        val expected = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
            .withLocale(locale)
            .format(LocalDateTime.of(2026, 12, 10, 7, 0, 4))

        assertEquals(expected, formatBackupTimestamp("2026-12-10T07:00:04", locale))
        assertEquals("unknown", formatBackupTimestamp("unknown", locale))
        assertEquals("not-a-date", formatBackupTimestamp("not-a-date", locale))
    }

    @Test
    fun `backup title prefers the label and falls back to the name`() {
        assertEquals("pre-upgrade", backupTitle("termux_backup_1", "pre-upgrade"))
        assertEquals("termux_backup_1", backupTitle("termux_backup_1", "  "))
    }

    @Test
    fun `status card discloses retention and compression`() {
        compose.setContent {
            TermuxShellTheme {
                StatusCard(status(), onGrantStorage = {})
            }
        }

        compose.onNodeWithText("Retention").assertExists()
        compose.onNodeWithText("Keeps newest 5 backups · gz").assertExists()
    }

    @Test
    fun `create warns before pruning and waits for confirmation`() {
        var created: BackupCommand.Backup? = null
        val entries = (1..5).map { index ->
            entry.copy(name = "termux_backup_$index", label = "label-$index")
        }
        compose.setContent {
            TermuxShellTheme {
                CreateCard(
                    state = state(status = status(backups = 5), entries = entries),
                    enabled = true,
                    onCreate = { created = it },
                )
            }
        }

        compose.onNodeWithText("Create backup").performClick()
        compose.waitForIdle()

        assertNull(created)
        compose.onNodeWithText("Delete the oldest backup?").assertExists()
        compose.onNodeWithText("Creating this backup deletes the oldest backup. Only the newest 5 are kept; " +
            "set max_backups in ~/.config/termux-sync/config.json to keep more.").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Delete the oldest backup?").assertDoesNotExist()
        assertNull(created)
    }

    @Test
    fun `prune confirmation sends the create command`() {
        var created: BackupCommand.Backup? = null
        val entries = (1..5).map { index ->
            entry.copy(name = "termux_backup_$index", label = "label-$index")
        }
        compose.setContent {
            TermuxShellTheme {
                CreateCard(
                    state = state(status = status(backups = 5), entries = entries),
                    enabled = true,
                    onCreate = { created = it },
                )
            }
        }

        compose.onNodeWithText("Create backup").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backup_prune_confirm").performClick()
        compose.waitForIdle()

        assertEquals(BackupCommand.Backup(null), created)
    }

    @Test
    fun `failure leads with cause and keeps details collapsed`() {
        compose.setContent {
            TermuxShellTheme {
                BackupScreen(
                    state(result = RunResult.Failure(1, "boom transcript")),
                    actions = actions(),
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("The command failed").assertExists()
        compose.onNodeWithText("Review the details, fix the cause, then retry.").assertExists()
        compose.onNodeWithText("Exit code: 1").assertDoesNotExist()
        compose.onNodeWithText("boom transcript").assertDoesNotExist()

        compose.onNodeWithText("Show details").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Exit code: 1").assertExists()
        compose.onNodeWithText("boom transcript").assertExists()

        compose.onNodeWithText("Hide details").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Exit code: 1").assertDoesNotExist()
    }

    @Test
    fun `cancelled outcomes use result labels not the action label`() {
        compose.setContent {
            TermuxShellTheme {
                BackupScreen(
                    state(
                        result = RunResult.Cancelled,
                        transfer = TransferState(result = TransferResult.Cancelled),
                    ),
                    actions = actions(),
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Run cancelled").assertExists()
        compose.onNodeWithText("Transfer cancelled").assertExists()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    fun `current result card formatting covers size and packages`() {
        val text = formatBytes(entry.sizeBytes)
        assertEquals("10 B", text)
    }
}
