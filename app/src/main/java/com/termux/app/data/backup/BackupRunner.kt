package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupProgressParser
import com.termux.app.domain.backup.BackupRunState
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.shell.TermuxShellManager
import com.termux.terminal.TerminalSession
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Outcome of asking the runner to start a command. */
sealed interface StartResult {
    /** The session started and the lock is held. */
    data object Started : StartResult

    /** Another run holds the lock. */
    data class Refused(val reason: String) : StartResult

    /** The session could not be started. */
    data class Failed(val message: String) : StartResult
}

/** Identity of the run that currently holds the lock. */
data class RunLock(
    val command: String,
    val pid: Int,
    val startedAt: String,
    /** Process start time, so a reused pid is not mistaken for the same run. */
    val startTime: String? = null,
)

/**
 * Starts `termux-sync` in a hidden terminal session, redirecting `--json-events` stdout to
 * `events.jsonl`, holds the single-run lock, and polls the parsed events into [state].
 */
class BackupRunner(
    private val configDir: File,
    private val pythonPath: File,
    private val scriptPath: File,
    private val pidAlive: (Int) -> Boolean = ::defaultPidAlive,
    private val pidStart: (Int) -> String? = ::defaultPidStart,
    private val signalGroup: (Int) -> Unit = ::defaultSignalGroup,
    private val writeToPid: (Int, ByteArray) -> Boolean = { _, _ -> false },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : BackupSessionRunner {

    private val eventsFile: File = File(configDir, "events.jsonl")
    private val lockFile: File = File(configDir, "run.lock")

    private val mutableState = MutableStateFlow(BackupProgressParser.parseFile(eventsFile))
    override val state: StateFlow<BackupProgress> = mutableState.asStateFlow()

    // Read by the polling coroutine on an IO thread and written by start()/cancel() on the caller's.
    @Volatile
    private var session: TerminalSession? = null
    @Volatile
    private var client: BackupSessionClient? = null
    @Volatile
    private var pollJob: Job? = null

    @Volatile
    private var closed = false

    /** True when [attach] found a live lock owned by an earlier screen. */
    @Volatile
    private var attachedRun = false

    /** Exit status and transcript retained after the owned session is cleared on finish. */
    @Volatile
    private var lastExitStatus: Int? = null
    @Volatile
    private var lastTranscript: String? = null

    /** Clears a lock whose pid is dead or whose contents cannot be parsed. */
    override fun sweepStaleLock() {
        val lock = readLock() ?: run {
            if (lockFile.exists()) lockFile.delete()
            return
        }
        if (!isLockLive(lock)) lockFile.delete()
    }

    /**
     * Re-reads the events file for a screen that just opened. When the file shows a run in
     * flight, polling resumes so the screen follows it instead of freezing at the first snapshot.
     */
    override fun attach(): BackupProgress {
        val progress = refresh()
        if (progress.state is BackupRunState.Running) {
            if (readLock() == null) {
                val interrupted = BackupProgress(BackupRunState.Interrupted)
                mutableState.value = interrupted
                attachedRun = false
                return interrupted
            }
            attachedRun = true
            startPolling()
        } else {
            attachedRun = false
        }
        return progress
    }

    /** Re-reads the events file and maps a dead live-looking run to [BackupRunState.Interrupted]. */
    override fun refresh(): BackupProgress {
        val progress = BackupProgressParser.parseFile(eventsFile)
        val state = progress.state
        val resolved = if (state is BackupRunState.Running) {
            val lock = readLock()
            if (lock != null && isLockLive(lock)) {
                progress
            } else {
                val exit = client?.exitStatus ?: lastExitStatus
                if (exit != null) {
                    progress.copy(
                        state = BackupRunState.Finished(state.command, exit, false),
                        pendingGate = null,
                    )
                } else {
                    progress.copy(state = BackupRunState.Interrupted, pendingGate = null)
                }
            }
        } else {
            progress
        }
        mutableState.value = resolved
        return resolved
    }

    /**
     * Starts [command] unless another run holds a live lock.
     */
    @Synchronized
    override fun start(
        command: BackupCommand,
        releaseSession: (TerminalSession) -> Unit,
        startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    ): StartResult {
        readLock()?.let { lock ->
            if (isLockLive(lock)) return StartResult.Refused("A backup is already running")
            lockFile.delete()
        }

        val bash = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "bash").absolutePath
        val arguments = listOf(
            "-c", REDIRECT_SCRIPT, "_", eventsFile.path, pythonPath.path, scriptPath.path,
        ) + command.argv()
        val executionCommand = ExecutionCommand(
            TermuxShellManager.getNextShellId(),
            bash,
            arguments.toTypedArray(),
            null,
            TermuxConstants.TERMUX_HOME_DIR_PATH,
            ExecutionCommand.Runner.TERMINAL_SESSION.getName(),
            false,
        ).apply { shellName = SUBCOMMAND_SHELL_NAME }

        eventsFile.delete()
        writeLock(RunLock(command.subcommand, 0, java.time.Instant.now().toString(), null))

        return startLocked(executionCommand, command.subcommand, releaseSession, startSession)
    }

    override fun startDependencyInstall(
        releaseSession: (TerminalSession) -> Unit,
        startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    ): StartResult {
        synchronized(this) {
            readLock()?.let { lock ->
                if (isLockLive(lock)) return StartResult.Refused("A backup is already running")
                lockFile.delete()
            }
            eventsFile.delete()
            val bash = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "bash").absolutePath
            val executionCommand = ExecutionCommand(
                TermuxShellManager.getNextShellId(),
                bash,
                arrayOf("-c", INSTALL_COMMAND),
                null,
                TermuxConstants.TERMUX_HOME_DIR_PATH,
                ExecutionCommand.Runner.TERMINAL_SESSION.getName(),
                false,
            ).apply { shellName = SUBCOMMAND_SHELL_NAME }

            writeLock(RunLock(INSTALL_COMMAND_NAME, 0, java.time.Instant.now().toString(), null))
            return startLocked(executionCommand, INSTALL_COMMAND_NAME, releaseSession, startSession)
        }
    }

    private fun startLocked(
        executionCommand: ExecutionCommand,
        commandName: String,
        releaseSession: (TerminalSession) -> Unit,
        startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    ): StartResult {
        lastExitStatus = null
        lastTranscript = null
        val newClient = BackupSessionClient()
        val newSession = startSession(executionCommand, newClient)
            ?: run {
                lockFile.delete()
                return StartResult.Failed("Could not start the backup session")
            }
        if (!awaitShellPid(newClient)) {
            newSession.finishIfRunning()
            releaseSession(newSession)
            lockFile.delete()
            return StartResult.Failed("The backup session did not start")
        }

        session = newSession
        client = newClient
        attachedRun = false
        val pid = newClient.shellPid
        writeLock(RunLock(commandName, pid, java.time.Instant.now().toString(), pidStart(pid)))
        startPolling()
        return StartResult.Started
    }

    /** Stops the running command by killing its process group and releases the lock. */
    override fun cancel() {
        if (session == null) {
            val lock = readLock() ?: return
            if (!isLockLive(lock)) {
                lockFile.delete()
                return
            }
            if (lock.pid > 0 && (lock.startTime == null || pidStart(lock.pid) == lock.startTime)) {
                runCatching { signalGroup(lock.pid) }
            }
            eventsFile.delete()
            mutableState.value = mutableState.value.copy(state = BackupRunState.Interrupted, pendingGate = null)
            waitUntilDead(lock.pid)
            if (!pidAlive(lock.pid)) lockFile.delete()
            attachedRun = false
            return
        }
        pollJob?.cancel()
        pollJob = null
        val pid = readLock()?.pid ?: client?.shellPid ?: 0
        val active = client
        eventsFile.delete()
        mutableState.value = mutableState.value.copy(state = BackupRunState.Interrupted, pendingGate = null)
        if (pid > 0) runCatching { signalGroup(pid) }
        session?.finishIfRunning()
        session = null
        client = null
        lastTranscript = active?.transcript
        lastExitStatus = active?.exitStatus
        waitUntilDead(pid)
        if (pid <= 0 || !pidAlive(pid)) lockFile.delete()
        attachedRun = false
    }

    private fun waitUntilDead(pid: Int) {
        if (pid <= 0) return
        val deadline = System.currentTimeMillis() + SHELL_PID_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline && pidAlive(pid)) {
            try {
                Thread.sleep(SHELL_PID_POLL_MS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
        }
    }

    override fun ownsRun(): Boolean = session != null

    override fun canCancel(): Boolean = session != null || attachedRun

    override suspend fun awaitResult(timeoutMs: Long): String? {
        if (closed) return null
        val active = client ?: return lastTranscript
        withTimeoutOrNull(timeoutMs) { active.finished.await() }
        return active.transcript ?: lastTranscript
    }

    override fun sendConfirmation(token: String): Boolean {
        if (token !in CONFIRM_TOKENS) return false
        val bytes = "{\"confirm\":\"$token\"}\n".toByteArray(Charsets.UTF_8)
        val owned = session
        if (owned != null) {
            owned.write(bytes, 0, bytes.size)
            return true
        }
        val lock = readLock() ?: return false
        if (lock.pid <= 0 || !isLockLive(lock)) return false
        return writeToPid(lock.pid, bytes)
    }

    override fun exitStatus(): Int? = client?.exitStatus ?: lastExitStatus

    /** Stops the poll loop so a screen that goes away leaves no coroutine behind. */
    fun close() {
        closed = true
        pollJob?.cancel()
        pollJob = null
    }

    private fun startPolling() {
        pollJob?.cancel()
        val active = client
        pollJob = scope.launch {
            while (isActive) {
                val progress = refresh()
                val finished = active?.finished?.isCompleted == true
                if (progress.state is BackupRunState.Unsupported) {
                    val pid = readLock()?.pid ?: active?.shellPid ?: 0
                    if (pid > 0) runCatching { signalGroup(pid) }
                    lockFile.delete()
                    attachedRun = false
                    return@launch
                }
                if (active != null && finished) {
                    if (progress.state is BackupRunState.Running) refresh()
                    lastExitStatus = active.exitStatus
                    lastTranscript = active.transcript
                    lockFile.delete()
                    if (client === active) {
                        session = null
                        client = null
                    }
                    attachedRun = false
                    return@launch
                }
                if (!keepsPolling(ownsRun = active != null, runFinished = finished, state = progress.state)) {
                    lockFile.delete()
                    attachedRun = false
                    return@launch
                }
                delay(BackupDefaults.pollIntervalMs)
            }
        }
    }

    private fun isLockLive(lock: RunLock): Boolean {
        if (lock.pid <= 0) {
            val started = runCatching { java.time.Instant.parse(lock.startedAt).toEpochMilli() }.getOrNull()
                ?: return false
            return System.currentTimeMillis() - started < PROVISIONAL_LOCK_TTL_MS
        }
        if (!pidAlive(lock.pid)) return false
        val recorded = lock.startTime ?: return true
        return pidStart(lock.pid) == recorded
    }

    private fun awaitShellPid(target: BackupSessionClient): Boolean {
        val deadline = System.currentTimeMillis() + SHELL_PID_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (target.shellPid > 0) return true
            Thread.sleep(SHELL_PID_POLL_MS)
        }
        return target.shellPid > 0
    }

    private fun readLock(): RunLock? {
        val text = runCatching { lockFile.readText() }.getOrNull() ?: return null
        return runCatching {
            val json = JSONObject(text)
            RunLock(
                json.optString("command"),
                json.optInt("pid"),
                json.optString("started_at"),
                json.optString("start_time").takeIf { it.isNotEmpty() },
            )
        }.getOrNull()
    }

    private fun writeLock(lock: RunLock) {
        runCatching {
            lockFile.parentFile?.mkdirs()
            val text = JSONObject().apply {
                put("command", lock.command)
                put("pid", lock.pid)
                put("started_at", lock.startedAt)
                lock.startTime?.let { put("start_time", it) }
            }.toString()
            val temporary = File(lockFile.parentFile, "${lockFile.name}.tmp")
            temporary.writeText(text)
            if (!temporary.renameTo(lockFile)) {
                temporary.delete()
                throw java.io.IOException("cannot replace ${lockFile.path}")
            }
        }
    }

    companion object {
        private const val SUBCOMMAND_SHELL_NAME = "backup"
        private const val INSTALL_COMMAND_NAME = "install-dependencies"
        private const val INSTALL_COMMAND =
            "pkg install -y python python-pip && python3 -m pip install rich"
        private const val REDIRECT_SCRIPT = "events=\"\$1\"; shift; exec \"\$@\" > \"\$events\""
        private val CONFIRM_TOKENS = setOf("RESTORE", "AUTORUN", "CANCEL")
        private const val SHELL_PID_TIMEOUT_MS = 2_000L
        private const val SHELL_PID_POLL_MS = 20L
        private const val PROVISIONAL_LOCK_TTL_MS = 60_000L

        internal fun keepsPolling(ownsRun: Boolean, runFinished: Boolean, state: BackupRunState): Boolean =
            if (ownsRun) !runFinished else state is BackupRunState.Running

        /** Start time of [pid] from `/proc`, used to detect a reused pid. */
        fun defaultPidStart(pid: Int): String? {
            if (pid <= 0) return null
            return runCatching {
                val stat = File("/proc/$pid/stat").readText()
                stat.substringAfterLast(')').trim().split(' ')[19]
            }.getOrNull()
        }

        /** Sends SIGKILL to the process group led by [pid]. */
        fun defaultSignalGroup(pid: Int) {
            if (pid <= 0) return
            runCatching { android.system.Os.kill(-pid, android.system.OsConstants.SIGKILL) }
        }

        /** True when [lockFile] names a live run; a stale lock must not block transfers forever. */
        fun hasLiveLock(lockFile: File): Boolean {
            val lock = runCatching {
                val json = JSONObject(lockFile.readText())
                RunLock(
                    json.optString("command"),
                    json.optInt("pid"),
                    json.optString("started_at"),
                    json.optString("start_time").takeIf { it.isNotEmpty() },
                )
            }.getOrNull() ?: return false
            if (lock.pid <= 0) {
                val started = runCatching { java.time.Instant.parse(lock.startedAt).toEpochMilli() }.getOrNull()
                    ?: return false
                return System.currentTimeMillis() - started < PROVISIONAL_LOCK_TTL_MS
            }
            if (!defaultPidAlive(lock.pid)) return false
            val recorded = lock.startTime ?: return true
            return defaultPidStart(lock.pid) == recorded
        }

        /** Default probe: true when [pid] names a live process. */
        fun defaultPidAlive(pid: Int): Boolean {
            if (pid <= 0) return false
            return try {
                android.system.Os.kill(pid, 0)
                true
            } catch (e: android.system.ErrnoException) {
                e.errno == android.system.OsConstants.EPERM
            }
        }
    }
}
