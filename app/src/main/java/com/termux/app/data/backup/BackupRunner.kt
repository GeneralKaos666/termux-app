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
 * Starts `termux-backup` in a hidden terminal session, holds the single-run lock, and polls the
 * progress file into [state].
 *
 * @param configDir directory holding `progress.jsonl` and `run.lock`
 * @param scriptPath the provisioned script to execute
 * @param pidAlive process probe for stale-lock detection; tests pass a fake
 * @param scope scope used for the polling coroutine
 */
class BackupRunner(
    private val configDir: File,
    private val scriptPath: File,
    private val pidAlive: (Int) -> Boolean = ::defaultPidAlive,
    private val pidStart: (Int) -> String? = ::defaultPidStart,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : BackupSessionRunner {

    private val progressFile: File = File(configDir, "progress.jsonl")
    private val lockFile: File = File(configDir, "run.lock")

    private val mutableState = MutableStateFlow(BackupProgressParser.parseFile(progressFile))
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

    /** Clears a lock whose pid is dead or whose contents cannot be parsed. */
    override fun sweepStaleLock() {
        val lock = readLock() ?: run {
            // Writes are atomic (temp + rename), so an unparsable file is a stale/corrupt lock,
            // never a write in progress.
            if (lockFile.exists()) lockFile.delete()
            return
        }
        if (!isLockLive(lock)) lockFile.delete()
    }

    /**
     * Re-reads the progress file for a screen that just opened. When the file shows a run in flight,
     * polling resumes so the screen follows it instead of freezing at the first snapshot.
     */
    override fun attach(): BackupProgress {
        val progress = refresh()
        if (progress.state is BackupRunState.Running) {
            if (readLock() == null) {
                // A live run always holds the lock; without one it died with the process that
                // owned it, and polling it would never end.
                val interrupted =
                    BackupProgress(BackupRunState.Interrupted, progress.phasesSeen, progress.startedAt)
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

    /** Re-reads the progress file and publishes the state, mapping a dead run to [BackupRunState.Interrupted]. */
    override fun refresh(): BackupProgress {
        val progress = BackupProgressParser.parseFile(progressFile)
        val resolved = if (progress.state is BackupRunState.Running) {
            val lock = readLock()
            if (lock != null && !isLockLive(lock)) {
                BackupProgress(BackupRunState.Interrupted, progress.phasesSeen, progress.startedAt)
            } else {
                progress
            }
        } else {
            progress
        }
        mutableState.value = resolved
        return resolved
    }

    /**
     * Starts [command] unless another run holds a live lock.
     *
     * @param releaseSession called when the started session is abandoned, so the owner can drop the
     *   count it took when creating it
     * @param startSession creates the hidden session; returns the terminal session or null on failure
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

        val argv = command.argv(scriptPath.path, progressFile.path)
        // Android has no /usr/bin/env, so the script's "#!/usr/bin/env bash" shebang cannot exec it
        // directly: execve resolves the interpreter, does not find it and reports ENOENT for the
        // script. Hand the script to the Termux bash instead.
        val bash = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "bash").absolutePath
        val executionCommand = ExecutionCommand(
            TermuxShellManager.getNextShellId(),
            bash,
            (listOf(scriptPath.path) + argv.drop(1)).toTypedArray(),
            null,
            TermuxConstants.TERMUX_HOME_DIR_PATH,
            ExecutionCommand.Runner.TERMINAL_SESSION.getName(),
            false,
        ).apply { shellName = SUBCOMMAND_SHELL_NAME }

        // Clear the previous snapshot and take the lock before the shell starts: the CLI rewrites
        // the progress file as soon as it runs, and a second start must see the lock during the
        // pid wait. The provisional pid (0) makes the lock live for a short grace period until the
        // real pid is written.
        progressFile.delete()
        writeLock(RunLock(command.subcommand, 0, java.time.Instant.now().toString(), null))

        val newClient = BackupSessionClient()
        val newSession = startSession(executionCommand, newClient)
            ?: run {
                lockFile.delete()
                return StartResult.Failed("Could not start the backup session")
            }
        if (!awaitShellPid(newClient)) {
            // The pty never started, so finishIfRunning() is a no-op and this session will never
            // report its finish: hand it back so its owner does not stay pinned to it.
            newSession.finishIfRunning()
            releaseSession(newSession)
            lockFile.delete()
            return StartResult.Failed("The backup session did not start")
        }

        session = newSession
        client = newClient
        attachedRun = false
        val pid = newClient.shellPid
        writeLock(RunLock(command.subcommand, pid, java.time.Instant.now().toString(), pidStart(pid)))
        startPolling()
        return StartResult.Started
    }

    /** Stops the running command and releases the lock. */
    override fun cancel() {
        if (session == null) {
            // A run attached from an earlier activity has no session here, but the lock names the
            // child process this app started; kill it only when the recorded start time still
            // matches, so a reused pid is never signalled.
            val lock = readLock() ?: return
            if (!isLockLive(lock)) {
                lockFile.delete()
                return
            }
            if (lock.pid > 0 && (lock.startTime == null || pidStart(lock.pid) == lock.startTime)) {
                runCatching { android.os.Process.sendSignal(lock.pid, 9) }
            }
            progressFile.delete()
            mutableState.value = mutableState.value.copy(state = BackupRunState.Interrupted)
            // Keep the lock while the killed pid is still listed; start() removes it once it is
            // gone. Delete it here when the process already disappeared.
            val deadline = System.currentTimeMillis() + SHELL_PID_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline && pidAlive(lock.pid)) {
                try {
                    Thread.sleep(SHELL_PID_POLL_MS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
            if (!pidAlive(lock.pid)) lockFile.delete()
            attachedRun = false
            return
        }
        pollJob?.cancel()
        pollJob = null
        // Keep the lock until the killed process is gone; start() removes it once the pid is dead.
        // A cancelled run never writes `run_end`, so drop the snapshot instead of leaving a
        // `Running` state that nothing will ever resolve.
        val pid = readLock()?.pid ?: client?.shellPid ?: 0
        progressFile.delete()
        mutableState.value = mutableState.value.copy(state = BackupRunState.Interrupted)
        session?.finishIfRunning()
        session = null
        client = null
        // A start issued right after Cancel must not see a lock whose process is already dying.
        if (pid > 0) {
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
        if (pid <= 0 || !pidAlive(pid)) lockFile.delete()
        attachedRun = false
    }

    override fun ownsRun(): Boolean = session != null

    override fun canCancel(): Boolean = session != null || attachedRun

    /**
     * Suspends until the started session ends and returns its transcript, or null on timeout or
     * when no session was started. Cancelling the caller abandons the wait, so a screen that goes
     * away does not pin an IO thread for the whole timeout.
     */
    override suspend fun awaitResult(timeoutMs: Long): String? {
        if (closed) return null
        val active = client ?: return null
        withTimeoutOrNull(timeoutMs) { active.finished.await() }
        return active.transcript
    }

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
                if (active != null && finished) {
                    // The script writes its final `run_end` just before the session exits, so a poll
                    // that lands first still sees `Running`. Read once more before publishing the
                    // final state, otherwise the last chunk is lost with the lock.
                    if (progress.state is BackupRunState.Running) refresh()
                    lockFile.delete()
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

    /** True when the lock's pid is alive and, when recorded, is still the same process. */
    private fun isLockLive(lock: RunLock): Boolean {
        if (lock.pid <= 0) {
            // Provisional lock written while the session starts; live for a short grace period.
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
            // Atomic replace: a reader must never see a half-written lock and treat it as stale.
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
        private const val SHELL_PID_TIMEOUT_MS = 2_000L
        private const val SHELL_PID_POLL_MS = 20L
        /** How long a pid-less provisional lock blocks a second start. */
        private const val PROVISIONAL_LOCK_TTL_MS = 60_000L

        /**
         * Whether the poll loop should run another iteration.
         *
         * A run this runner started ends with its session, because the progress file still holds
         * the previous command's snapshot until the CLI overwrites it: reading `Finished` there
         * would stop the loop before the new run reported anything. An attached run has no session
         * of its own, so its file is the only source: it ends on `Finished` or `Interrupted`.
         */
        internal fun keepsPolling(ownsRun: Boolean, runFinished: Boolean, state: BackupRunState): Boolean =
            if (ownsRun) {
                !runFinished
            } else {
                state is BackupRunState.Running
            }

        /** Start time of [pid] from `/proc`, used to detect a reused pid. */
        fun defaultPidStart(pid: Int): String? {
            if (pid <= 0) return null
            return runCatching {
                val stat = File("/proc/$pid/stat").readText()
                // Fields after the parenthesised command name start at field 3; starttime is field 22.
                stat.substringAfterLast(')').trim().split(' ')[19]
            }.getOrNull()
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
                // Provisional lock written while the session starts.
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
                // EPERM means the process exists but belongs to another uid: still alive, not dead,
                // so its lock must not be swept.
                e.errno == android.system.OsConstants.EPERM
            }
        }
    }
}
