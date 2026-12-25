package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupRunState
import com.termux.shared.termux.TermuxConstants
import com.termux.terminal.TerminalSession
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class BackupRunnerTest {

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

    private fun runner(
        alive: (Int) -> Boolean = { false },
        start: (Int) -> String? = { "100" },
        signal: (Int) -> Unit = {},
        write: (Int, ByteArray) -> Boolean = { _, _ -> false },
        scope: CoroutineScope = CoroutineScope(SupervisorJob()),
    ) = BackupRunner(dir, pythonPath, scriptPath, alive, start, signal, write, scope)

    @Test
    fun `stale lock is cleared and corrupt lock is stale`() {
        File(dir, "run.lock").writeText("""{"command":"backup","pid":4242,"started_at":"t"}""")
        runner().sweepStaleLock()
        assertFalse(File(dir, "run.lock").exists())

        File(dir, "run.lock").writeText("garbage")
        runner(alive = { true }).sweepStaleLock()
        assertFalse(File(dir, "run.lock").exists())
    }

    @Test
    fun `live lock refuses a second start`() {
        File(dir, "run.lock").writeText("""{"command":"backup","pid":4242,"started_at":"t"}""")
        var dispatched = false
        assertEquals(
            StartResult.Refused("A backup is already running"),
            runner(alive = { true }).start(BackupCommand.ListBackups) { _, _ ->
                dispatched = true
                null
            },
        )
        assertFalse(dispatched)
    }

    @Test
    fun `dispatch redirects events and runs python script with command argv`() {
        var executable: String? = null
        var arguments: List<String>? = null
        val result = runner().start(BackupCommand.Backup("pre-upgrade")) { command, _ ->
            executable = command.executable
            arguments = command.getArguments()?.toList()
            null
        }
        assertTrue(result is StartResult.Failed)
        val bash = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "bash").absolutePath
        assertEquals(bash, executable)
        assertEquals(
            listOf(
                "-c", "events=\"\$1\"; shift; exec \"\$@\" > \"\$events\"", "_",
                File(dir, "events.jsonl").path, pythonPath.path, scriptPath.path,
                "backup", "--label", "pre-upgrade", "--json-events",
            ),
            arguments,
        )
        assertFalse(File(dir, "run.lock").exists())
    }

    @Test
    fun `start clears previous events and records python pid`() {
        File(dir, "events.jsonl").writeText("""{"v":2,"event":"result","ok":true}""")
        val runner = runner(alive = { true }, start = { "100" })
        val result = runner.start(BackupCommand.Backup(null)) { _, client -> startedSession(client) }
        assertEquals(StartResult.Started, result)
        assertFalse(File(dir, "events.jsonl").exists())
        assertTrue(File(dir, "run.lock").readText().contains("\"pid\":4242"))
        assertTrue(File(dir, "run.lock").readText().contains("\"command\":\"backup\""))
        runner.cancel()
    }

    @Test
    fun `refresh parses v2 events and maps dead running pid to interrupted`() {
        File(dir, "events.jsonl").writeText(
            """{"v":2,"event":"start","command":"delete","name":"x","storage":"local"}""" + "\n" +
                """{"v":2,"event":"result","ok":true,"command":"delete","name":"x","storage":"local","deleted":true}""",
        )
        val done = runner().refresh()
        assertEquals(BackupRunState.Finished("delete", 0, true), done.state)

        File(dir, "events.jsonl").writeText(
            """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""" + "\n" +
                """{"v":2,"event":"plan","name":"x","date":"","label":"","storage":"local","versions":{"backup":"1.4.0","current":"1.4.0"},"packages":0,"diff_available":false,"archives":[],"size":0,"checksums":"pending"}""",
        )
        File(dir, "run.lock").writeText("""{"command":"restore","pid":4242,"started_at":"t"}""")
        val interrupted = runner(alive = { false }).refresh()
        assertEquals(BackupRunState.Interrupted, interrupted.state)

        File(dir, "events.jsonl").writeText("""{"v":3,"event":"start"}""")
        assertEquals(BackupRunState.Unsupported(3), runner().refresh().state)

        File(dir, "run.lock").delete()
        File(dir, "events.jsonl").writeText(
            """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""" + "\n" +
                """{"v":2,"event":"plan","name":"x","date":"","label":"","storage":"local","versions":{"backup":"1.4.0","current":"1.4.0"},"packages":0,"diff_available":false,"archives":[],"size":0,"checksums":"pending"}""",
        )
        assertEquals(BackupRunState.Interrupted, runner().refresh().state)
    }

    @Test
    fun `sendConfirmation writes allowed json line to attached hidden session`() {
        File(dir, "run.lock").writeText("""{"command":"restore","pid":4242,"started_at":"t"}""")
        val writes = mutableListOf<Pair<Int, String>>()
        val runner = runner(alive = { true }, write = { pid, bytes ->
            writes += pid to bytes.toString(Charsets.UTF_8)
            true
        })

        assertTrue(runner.sendConfirmation("RESTORE"))
        assertTrue(runner.sendConfirmation("AUTORUN"))
        assertTrue(runner.sendConfirmation("CANCEL"))
        assertFalse(runner.sendConfirmation("rm -rf"))
        assertEquals(
            listOf(
                4242 to "{\"confirm\":\"RESTORE\"}\n",
                4242 to "{\"confirm\":\"AUTORUN\"}\n",
                4242 to "{\"confirm\":\"CANCEL\"}\n",
            ),
            writes,
        )
    }

    @Test
    fun `sendConfirmation is false without a live lock and owned session writes`() {
        assertFalse(runner().sendConfirmation("RESTORE"))

        val runner = runner(alive = { true }, start = { "100" })
        runner.start(BackupCommand.Restore("x")) { _, client -> startedSession(client) }
        assertEquals(true, runner.sendConfirmation("RESTORE"))
        runner.cancel()
    }

    @Test
    fun `cancel signals the process group for owned and attached runs`() {
        val signalledAttached = mutableListOf<Int>()
        File(dir, "run.lock").writeText("""{"command":"backup","pid":4242,"started_at":"t"}""")
        val attached = runner(alive = { true }, signal = { signalledAttached += it })
        attached.cancel()
        assertEquals(listOf(4242), signalledAttached)

        val signalledOwned = mutableListOf<Int>()
        val owned = runner(alive = { true }, start = { "100" }, signal = { signalledOwned += it })
        owned.start(BackupCommand.Backup(null)) { _, client -> startedSession(client) }
        owned.cancel()
        assertEquals(listOf(4242), signalledOwned)
    }

    @Test
    fun `dependency install runs pkg and pip in a locked hidden session`() {
        var arguments: List<String>? = null
        val runner = runner(alive = { true }, start = { "100" })
        val result = runner.startDependencyInstall { command, client ->
            arguments = command.getArguments()?.toList()
            startedSession(client)
        }
        assertEquals(StartResult.Started, result)
        assertEquals(
            listOf("-c", "pkg install -y python python-pip && python3 -m pip install rich"),
            arguments,
        )
        assertTrue(File(dir, "run.lock").readText().contains("install-dependencies"))
        runner.cancel()
    }

    @Test
    fun `exitStatus reads the finished client status and finish clears cancel ownership`() {
        File(dir, "events.jsonl").writeText("")
        lateinit var startedClient: BackupSessionClient
        val runner = runner(alive = { true }, start = { "100" })
        runner.start(BackupCommand.Backup(null)) { _, client ->
            startedClient = client
            startedSession(client)
        }
        assertNull(runner.exitStatus())
        assertTrue(runner.canCancel())

        startedClient.onSessionFinished(clientSession)
        val deadline = System.currentTimeMillis() + 3_000
        while (System.currentTimeMillis() < deadline && runner.ownsRun()) Thread.sleep(20)

        assertEquals(clientSession.exitStatus, runner.exitStatus())
        assertFalse(runner.ownsRun())
        assertFalse(runner.canCancel())
    }

    @Test
    fun `keepsPolling keeps owned run until session finishes and attached only while running`() {
        assertTrue(BackupRunner.keepsPolling(true, false, BackupRunState.Finished("b", 0, true)))
        assertFalse(BackupRunner.keepsPolling(true, true, BackupRunState.Running("b", null)))
        assertTrue(BackupRunner.keepsPolling(false, false, BackupRunState.Running("b", null)))
        assertFalse(BackupRunner.keepsPolling(false, false, BackupRunState.Finished("b", 0, true)))
        assertFalse(BackupRunner.keepsPolling(false, false, BackupRunState.Interrupted))
    }

    private fun startedSession(client: BackupSessionClient): TerminalSession {
        client.setTerminalShellPid(clientSession, 4242)
        return clientSession
    }

    private val clientSession by lazy {
        TerminalSession("/bin/sh", dir.path, emptyArray(), emptyArray(), 100, BackupSessionClient())
    }
}
