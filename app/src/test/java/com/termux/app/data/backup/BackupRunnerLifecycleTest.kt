package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupCommand
import com.termux.terminal.TerminalSession
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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

/**
 * Drives the two lifecycle seams [BackupRunner] gained: the await that must abandon its wait when
 * the caller is cancelled, and [BackupRunner.close] that must leave no poller behind.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupRunnerLifecycleTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var scriptPath: File

    @Before
    fun setUp() {
        dir = temp.newFolder("config")
        scriptPath = File(dir, "termux-backup")
    }

    @Test
    fun cancellingTheCallerStopsTheAwait() = runBlocking {
        val runner = BackupRunner(dir, scriptPath, pidAlive = { true }, pidStart = { "100" })
        // The fake session never reports its finish, so the await has no result to return.
        runner.start(BackupCommand.Backup(null, "gz", null, false, true, true)) { _, client ->
            startedSession(client)
        }

        val job = launch { runner.awaitResult(3_600_000) }
        yield()
        assertTrue("the await should still be waiting", job.isActive)

        withTimeout(2_000) { job.cancelAndJoin() }

        assertTrue(job.isCancelled)
        runner.cancel()
    }

    @Test
    fun closeStopsThePoller() {
        val scope = CoroutineScope(SupervisorJob())
        val runner = BackupRunner(dir, scriptPath, pidAlive = { true }, pidStart = { "100" }, scope = scope)
        runner.start(BackupCommand.Backup(null, "gz", null, false, true, true)) { _, client ->
            startedSession(client)
        }
        val poller: Job = scope.coroutineContext.job.children.single()
        assertTrue("the poller should be running before close", poller.isActive)

        runner.close()

        assertTrue("close should cancel the poller", poller.isCancelled)
        runner.cancel()
    }

    /** A session whose shell pid is already known, so the runner does not wait for a real pty. */
    private fun startedSession(client: BackupSessionClient): TerminalSession {
        client.setTerminalShellPid(clientSession, 4242)
        return clientSession
    }

    private val clientSession by lazy {
        TerminalSession("/bin/sh", dir.path, emptyArray(), emptyArray(), 100, BackupSessionClient())
    }
}
