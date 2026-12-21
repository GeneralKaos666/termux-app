package com.termux.app.ui.backup

import com.termux.app.data.backup.BackupProvisioner
import com.termux.app.data.backup.BackupSessionClient
import com.termux.app.data.backup.BackupSessionRunner
import com.termux.app.data.backup.BackupSnapshotReader
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.data.backup.StartResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.BackupPhase
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupKind
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/**
 * Drives [BackupViewModel] with fake ports and a synchronous executor, so the state transitions are
 * deterministic without a coroutine test dispatcher dependency.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupViewModelTest {

    /** A backup root with one backup and one safety archive, the shape the reader lists. */
    private val backupRoot: java.io.File = kotlin.io.path.createTempDirectory("backup-root").toFile().apply {
        listOf("termux_backup_20260101_000000", "safety_pre_restore_20260102_000000").forEach { name ->
            java.io.File(this, name).apply { mkdirs() }
            java.io.File(this, "$name/SHA256SUMS").writeText("sums")
            java.io.File(this, "$name/home.tar.gz").writeBytes(ByteArray(4))
        }
    }

    @After
    fun deleteBackupRoot() {
        backupRoot.deleteRecursively()
    }

    private val statusJson =
        """{"tool_version":"1.1.0","root":"/storage/termux-backups","writable":true,""" +
            """"storage_access":true,"backups":2,"compression":"gz","keep":5,"free_space":4096}"""

    private val listJson =
        """{"root":"/storage/termux-backups","backups":[]}"""

    private val createdJson =
        """{"name":"termux_backup_20260103_000000","root":"/storage/termux-backups","size":12,"packages":3}"""

    private val entry = BackupEntry(ENTRY_NAME, BackupKind.BACKUP, "2026-01-01T00:00:00Z", 10, 2)

    private var snapshotReads = 0

    private inner class CountingSnapshotReader(
        root: java.io.File,
        configFile: java.io.File,
        freeSpace: (java.io.File) -> Long,
    ) : BackupSnapshotReader(root, configFile, freeSpace) {
        override fun status(): BackupStatus {
            snapshotReads++
            return super.status()
        }
    }

    @Test
    fun `open provisions then loads status and list`() {
        val provisioner = FakeProvisioner(ProvisionResult.Installed("1.1.0"))
        val runner = FakeRunner()
        val viewModel = viewModel(provisioner, runner)

        viewModel.open()

        assertEquals("1.1.0", (viewModel.state.value.provision as ProvisionResult.Installed).version)
        assertFalse(viewModel.state.value.loading)
        assertEquals(backupRoot.path, viewModel.state.value.status?.root)
        assertEquals(2, viewModel.state.value.entries.size)
        // Sorted by name, like the script's glob: safety_pre_restore_* comes before termux_backup_*.
        assertEquals(BackupKind.SAFETY, viewModel.state.value.entries[0].kind)
    }

    @Test
    fun `provision failure disables actions and keeps the screen`() {
        val provisioner = FakeProvisioner(ProvisionResult.Failed("/p/lib: read-only"))
        val runner = FakeRunner()
        val viewModel = viewModel(provisioner, runner)

        viewModel.open()

        // Not busy: Reinstall must remain available to recover from the failed install. The screen
        // still disables command actions because `provision` is Failed.
        assertFalse(viewModel.state.value.busy)
        assertEquals("/p/lib: read-only", viewModel.state.value.message)
        assertEquals(0, runner.startCount)
        assertFalse(viewModel.state.value.loading)
    }

    @Test
    fun `a run refreshes the list when it finishes`() {
        val runner = FakeRunner(mapOf("backup" to createdJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        // The list is re-read from disk after the run, so the entries stay and busy clears.
        assertEquals(2, viewModel.state.value.entries.size)
        assertFalse(viewModel.state.value.busy)
    }

    @Test
    fun `reinstall script forces provisioning`() {
        val provisioner = FakeProvisioner(ProvisionResult.UpToDate)
        val viewModel = viewModel(provisioner, FakeRunner())

        viewModel.open()
        viewModel.reinstallScript()

        assertEquals(listOf(false, true), provisioner.forceCalls)
    }

    @Test
    fun `refused run surfaces the reason`() {
        val runner = FakeRunner(refuse = "A backup is already running")
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.ListBackups)

        assertEquals("A backup is already running", viewModel.state.value.message)
    }

    @Test
    fun `a failed status read is reported and can be retried`() {
        var failures = 1
        val configFile = java.io.File(backupRoot, "../config")
        val snapshot = object : BackupSnapshotReader(backupRoot, configFile, { 0L }) {
            override fun status(): BackupStatus {
                if (failures-- > 0) throw IllegalStateException("read error")
                return super.status()
            }
        }
        val viewModel = BackupViewModel(
            provisioner = FakeProvisioner(ProvisionResult.UpToDate),
            snapshot = snapshot,
            runner = FakeRunner(),
            startSession = { _, _ -> null },
            async = { block -> runBlocking { block() } },
            strings = FakeBackupStrings(),
        )

        viewModel.open()

        // The screen must say something and offer a retry instead of showing "unknown".
        assertEquals("MARKER read failed", viewModel.state.value.message)
        assertNull(viewModel.state.value.status)

        viewModel.retry()

        assertNull(viewModel.state.value.message)
        assertNotNull(viewModel.state.value.status)
    }

    @Test
    fun `a created backup is verified without hiding the create result`() {
        val verifyJson = """{"name":"termux_backup_20260103_000000","valid":true}"""
        val runner = FakeRunner(mapOf("backup" to createdJson, "verify" to verifyJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        // The create still owns the result; the verdict is additive.
        assertEquals(RunResult.Success("MARKER created"), viewModel.state.value.result)
        assertEquals(true, viewModel.state.value.verified["termux_backup_20260103_000000"])
        assertTrue(runner.commands.any { it is BackupCommand.Verify && it.name == "termux_backup_20260103_000000" })
    }

    @Test
    fun `a failed automatic verify is reported as an error`() {
        val verifyJson = """{"name":"termux_backup_20260103_000000","valid":false}"""
        val runner = FakeRunner(mapOf("backup" to createdJson, "verify" to verifyJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        // The create result stays, but the failure must not be silent.
        assertEquals(RunResult.Success("MARKER created"), viewModel.state.value.result)
        assertEquals("MARKER verified", viewModel.state.value.message)
        assertTrue(viewModel.state.value.messageIsError)
        assertEquals(false, viewModel.state.value.verified["termux_backup_20260103_000000"])
    }

    @Test
    fun `a failed create is not verified`() {
        val runner = FakeRunner(mapOf("backup" to createdJson), exit = 2, fixedTranscript = "termux-backup: backup failed\n")
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        assertFalse(runner.commands.any { it is BackupCommand.Verify })
    }

    @Test
    fun `a restore offers an undo of its safety archive`() {
        val restoredJson =
            """{"name":"termux_backup_20260101_000000","safety":"safety_pre_restore_20260104_000000"}"""
        val runner = FakeRunner(mapOf("restore" to restoredJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onConfirmRestore(entry, safety = true, packages = false)

        assertEquals("safety_pre_restore_20260104_000000", viewModel.state.value.undoSafety)

        viewModel.undoRestore()

        val undo = runner.commands.filterIsInstance<BackupCommand.Restore>().last()
        assertEquals("safety_pre_restore_20260104_000000", undo.name)
        // Undo must not take another safety archive, or it could never be repeated.
        assertFalse(undo.safety)
    }

    @Test
    fun `restore confirmation maps toggles`() {
        val runner = FakeRunner()
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        runner.lastCommand = null

        viewModel.onConfirmRestore(entry, safety = false, packages = true)

        assertEquals(BackupCommand.Restore(ENTRY_NAME, safety = false, packages = true), runner.issued())
        assertNull(viewModel.state.value.restoreDialog)
    }

    @Test
    fun `verify success is shown inline`() {
        val runner = FakeRunner(mapOf("verify" to """{"name":"$ENTRY_NAME","root":"/r","valid":true}""",
            ),
        )
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onVerify(entry)

        assertEquals(true, viewModel.state.value.verified[ENTRY_NAME])
    }

    @Test
    fun `delete requires confirmation before the command`() {
        val runner = FakeRunner(mapOf("delete" to """{"deleted":"$ENTRY_NAME","root":"/r"}""",
            ),
        )
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        runner.lastCommand = null

        viewModel.onDelete(entry)
        assertNull(runner.lastCommand)
        assertNotNull(viewModel.state.value.confirmDelete)

        viewModel.onConfirmDelete(entry)
        assertEquals(BackupCommand.Delete(ENTRY_NAME), runner.issued())
        assertNull(viewModel.state.value.confirmDelete)
    }

    @Test
    fun `prune sends the chosen keep count`() {
        val runner = FakeRunner()
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        runner.lastCommand = null

        viewModel.onPrune(0)

        assertEquals(BackupCommand.Prune(0), runner.issued())
    }

    @Test
    fun `failure carries the last stderr line`() {
        val runner = FakeRunner(
            mapOf("status" to statusJson, "list" to listJson),
            exit = 2,
            fixedTranscript = "termux-backup: backup failed; no backup was kept\n",
        )
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        val result = viewModel.state.value.result
        assertTrue(result is RunResult.Failure)
        assertEquals("termux-backup: backup failed; no backup was kept", (result as RunResult.Failure).lastError)
    }

    @Test
    fun `a failed verify names the backup from the JSON verdict`() {
        val runner = FakeRunner(mapOf("verify" to """{"name":"$ENTRY_NAME","root":"/r","valid":false}""",
            ),
            exit = 2,
        )
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onVerify(entry)

        val result = viewModel.state.value.result
        assertTrue(result is RunResult.Failure)
        // The JSON verdict is the only human-readable outcome a failed verify prints.
        assertEquals("MARKER verified", (result as RunResult.Failure).lastError)
        assertEquals(false, viewModel.state.value.verified[ENTRY_NAME])
    }

    @Test
    fun `failure ignores the session exit trailer`() {
        val runner = FakeRunner(
            mapOf("status" to statusJson, "list" to listJson),
            exit = 2,
            fixedTranscript = "termux-backup: checksum mismatch: demo\n" +
                "[Process completed (code 2) - press Enter]\n",
        )
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Verify("demo"))

        val result = viewModel.state.value.result
        assertTrue(result is RunResult.Failure)
        assertEquals("termux-backup: checksum mismatch: demo", (result as RunResult.Failure).lastError)
    }

    @Test
    fun `restore exit 3 is reported as partial success`() {
        val runner = FakeRunner(mapOf("restore" to
                    """{"name":"$ENTRY_NAME","root":"/r","safety":"safety_pre_restore_20260102_000000",""" +
                    """"packages_installed":1,"packages_failed":2}""",
            ),
            exit = 3,
        )
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onConfirmRestore(entry, safety = true, packages = true)

        assertTrue(viewModel.state.value.partialSuccess)
        assertTrue(viewModel.state.value.result is RunResult.Partial)
        assertTrue(viewModel.state.value.restartRequired)
    }

    @Test
    fun `open attaches to a live run instead of reloading status and list`() {
        val running = BackupProgress(
            BackupRunState.Running("backup", BackupPhase.ARCHIVING_HOME, "2026-01-01T00:00:00Z"),
            listOf(BackupPhase.ARCHIVING_HOME),
            "2026-01-01T00:00:00Z",
        )
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson), attachState = running)
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)

        viewModel.open()

        assertEquals(0, runner.startCount)
        assertTrue(viewModel.state.value.busy)
        assertEquals(running.state, viewModel.state.value.run?.state)
    }

    @Test
    fun `a finished run clears the busy flag on a re-attached screen`() {
        val running = BackupProgress(
            BackupRunState.Running("backup", BackupPhase.ARCHIVING_HOME, "2026-01-01T00:00:00Z"),
            listOf(BackupPhase.ARCHIVING_HOME),
            "2026-01-01T00:00:00Z",
        )
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson), attachState = running)
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)

        viewModel.open()
        assertTrue(viewModel.state.value.busy)

        viewModel.onProgress(
            BackupProgress(BackupRunState.Finished("backup", 0, true), listOf(BackupPhase.ARCHIVING_HOME), null),
        )

        assertFalse(viewModel.state.value.busy)
        assertEquals(BackupRunState.Finished("backup", 0, true), viewModel.state.value.run?.state)
    }

    @Test
    fun `an attached finished restore keeps its undo and restart prompt`() {
        val safety = "safety_pre_restore_20260101_000000"
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onProgress(
            BackupProgress(BackupRunState.Finished("restore", 0, true), emptyList(), null, safety),
        )

        assertEquals(safety, viewModel.state.value.undoSafety)
        assertTrue(viewModel.state.value.result is RunResult.Success)
        assertTrue(viewModel.state.value.restartRequired)
    }

    @Test
    fun `an attached partial restore is reported as partial with its safety archive`() {
        val safety = "safety_pre_restore_20260101_000000"
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onProgress(
            BackupProgress(BackupRunState.Finished("restore", 3, false), emptyList(), null, safety),
        )

        val result = viewModel.state.value.result
        assertTrue("exit 3 must be partial, got $result", result is RunResult.Partial)
        assertEquals("MARKER restored", (result as RunResult.Partial).summary)
        assertEquals(safety, viewModel.state.value.undoSafety)
        assertTrue(viewModel.state.value.partialSuccess)
        assertTrue(viewModel.state.value.restartRequired)
    }

    @Test
    fun `an attached failed restore is reported as failure and not success`() {
        val safety = "safety_pre_restore_20260101_000000"
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onProgress(
            BackupProgress(BackupRunState.Finished("restore", 2, false), emptyList(), null, safety),
        )

        val result = viewModel.state.value.result
        assertTrue("exit 2 must fail, got $result", result is RunResult.Failure)
        assertEquals(2, (result as RunResult.Failure).exitCode)
        assertEquals(safety, viewModel.state.value.undoSafety)
        assertFalse(viewModel.state.value.partialSuccess)
        assertFalse(viewModel.state.value.restartRequired)
    }

    @Test
    fun `an attached finished restore reloads status and list even with a result`() {
        val safety = "safety_pre_restore_20260101_000000"
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        val readsBefore = snapshotReads

        viewModel.onProgress(
            BackupProgress(BackupRunState.Finished("restore", 0, true), emptyList(), null, safety),
        )

        assertTrue(
            "attached restore must reload status and list after publishing its result",
            snapshotReads > readsBefore,
        )
    }

    @Test
    fun `a terminal snapshot does not clear busy while the command is in flight`() {
        val runner = FakeRunner(mapOf("backup" to createdJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        val busyDuringRun = mutableListOf<Boolean>()
        runner.duringRun = {
            // The poller publishes `Finished` as soon as the command's process exits, while the
            // run's own status and list reloads are still holding the session.
            viewModel.onProgress(
                BackupProgress(BackupRunState.Finished("backup", 0, true), emptyList(), null),
            )
            busyDuringRun += viewModel.state.value.busy
        }

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        assertTrue(busyDuringRun.isNotEmpty())
        assertTrue(busyDuringRun.all { it })
        assertFalse(viewModel.state.value.busy)
    }

    @Test
    fun `open reports a run whose process is gone as interrupted`() {
        val interrupted = BackupProgress(BackupRunState.Interrupted, emptyList(), "2026-01-01T00:00:00Z")
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson), attachState = interrupted)
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)

        viewModel.open()

        assertEquals(BackupRunState.Interrupted, viewModel.state.value.run?.state)
        assertFalse(viewModel.state.value.busy)
    }

    @Test
    fun `an idle transfer snapshot clears the transfer card state`() {
        val runner = FakeRunner()
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.onTransfer(TransferState(running = true, operation = "import"))
        assertNotNull(viewModel.state.value.transfer)

        viewModel.onTransfer(TransferState())
        assertNull(viewModel.state.value.transfer)
    }

    @Test
    fun `start is refused while a transfer runs`() {
        val runner = FakeRunner()
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        val startsBefore = runner.startCount
        viewModel.onTransfer(TransferState(running = true, operation = "import"))

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        assertEquals("MARKER transfer running", viewModel.state.value.message)
        assertFalse(viewModel.state.value.messageIsError)
        assertEquals(startsBefore, runner.startCount)
    }

    @Test
    fun `a finished command reports the injected summary`() {
        val runner = FakeRunner(mapOf("backup" to createdJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        val result = viewModel.state.value.result
        assertTrue(result is RunResult.Success)
        assertEquals("MARKER created", (result as RunResult.Success).summary)
    }

    @Test
    fun `a completed run publishes its result from the run itself`() {
        // No external finished callback exists any more: the run's own return value must set it.
        val runner = FakeRunner(
            mapOf("status" to statusJson, "list" to listJson),
            exit = 2,
            fixedTranscript = "termux-backup: boom\n",
        )
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        val result = viewModel.state.value.result
        assertTrue(result is RunResult.Failure)
        assertEquals(2, (result as RunResult.Failure).exitCode)
        assertFalse(viewModel.state.value.busy)
    }

    @Test
    fun `cancel during a run keeps the cancelled result`() {
        val runner = FakeRunner(mapOf("backup" to createdJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        runner.duringRun = { viewModel.cancel() }

        viewModel.start(BackupCommand.Backup(null, "gz", null, false, true, true))

        assertEquals(RunResult.Cancelled, viewModel.state.value.result)
        assertEquals(BackupRunState.Interrupted, viewModel.state.value.run?.state)
    }

    @Test
    fun `cancel publishes cancelled before the runner tears down and clears errors`() {
        val safety = "safety_pre_restore_20260101_000000"
        val runner = FakeRunner(mapOf("status" to statusJson, "list" to listJson))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)
        viewModel.open()
        viewModel.onProgress(
            BackupProgress(BackupRunState.Finished("restore", 2, false), emptyList(), null, safety),
        )
        var resultDuringCancel: RunResult? = null
        var messageDuringCancel: String? = null
        runner.onCancel = {
            resultDuringCancel = viewModel.state.value.result
            messageDuringCancel = viewModel.state.value.message
        }

        viewModel.cancel()

        assertEquals(RunResult.Cancelled, resultDuringCancel)
        assertNull(messageDuringCancel)
        assertEquals(RunResult.Cancelled, viewModel.state.value.result)
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun `a cancelled run is not reported as a command failure`() {
        // The screen was destroyed and the scope cancelled while the command was starting.
        val runner = FakeRunner(startError = CancellationException("screen destroyed"))
        val viewModel = viewModel(FakeProvisioner(ProvisionResult.UpToDate), runner)

        try {
            viewModel.onVerify(entry)
            fail("the cancellation must propagate to the caller's scope")
        } catch (expected: CancellationException) {
            // expected
        }

        assertNull(viewModel.state.value.message)
        assertFalse(viewModel.state.value.busy)
    }

    private fun viewModel(
        provisioner: BackupProvisioner,
        runner: BackupSessionRunner,
        root: java.io.File = backupRoot,
    ) =
        BackupViewModel(
            provisioner = provisioner,
            snapshot = CountingSnapshotReader(root, java.io.File(root, "../config")) { 4096L },
            runner = runner,
            startSession = { _, _ -> null },
            async = { block -> runBlocking { block() } },
            strings = FakeBackupStrings(),
        )

    /** Proves the view model has no copy of its own: every message is a marker it must not know. */
    private class FakeBackupStrings : BackupStrings {
        override fun transferRunning() = "MARKER transfer running"
        override fun created(name: String?, size: String?, packages: Int?) = "MARKER created"
        override fun restored(name: String?, safety: String?) = "MARKER restored"
        override fun deleted(name: String?) = "MARKER deleted"
        override fun pruned(removed: Int?, kept: Int?) = "MARKER pruned"
        override fun verified(name: String?, valid: Boolean?) = "MARKER verified"
        override fun commandFailed() = "MARKER command failed"
        override fun done() = "MARKER done"
        override fun readFailed() = "MARKER read failed"
        override fun phase(phase: com.termux.app.domain.backup.BackupPhase) = "MARKER phase"
    }

    private class FakeProvisioner(private val result: ProvisionResult) : BackupProvisioner {
        val forceCalls = mutableListOf<Boolean>()

        override fun provision(force: Boolean): ProvisionResult {
            forceCalls += force
            return result
        }
    }

    private inner class FakeRunner(
        private val transcripts: Map<String, String> = emptyMap(),
        private val refuse: String? = null,
        private val exit: Int = 0,
        private val fixedTranscript: String? = null,
        private val startError: Throwable? = null,
        private val attachState: BackupProgress = BackupProgress(BackupRunState.Idle, emptyList(), null),
    ) : BackupSessionRunner {

        private val mutableState = MutableStateFlow(
            BackupProgress(BackupRunState.Idle, emptyList(), null),
        )
        override val state: StateFlow<BackupProgress> = mutableState
        private var pending: String? = null

        /** Runs inside `awaitResult`, so a test can act while the command is in flight. */
        var duringRun: (() -> Unit)? = null
        var onCancel: (() -> Unit)? = null

        var startCount = 0
        var listCount = 0
        var statusCount = 0
        var lastCommand: BackupCommand? = null
        val commands = mutableListOf<BackupCommand>()

        override fun start(
            command: BackupCommand,
            releaseSession: (TerminalSession) -> Unit,
            startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
        ): StartResult {
            startError?.let { throw it }
            startCount++
            lastCommand = command
            commands += command
            when (command.subcommand) {
                "list" -> listCount++
                "status" -> statusCount++
            }
            refuse?.let { return StartResult.Refused(it) }
            pending = fixedTranscript ?: transcripts[command.subcommand]
            mutableState.value = BackupProgress(BackupRunState.Running(command.subcommand, null, null), emptyList(), null)
            return StartResult.Started
        }

        override fun refresh(): BackupProgress {
            val progress = BackupProgress(
                BackupRunState.Finished(lastCommand?.subcommand ?: "", exit, exit == 0),
                emptyList(),
                null,
            )
            mutableState.value = progress
            return progress
        }

        override fun attach(): BackupProgress {
            mutableState.value = attachState
            return attachState
        }

        override fun cancel() {
            onCancel?.invoke()
            mutableState.value = mutableState.value.copy(state = BackupRunState.Interrupted)
        }

        override suspend fun awaitResult(timeoutMs: Long): String? {
            duringRun?.invoke()
            return pending
        }

        override fun sweepStaleLock() = Unit

        /** Last command issued by the user, ignoring the status/list reloads. */
        fun issued(): BackupCommand? = commands.lastOrNull {
            it !is BackupCommand.Status && it !is BackupCommand.ListBackups
        }
    }

    private companion object {
        const val ENTRY_NAME = "termux_backup_x"
    }
}
