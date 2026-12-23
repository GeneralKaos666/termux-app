package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupCommand
import com.termux.terminal.TerminalSession
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupRunnerLifecycleTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var pythonPath: File
    private lateinit var scriptPath: File

    @Before
    fun setUp() {
        dir = temp.newFolder("config")
        pythonPath = File(dir, "python3")
        scriptPath = File(dir, "termux-sync.py")
    }

    private fun runner(scope: CoroutineScope = CoroutineScope(SupervisorJob())) =
        BackupRunner(dir, pythonPath, scriptPath, { true }, { "100" }, {}, { _, _ -> false }, scope)

    @Test
    fun cancellingTheCallerStopsTheAwait() = runBlocking {
        val runner = runner()
        runner.start(BackupCommand.Backup(null)) { _, client -> startedSession(client) }

        val job = launch { runner.awaitResult(3_600_000) }
        yield()
        assertTrue(job.isActive)
        withTimeout(2_000) { job.cancelAndJoin() }
        assertTrue(job.isCancelled)
        runner.cancel()
    }

    @Test
    fun closeStopsThePoller() {
        val scope = CoroutineScope(SupervisorJob())
        val runner = runner(scope)
        runner.start(BackupCommand.Backup(null)) { _, client -> startedSession(client) }
        val poller = scope.coroutineContext.job.children.single()
        assertTrue(poller.isActive)
        runner.close()
        assertTrue(poller.isCancelled)
        runner.cancel()
    }

    private fun startedSession(client: BackupSessionClient): TerminalSession {
        client.setTerminalShellPid(clientSession, 4242)
        return clientSession
    }

    private val clientSession by lazy {
        TerminalSession("/bin/sh", dir.path, emptyArray(), emptyArray(), 100, BackupSessionClient())
    }
}
