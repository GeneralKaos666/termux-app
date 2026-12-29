package com.termux.app.ui.backup

import com.termux.app.data.backup.BackupDependencyChecker
import com.termux.app.data.backup.BackupProvisioner
import com.termux.app.data.backup.BackupScriptProvisioner
import com.termux.app.data.backup.BackupSessionClient
import com.termux.app.data.backup.BackupSessionRunner
import com.termux.app.data.backup.BackupSnapshotReader
import com.termux.app.data.backup.BackupSyncConfig
import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.data.backup.StartResult
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupError
import com.termux.app.domain.backup.BackupList
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupResult
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.BackupStage
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.ConfirmationGate
import com.termux.app.domain.backup.RestorePlan
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.terminal.TerminalSession
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupViewModelTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val entry = BackupEntry("termux_backup_1", "2026-12-10T07:00:04", 10, 2)

    private fun plan() = RestorePlan(
        "termux_backup_1", "2026-12-10T07:00:04", "pre", "local", 2, 1, 1, 0, true, 10, "1.4.0", "1.4.0",
    )

    private fun executable(name: String): File {
        val file = File(temp.root, name)
        file.writeText("#!/bin/sh\n")
        Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rwx------"))
        return file
    }

    private class FakeSnapshot(
        private val config: BackupSyncConfig,
        private val statusFactory: (Int) -> BackupStatus,
        private val entries: List<BackupEntry> = emptyList(),
        private val isLocal: Boolean = config.storage == "local",
        var onList: (() -> Unit)? = null,
    ) : BackupSnapshotReader(File("/unused"), File("/unused/config.json"), File("/unused/home"), { 0L }) {
        var failReads = 0
        var statusCalls = 0
        var listCalls = 0

        override fun config(): BackupSyncConfig = config

        override fun list(): BackupList? {
            listCalls++
            onList?.invoke()
            if (failReads > 0) {
                failReads--
                throw IllegalStateException("read error")
            }
            return if (isLocal) BackupList(config.localPath.path, entries) else null
        }

        override fun status(backups: Int): BackupStatus {
            statusCalls++
            if (failReads > 0) {
                failReads--
                throw IllegalStateException("read error")
            }
            return statusFactory(backups)
        }
    }

    private fun localConfig(root: File) = BackupSyncConfig("local", root, "", "", "", "gz", 5)

    private fun localStatus(backups: Int, root: File = File("/unused")) = BackupStatus(
        backend = "local", target = root.path, writable = true, storageAccess = true,
        backups = backups, compression = "gz", keep = 5, freeSpaceBytes = 100L,
    )

    private inner class FakeRunner(
        private val responses: Map<String, BackupProgress> = emptyMap(),
        var sendOk: Boolean = true,
        var installStarted: StartResult = StartResult.Started,
        var installExit: Int? = 0,
        var installTranscript: String? = "install ok",
        var commandExit: Int? = 0,
        var commandTranscript: String? = null,
    ) : BackupSessionRunner {
        private val mutable = MutableStateFlow(BackupProgress.EMPTY)
        override val state: StateFlow<BackupProgress> = mutable
        var current = BackupProgress.EMPTY
            set(value) {
                field = value
                mutable.value = value
            }
        var lastInstall = false
        val commands = mutableListOf<BackupCommand>()
        val sent = mutableListOf<String>()
        var startCount = 0
        var installCount = 0
        var cancelCount = 0

        fun publish(progress: BackupProgress) {
            current = progress
        }

        override fun refresh(): BackupProgress {
            mutable.value = current
            return current
        }

        override fun attach(): BackupProgress {
            mutable.value = current
            return current
        }

        override fun start(
            command: BackupCommand,
            releaseSession: (TerminalSession) -> Unit,
            startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
        ): StartResult {
            startCount++
            lastInstall = false
            commands += command
            current = responses[command.subcommand] ?: BackupProgress.EMPTY
            return StartResult.Started
        }

        override fun cancel() {
            cancelCount++
            mutable.value = BackupProgress(BackupRunState.Interrupted)
        }

        override fun sweepStaleLock() = Unit

        override suspend fun awaitResult(timeoutMs: Long): String? =
            if (lastInstall) installTranscript else commandTranscript

        override fun sendConfirmation(token: String): Boolean {
            if (!sendOk) return false
            sent += token
            return true
        }

        override fun exitStatus(): Int? = if (lastInstall) installExit else commandExit

        override fun startDependencyInstall(
            releaseSession: (TerminalSession) -> Unit,
            startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
        ): StartResult {
            installCount++
            lastInstall = true
            return installStarted
        }
    }

    private inner class SocketAsync {
        private val queued = ArrayDeque<suspend () -> Unit>()

        fun accept(block: suspend () -> Unit) {
            queued.add(block)
        }

        fun flush() {
            while (queued.isNotEmpty()) runBlocking { queued.removeFirst()() }
        }

        fun flushLast() {
            val block = queued.removeLastOrNull() ?: return
            runBlocking { block() }
        }

        fun clear() = queued.clear()
    }

    private inner class FakeProvisioner(private val result: ProvisionResult = ProvisionResult.UpToDate) : BackupProvisioner {
        val forceCalls = mutableListOf<Boolean>()
        override fun provision(force: Boolean): ProvisionResult {
            forceCalls += force
            return result
        }
    }

    private fun viewModel(
        snapshot: BackupSnapshotReader,
        runner: BackupSessionRunner,
        checker: BackupDependencyChecker,
        async: SocketAsync,
        provisioner: BackupProvisioner = FakeProvisioner(),
        strings: BackupStrings = FakeStrings(),
    ) = BackupViewModel(
        provisioner = provisioner,
        snapshot = snapshot,
        dependencies = checker,
        runner = runner,
        startSession = { _, _ -> null },
        async = { async.accept(it) },
        strings = strings,
    )

    private fun readyChecker() = BackupDependencyChecker(executable("python-ready")) { true }

    private class FakeStrings : BackupStrings {
        override fun transferRunning() = "MARKER transfer running"
        override fun created(name: String?, size: String?, packages: Int?) = "MARKER created $name"
        override fun restored(name: String?) = "MARKER restored $name"
        override fun restoredPartial(name: String?, packagesFailed: Int, archivesFailed: Int) =
            "MARKER partial $name $packagesFailed $archivesFailed"
        override fun deleted(name: String?) = "MARKER deleted $name"
        override fun commandFailed() = "MARKER command failed"
        override fun done() = "MARKER done"
        override fun readFailed() = "MARKER read failed"
        override fun unsupportedProtocol(version: Int) = "MARKER unsupported $version"
        override fun phase(stage: BackupStage) = "MARKER phase ${stage.wire}"
    }

    @Test
    fun `open loads local entries status and ready dependencies`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        val async = SocketAsync()
        val runner = FakeRunner()
        val vm = viewModel(snapshot, runner, readyChecker(), async)

        vm.open()
        async.flush()

        assertEquals(ProvisionResult.UpToDate, vm.state.value.provision)
        assertEquals(1, vm.state.value.entries.size)
        assertEquals(temp.root.path, vm.state.value.status?.target)
        assertEquals(DependencyStatus.Ready, vm.state.value.dependency)
        assertFalse(vm.state.value.loading)
        assertFalse(vm.state.value.busy)
        assertEquals(0, runner.startCount)
    }

    @Test
    fun `missing dependency keeps local list and blocks CLI actions`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        val async = SocketAsync()
        val runner = FakeRunner()
        val checker = BackupDependencyChecker(File(temp.root, "missing-python")) { true }
        val vm = viewModel(snapshot, runner, checker, async)

        vm.open()
        async.flush()

        assertEquals(DependencyStatus.MissingPython, vm.state.value.dependency)
        assertEquals(1, vm.state.value.entries.size)
        vm.start(BackupCommand.Backup(null))
        async.flush()
        assertEquals(0, runner.startCount)
    }

    @Test
    fun `install dependencies re-probes and reloads`() {
        var fakeProbe = true
        val python = File(temp.root, "python")
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        val async = SocketAsync()
        val runner = FakeRunner()
        val checker = BackupDependencyChecker(python) { fakeProbe }
        val vm = viewModel(snapshot, runner, checker, async)
        vm.open()
        async.flush()
        assertEquals(DependencyStatus.MissingPython, vm.state.value.dependency)

        Files.write(python.toPath(), byteArrayOf(1))
        Files.setPosixFilePermissions(python.toPath(), PosixFilePermissions.fromString("rwx------"))
        vm.onInstallDependencies()
        assertTrue(vm.state.value.installingDependencies)
        async.flush()

        assertFalse(vm.state.value.busy)
        assertFalse(vm.state.value.installingDependencies)
        assertEquals(DependencyStatus.Ready, vm.state.value.dependency)
        assertEquals(1, runner.installCount)
    }

    @Test
    fun `install failure clears busy and reports transcript error`() {
        val async = SocketAsync()
        val runner = FakeRunner(installExit = 1, installTranscript = "MARKER install failed\n")
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val checker = BackupDependencyChecker(File(temp.root, "missing-python")) { true }
        val vm = viewModel(snapshot, runner, checker, async)
        vm.open()
        async.flush()

        vm.onInstallDependencies()
        async.flush()

        assertEquals("MARKER install failed", vm.state.value.message)
        assertFalse(vm.state.value.busy)
        assertFalse(vm.state.value.installingDependencies)
        assertEquals(DependencyStatus.MissingPython, vm.state.value.dependency)
    }

    @Test
    fun `backup result creates summary without automatic verify`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        val async = SocketAsync()
        val runner = FakeRunner(
            responses = mapOf(
                "backup" to BackupProgress(
                    BackupRunState.Finished("backup", 0, true),
                    result = BackupResult(name = "termux_backup_2", sizeBytes = 12, packages = 3),
                ),
            ),
        )
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        vm.start(BackupCommand.Backup("pre"))
        async.flush()

        assertEquals(RunResult.Success("MARKER created termux_backup_2"), vm.state.value.result)
        assertEquals(listOf("backup"), runner.commands.map { it.subcommand })
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `restore plan gate opens once and confirm sends RESTORE`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        val async = SocketAsync()
        val planProgress = BackupProgress(
            BackupRunState.Running("restore", BackupStage.VERIFY),
            plan = plan(),
            pendingGate = ConfirmationGate.RESTORE,
        )
        val runner = FakeRunner(
            responses = mapOf(
                "restore" to BackupProgress(
                    BackupRunState.Finished("restore", 0, true),
                    result = BackupResult(name = "termux_backup_1", packages = 2, packagesInstalled = 2, restartRequired = true),
                ),
            ),
        )
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        vm.start(BackupCommand.Restore(entry.name))
        vm.onProgress(planProgress)
        assertEquals(plan(), vm.state.value.restorePlan)

        vm.onConfirmRestore()
        assertEquals(listOf("RESTORE"), runner.sent)
        assertNull(vm.state.value.restorePlan)

        vm.onProgress(planProgress)
        assertNull(vm.state.value.restorePlan)
        async.flush()
        assertEquals(RunResult.Success("MARKER restored termux_backup_1"), vm.state.value.result)
        assertTrue(vm.state.value.restartRequired)
    }

    @Test
    fun `autorun gate confirms and declines send AUTORUN and CANCEL`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val runner = FakeRunner()
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        val autorunProgress = BackupProgress(
            BackupRunState.Running("restore", BackupStage.VERIFY),
            autorunFiles = listOf("~/.bashrc", "\$PREFIX/etc/profile"),
            pendingGate = ConfirmationGate.AUTORUN,
        )
        vm.start(BackupCommand.Restore(entry.name))
        vm.onProgress(autorunProgress)
        assertEquals(listOf("~/.bashrc", "\$PREFIX/etc/profile"), vm.state.value.autorunFiles)
        vm.onConfirmAutorun()
        assertEquals(listOf("AUTORUN"), runner.sent)
        assertNull(vm.state.value.autorunFiles)

        val runner2 = FakeRunner()
        val vm2 = viewModel(snapshot, runner2, readyChecker(), async)
        vm2.open()
        async.flush()
        vm2.start(BackupCommand.Restore(entry.name))
        vm2.onProgress(autorunProgress)
        vm2.onDeclineAutorun()
        assertEquals(listOf("CANCEL"), runner2.sent)
        assertNull(vm2.state.value.autorunFiles)
    }

    @Test
    fun `confirmation write failure reports error and keeps dialog`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val runner = FakeRunner(sendOk = false)
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        val planProgress = BackupProgress(
            BackupRunState.Running("restore", BackupStage.VERIFY),
            plan = plan(),
            pendingGate = ConfirmationGate.RESTORE,
        )
        vm.start(BackupCommand.Restore(entry.name))
        vm.onProgress(planProgress)
        vm.onConfirmRestore()

        assertEquals("MARKER command failed", vm.state.value.message)
        assertNotNull(vm.state.value.restorePlan)
    }

    @Test
    fun `declined restore is cancelled and partial warnings requests restart`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val runner = FakeRunner()
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        vm.onProgress(
            BackupProgress(
                BackupRunState.Finished("restore", 0, false, cancelled = true),
                cancelledReason = "declined",
            ),
        )
        assertEquals(RunResult.Cancelled, vm.state.value.result)
        assertFalse(vm.state.value.restartRequired)

        val runner2 = FakeRunner(
            responses = mapOf(
                "restore" to BackupProgress(
                    BackupRunState.Finished("restore", 0, true),
                    result = BackupResult(
                        name = "termux_backup_1", packages = 2, packagesInstalled = 1,
                        packagesFailed = listOf("pkg-a"), archivesFailed = listOf("usr_etc.tar.gz"),
                        warnings = true, restartRequired = true,
                    ),
                ),
            ),
        )
        val vm2 = viewModel(snapshot, runner2, readyChecker(), async)
        vm2.open()
        async.flush()
        vm2.start(BackupCommand.Restore(entry.name))
        async.flush()
        assertEquals(RunResult.Partial("MARKER partial termux_backup_1 1 1"), vm2.state.value.result)
        assertTrue(vm2.state.value.restartRequired)
    }

    @Test
    fun `error and unsupported protocol become failure results`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val runner = FakeRunner(
            responses = mapOf(
                "delete" to BackupProgress(
                    BackupRunState.Finished("delete", 1, false),
                    error = BackupError("Upload failed", "Check token", 1),
                ),
                "backup" to BackupProgress(BackupRunState.Unsupported(3)),
            ),
        )
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        vm.start(BackupCommand.Delete("x"))
        async.flush()
        assertEquals(RunResult.Failure(1, "Upload failed Check token"), vm.state.value.result)

        vm.start(BackupCommand.Backup(null))
        async.flush()
        assertEquals(RunResult.Failure(2, "MARKER unsupported 3"), vm.state.value.result)
    }

    @Test
    fun `remote backend lists through CLI and has no local fields`() {
        val cfg = BackupSyncConfig("github", File(temp.root, "termux-backups"), "", "me/backups", "main", "gz", 5)
        val remoteStatus = BackupStatus("github", "me/backups (main)", null, null, 1, "gz", 5, null)
        val snapshot = FakeSnapshot(cfg, { remoteStatus }, entries = emptyList(), isLocal = false)
        val async = SocketAsync()
        val runner = FakeRunner(
            responses = mapOf(
                "list" to BackupProgress(
                    BackupRunState.Finished("", 0, true),
                    entries = listOf(entry),
                    result = BackupResult(count = 1),
                ),
            ),
        )
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        assertEquals(listOf(entry), vm.state.value.entries)
        assertEquals("github", vm.state.value.status?.backend)
        assertNull(vm.state.value.status?.freeSpaceBytes)
        assertEquals(listOf("list"), runner.commands.map { it.subcommand })
    }

    @Test
    fun `read failure is reported and retry reloads`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        snapshot.failReads = 1
        val async = SocketAsync()
        val vm = viewModel(snapshot, FakeRunner(), readyChecker(), async)

        vm.open()
        async.flush()
        assertEquals("MARKER read failed", vm.state.value.message)
        assertNull(vm.state.value.status)

        vm.retry()
        async.flush()
        assertNull(vm.state.value.message)
        assertNotNull(vm.state.value.status)
    }

    @Test
    fun `open attaches pending restore gate once and confirm reaches attached session`() {
        val plan = plan()
        val gate = BackupProgress(
            BackupRunState.Running("restore", BackupStage.VERIFY),
            plan = plan,
            pendingGate = ConfirmationGate.RESTORE,
        )
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val runner = FakeRunner()
        runner.current = gate
        val vm = viewModel(snapshot, runner, readyChecker(), async)

        vm.open()
        async.flush()

        assertEquals(plan, vm.state.value.restorePlan)
        assertTrue(vm.state.value.busy)
        vm.onConfirmRestore()
        assertEquals(listOf("RESTORE"), runner.sent)
        assertNull(vm.state.value.restorePlan)
        vm.onProgress(gate)
        assertNull(vm.state.value.restorePlan)
    }

    @Test
    fun `open does not overwrite a terminal snapshot emitted while loading`() {
        val plan = plan()
        val gate = BackupProgress(
            BackupRunState.Running("restore", BackupStage.VERIFY),
            plan = plan,
            pendingGate = ConfirmationGate.RESTORE,
        )
        val interrupted = BackupProgress(BackupRunState.Interrupted)
        lateinit var runner: FakeRunner
        val snapshot = FakeSnapshot(
            localConfig(temp.root), { localStatus(it, temp.root) },
            onList = { runner.publish(interrupted) },
        )
        val async = SocketAsync()
        runner = FakeRunner()
        runner.current = gate
        val vm = viewModel(snapshot, runner, readyChecker(), async)

        vm.open()
        async.flush()

        assertEquals(interrupted, vm.state.value.run)
        assertNull(vm.state.value.restorePlan)
        assertFalse(vm.state.value.busy)
        assertEquals(RunResult.Failure(1, "MARKER command failed"), vm.state.value.result)
    }

    @Test
    fun `interrupted running gate clears dialog and becomes failure`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val vm = viewModel(snapshot, FakeRunner(), readyChecker(), async)
        vm.open()
        async.flush()
        val gate = BackupProgress(
            BackupRunState.Running("restore", BackupStage.VERIFY),
            plan = plan(),
            pendingGate = ConfirmationGate.RESTORE,
        )
        vm.start(BackupCommand.Restore(entry.name))
        vm.onProgress(gate)
        assertNotNull(vm.state.value.restorePlan)

        vm.onProgress(BackupProgress(BackupRunState.Interrupted))

        assertNull(vm.state.value.restorePlan)
        assertFalse(vm.state.value.busy)
        assertEquals(RunResult.Failure(1, "MARKER command failed"), vm.state.value.result)
    }

    @Test
    fun `reattaching a terminal failure keeps it in the result card only`() {
        val gate = BackupProgress(
            BackupRunState.Running("restore", BackupStage.VERIFY),
            plan = plan(),
            pendingGate = ConfirmationGate.RESTORE,
        )
        val interrupted = BackupProgress(BackupRunState.Interrupted)
        lateinit var runner: FakeRunner
        val snapshot = FakeSnapshot(
            localConfig(temp.root), { localStatus(it, temp.root) },
            onList = { runner.publish(interrupted) },
        )
        val async = SocketAsync()
        runner = FakeRunner()
        runner.current = gate
        val vm = viewModel(snapshot, runner, readyChecker(), async)

        vm.open()
        async.flush()

        assertEquals(RunResult.Failure(1, "MARKER command failed"), vm.state.value.result)
        assertNull("attached failure must not be repeated above the result card", vm.state.value.message)
    }

    @Test
    fun `attached terminal failure clears a stale message`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val vm = viewModel(snapshot, FakeRunner(), readyChecker(), async)
        vm.open()
        async.flush()

        vm.onProgress(BackupProgress(BackupRunState.Interrupted))

        assertEquals(RunResult.Failure(1, "MARKER command failed"), vm.state.value.result)
        assertNull("failure is shown by the result card only", vm.state.value.message)
    }

    @Test
    fun `attached terminal restore finish reloads entries and lists once more`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        val async = SocketAsync()
        val vm = viewModel(snapshot, FakeRunner(), readyChecker(), async)
        vm.open()
        async.flush()
        val before = snapshot.listCalls

        vm.onProgress(
            BackupProgress(
                BackupRunState.Finished("restore", 0, true),
                result = BackupResult(name = "termux_backup_1", restartRequired = true),
            ),
        )
        async.flush()

        assertEquals(RunResult.Success("MARKER restored termux_backup_1"), vm.state.value.result)
        assertTrue(vm.state.value.restartRequired)
        assertTrue(snapshot.listCalls > before)
    }

    @Test
    fun `remote list is blocked when dependencies are missing`() {
        val cfg = BackupSyncConfig("github", File(temp.root, "termux-backups"), "", "me/backups", "main", "gz", 5)
        val remoteStatus = BackupStatus("github", "me/backups (main)", null, null, 0, "gz", 5, null)
        val snapshot = FakeSnapshot(cfg, { remoteStatus }, isLocal = false)
        val async = SocketAsync()
        val runner = FakeRunner()
        val vm = viewModel(
            snapshot, runner,
            BackupDependencyChecker(File(temp.root, "missing-python")) { true },
            async,
        )
        vm.open()
        async.flush()

        assertEquals(DependencyStatus.MissingPython, vm.state.value.dependency)
        assertEquals(0, runner.startCount)
        assertTrue(vm.state.value.entries.isEmpty())
        assertEquals("github", vm.state.value.status?.backend)
    }

    @Test
    fun `cancelling dependency install clears busy and re-probes`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val runner = FakeRunner()
        val checker = BackupDependencyChecker(File(temp.root, "missing-python")) { true }
        val vm = viewModel(snapshot, runner, checker, async)
        vm.open()
        async.flush()

        vm.onInstallDependencies()
        assertTrue(vm.state.value.installingDependencies)
        assertTrue(vm.state.value.busy)
        vm.cancel()
        assertFalse(vm.state.value.installingDependencies)
        async.flushLast()

        assertFalse(vm.state.value.busy)
        assertFalse(vm.state.value.installingDependencies)
        assertEquals(1, runner.cancelCount)
        assertEquals(DependencyStatus.MissingPython, vm.state.value.dependency)
        async.clear()
    }

    @Test
    fun `crashed process without terminal event reports session exit status`() {
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) })
        val async = SocketAsync()
        val runner = FakeRunner(commandExit = 7, commandTranscript = "MARKER crash\n")
        val vm = viewModel(snapshot, runner, readyChecker(), async)
        vm.open()
        async.flush()

        vm.start(BackupCommand.Backup(null))
        async.flush()

        assertEquals(RunResult.Failure(7, "MARKER crash"), vm.state.value.result)
    }

    @Test
    fun `remote list error event is reported`() {
        val cfg = BackupSyncConfig("github", File(temp.root, "termux-backups"), "", "me/backups", "main", "gz", 5)
        val remoteStatus = BackupStatus("github", "me/backups (main)", null, null, 0, "gz", 5, null)
        val snapshot = FakeSnapshot(cfg, { remoteStatus }, isLocal = false)
        val async = SocketAsync()
        val runner = FakeRunner(
            responses = mapOf(
                "list" to BackupProgress(
                    BackupRunState.Finished("", 1, false),
                    error = BackupError("Auth failed", "Check token", 1),
                ),
            ),
        )
        val vm = viewModel(snapshot, runner, readyChecker(), async)

        vm.open()
        async.flush()

        assertEquals("Auth failed Check token", vm.state.value.message)
        assertTrue(vm.state.value.messageIsError)
    }

    @Test
    fun `reinstall script forces provisioning`() {
        val provisioner = FakeProvisioner()
        val snapshot = FakeSnapshot(localConfig(temp.root), { localStatus(it, temp.root) }, listOf(entry))
        val async = SocketAsync()
        val vm = viewModel(snapshot, FakeRunner(), readyChecker(), async, provisioner)
        vm.open()
        async.flush()

        vm.reinstallScript()
        assertTrue(vm.state.value.reinstallingScript)
        assertEquals(BackupLeavePrompt.REINSTALL_SCRIPT, backupLeavePrompt(vm.state.value))
        async.flush()

        assertEquals(listOf(false, true), provisioner.forceCalls)
        assertFalse(vm.state.value.reinstallingScript)
        assertEquals(BackupLeavePrompt.NONE, backupLeavePrompt(vm.state.value))
    }
}
