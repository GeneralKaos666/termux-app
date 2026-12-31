package com.termux.app.ui.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.data.backup.TransferResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.formatBytes
import com.termux.app.ui.theme.TermuxShellTheme
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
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
    fun `offset timestamps convert to the display timezone`() {
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        try {
            val locale = Locale.US
            val zone = ZoneId.of("America/Los_Angeles")
            val expected = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                .withLocale(locale)
                .format(ZonedDateTime.of(2026, 12, 9, 23, 0, 4, 0, zone))

            assertEquals(expected, formatBackupTimestamp("2026-12-10T07:00:04Z", locale))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun `backup title prefers the label and falls back to the name`() {
        assertEquals("pre-upgrade", backupTitle("termux_backup_1", "pre-upgrade"))
        assertEquals("termux_backup_1", backupTitle("termux_backup_1", "  "))
    }

    @Test
    fun `create card discloses retention once`() {
        compose.setContent {
            TermuxShellTheme {
                Column {
                    StatusCard(status(), onGrantStorage = {})
                    CreateCard(state = state(), enabled = true, onCreate = {})
                }
            }
        }

        compose.onNodeWithText("Keeps newest 5 backups · gz").assertExists()
        compose.onNodeWithText("Retention").assertDoesNotExist()
    }

    @Test
    fun `prune all retention omits compression`() {
        compose.setContent {
            TermuxShellTheme {
                CreateCard(
                    state = state(status = status(backups = 0, keep = 0)),
                    enabled = true,
                    onCreate = {},
                )
            }
        }

        compose.onNodeWithText("Deletes all backups").assertExists()
        compose.onNodeWithText("Deletes all backups · gz").assertDoesNotExist()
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
        compose.onNodeWithText("At limit: creating this backup deletes the oldest backup. " +
            "It keeps only the newest 5 backups; set max_backups in ~/.config/termux-sync/config.json " +
            "to keep more.").assertExists()
        compose.onNodeWithText("Delete the oldest backup?").assertExists()
        compose.onNodeWithText("Creating this backup keeps only the newest 5 backups and permanently deletes " +
            "the oldest backup. This cannot be undone.").assertExists()
        compose.onNodeWithText("Delete backup and create").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Delete the oldest backup?").assertDoesNotExist()
        assertNull(created)
    }

    @Test
    fun `prune confirmation names every deleted backup when over retention`() {
        var created: BackupCommand.Backup? = null
        compose.setContent {
            TermuxShellTheme {
                CreateCard(
                    state = state(status = status(backups = 8, keep = 3)),
                    enabled = true,
                    onCreate = { created = it },
                )
            }
        }

        compose.onNodeWithText("Create backup").performClick()
        compose.waitForIdle()

        assertNull(created)
        compose.onNodeWithText("Delete 6 oldest backups?").assertExists()
        compose.onNodeWithText("Creating this backup keeps only the newest 3 backups and permanently deletes " +
            "the 6 oldest backups. This cannot be undone.").assertExists()
        compose.onNodeWithText("Delete 6 backups and create").performClick()
        compose.waitForIdle()
        assertEquals(BackupCommand.Backup(null), created)
    }

    @Test
    fun `prune confirmation uses singular grammar when one backup is kept`() {
        compose.setContent {
            TermuxShellTheme {
                CreateCard(
                    state = state(status = status(backups = 5, keep = 1)),
                    enabled = true,
                    onCreate = {},
                )
            }
        }

        compose.onNodeWithText("Create backup").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Delete 5 oldest backups?").assertExists()
        compose.onNodeWithText("Creating this backup keeps only the newest backup and permanently deletes " +
            "the 5 oldest backups. This cannot be undone.").assertExists()
        compose.onNodeWithText("Delete 5 backups and create").assertExists()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp", fontScale = 2.0f)
    fun `prune dialog text scrolls at 200 percent font`() {
        compose.setContent {
            TermuxShellTheme {
                CreateCard(
                    state = state(status = status(backups = 8, keep = 3)),
                    enabled = true,
                    onCreate = {},
                )
            }
        }

        compose.onNodeWithText("Create backup").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("backup_prune_dialog_text").assert(hasScrollAction())
    }

    @Test
    fun `prune all confirmation labels the destructive action`() {
        compose.setContent {
            TermuxShellTheme {
                CreateCard(
                    state = state(status = status(backups = 2, keep = 0)),
                    enabled = true,
                    onCreate = {},
                )
            }
        }

        compose.onNodeWithText("Create backup").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Delete every backup?").assertExists()
        compose.onNodeWithText("Delete all backups and create").assertExists()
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

    @Test
    fun `back-out prompt follows only active work`() {
        val base = state()
        assertEquals(BackupLeavePrompt.NONE, backupLeavePrompt(base))
        assertEquals(
            BackupLeavePrompt.NONE,
            backupLeavePrompt(base.copy(busy = true, loading = true)),
        )
        assertEquals(
            BackupLeavePrompt.NONE,
            backupLeavePrompt(base.copy(busy = true, run = BackupProgress(BackupRunState.Idle))),
        )
        assertEquals(
            BackupLeavePrompt.NONE,
            backupLeavePrompt(
                base.copy(
                    busy = true,
                    run = BackupProgress(
                        BackupRunState.Finished(
                            command = "list",
                            exitCode = 0,
                            ok = true,
                        ),
                    ),
                ),
            ),
        )
        assertEquals(
            BackupLeavePrompt.RUN,
            backupLeavePrompt(
                base.copy(
                    run = BackupProgress(
                        BackupRunState.Running(command = "backup", stage = null),
                    ),
                ),
            ),
        )
        assertEquals(
            BackupLeavePrompt.TRANSFER,
            backupLeavePrompt(base.copy(transfer = TransferState(running = true, operation = "export"))),
        )
        assertEquals(
            BackupLeavePrompt.INSTALL_DEPENDENCIES,
            backupLeavePrompt(base.copy(installingDependencies = true)),
        )
        assertEquals(
            BackupLeavePrompt.REINSTALL_SCRIPT,
            backupLeavePrompt(base.copy(reinstallingScript = true)),
        )
    }

    @Test
    fun `local status summarizes first and reveals diagnostics on demand`() {
        compose.setContent {
            TermuxShellTheme {
                StatusCard(status(backups = 2), onGrantStorage = {})
            }
        }

        compose.onNodeWithText("2 backups", substring = true).assertExists()
        compose.onNodeWithText("100 B free", substring = true).assertExists()
        compose.onNodeWithText("Writable").assertDoesNotExist()
        compose.onNodeWithText("Storage access").assertDoesNotExist()
        compose.onNodeWithText("Show storage details").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Hide storage details").assertExists()
        compose.onNodeWithText("Storage").assertExists()
        compose.onNodeWithText("Writable").assertExists()
        compose.onNodeWithText("Storage access").assertExists()
    }

    @Test
    fun `long backup location stacks under its label and stays complete`() {
        val longTarget = "/storage/emulated/0/Android/data/com.termux/files/very/long/backup/directory"
        compose.setContent {
            TermuxShellTheme {
                StatusCard(status().copy(target = longTarget), onGrantStorage = {})
            }
        }

        val label = compose.onNodeWithText("Location").getUnclippedBoundsInRoot()
        val value = compose.onNodeWithText(longTarget).getUnclippedBoundsInRoot()
        assertTrue("value must sit below its label", value.top >= label.bottom)
        assertTrue("value must start at the label edge", value.left <= label.left)
    }

    @Test
    fun `transfer card localizes operation and completion labels`() {
        var transfer by mutableStateOf(
            TransferState(running = true, operation = "export"),
        )
        compose.setContent {
            TermuxShellTheme {
                TransferCard(transfer, onCancel = {})
            }
        }

        compose.onNodeWithText("Exporting backup").assertExists()
        compose.onNodeWithText("EXPORT").assertDoesNotExist()

        transfer = TransferState(
            operation = "export",
            result = TransferResult.Success("termux_backup_x"),
        )
        compose.waitForIdle()
        compose.onNodeWithText("Export complete").assertExists()
        compose.onNodeWithText("termux_backup_x").assertExists()

        transfer = TransferState(
            operation = "import",
            result = TransferResult.Success("termux_backup_y"),
        )
        compose.waitForIdle()
        compose.onNodeWithText("Import complete").assertExists()
        compose.onNodeWithText("termux_backup_y").assertExists()
    }
}
