package com.termux.app.data.help

import android.content.Intent
import android.os.Handler
import com.termux.app.domain.help.HelpCommand
import com.termux.app.domain.help.ManPageEntry
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.shell.TermuxShellManager
import com.termux.terminal.TerminalSession
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Outcome of one fixed-argument Help command run in a hidden terminal session. */
sealed interface HelpCommandOutcome {
    data class Completed(val exitStatus: Int?, val output: String?) : HelpCommandOutcome

    data object TimedOut : HelpCommandOutcome

    data object StartFailed : HelpCommandOutcome
}

/** Hidden-session bridge implemented by the Activity service binding or a test fake. */
interface HelpSessionGateway {
    val available: Boolean

    fun start(command: ExecutionCommand, client: HelpSessionClient): TerminalSession?

    fun release(session: TerminalSession)

    fun reconnect() {}
}

/** Injectable seams for deterministic Activity flow tests; production uses the defaults. */
data class HelpActivityHooks(
    val gateway: HelpSessionGateway? = null,
    val scan: (File) -> List<ManPageEntry> = { HelpManPageScanner(it).scan() },
    val mandocPath: File = HelpDefaults.mandocPath,
    val aproposPath: File = HelpDefaults.aproposPath,
    val renderTimeoutMs: Long = HelpDefaults.renderTimeoutMs,
    val aproposTimeoutMs: Long = HelpDefaults.aproposTimeoutMs,
    val connectTimeoutMs: Long = HelpDefaults.connectTimeoutMs,
    val clipboardWriter: ((String, String) -> Boolean)? = null,
    val launchActivity: ((Intent) -> Unit)? = null,
)

/**
 * Runs one fixed argv command through [gateway], redirecting stdout to [outputFile] and waiting off
 * the main thread for the bounded timeout. Cancellation, timeout and start failure clean up the
 * hidden session and output file.
 */
class HelpCommandRunner(
    private val commandBuilder: HelpCommandBuilder,
    private val gateway: HelpSessionGateway,
) {
    private val lock = Any()
    private var active: ActiveRun? = null

    suspend fun run(command: HelpCommand, outputFile: File, timeoutMs: Long): HelpCommandOutcome {
        val client = HelpSessionClient()
        val wrapped = commandBuilder.withRedirectedStdout(command, outputFile.path)
        val executionCommand = ExecutionCommand(
            TermuxShellManager.getNextShellId(),
            wrapped.executable,
            wrapped.args.toTypedArray(),
            null,
            TermuxConstants.TERMUX_HOME_DIR_PATH,
            ExecutionCommand.Runner.TERMINAL_SESSION.getName(),
            false,
        ).apply { shellName = SHELL_NAME }

        outputFile.parentFile?.mkdirs()
        outputFile.delete()
        val session = try {
            gateway.start(executionCommand, client)
        } catch (_: Throwable) {
            null
        }
        if (session == null) {
            outputFile.delete()
            return HelpCommandOutcome.StartFailed
        }

        val run = ActiveRun(session, outputFile)
        synchronized(lock) { active = run }
        var completed = false
        try {
            val finished = withTimeoutOrNull(timeoutMs) { client.finished.await() } != null
            if (!finished) return HelpCommandOutcome.TimedOut
            completed = true
            val exitStatus = client.exitStatus
            val output = if (exitStatus == 0 && outputFile.isFile) {
                runCatching { outputFile.readText() }.getOrNull()
            } else {
                null
            }
            outputFile.delete()
            return HelpCommandOutcome.Completed(exitStatus, output)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return HelpCommandOutcome.StartFailed
        } finally {
            if (!completed) run.cleanup()
            synchronized(lock) { if (active === run) active = null }
        }
    }

    fun cancel() {
        val run = synchronized(lock) { active.also { active = null } }
        run?.cleanup()
    }

    private inner class ActiveRun(
        private val session: TerminalSession,
        private val outputFile: File,
    ) {
        private val cleaned = AtomicBoolean(false)

        fun cleanup() {
            if (!cleaned.compareAndSet(false, true)) return
            runCatching { session.finishIfRunning() }
            runCatching { gateway.release(session) }
            runCatching { outputFile.delete() }
        }
    }

    private companion object {
        const val SHELL_NAME = "help"
    }
}

/**
 * Runs [block] on [handler]'s thread and waits up to [timeoutMs]. A session created after the wait
 * gave up is handed to [discard] instead of leaking.
 */
internal object HelpMainThreadGate {

    fun <T> run(
        handler: Handler,
        timeoutMs: Long,
        block: () -> T?,
        discard: (T) -> Unit,
    ): T? {
        val latch = CountDownLatch(1)
        val created = AtomicReference<T?>()
        val timedOut = AtomicBoolean(false)

        val posted = handler.post {
            if (timedOut.get()) {
                latch.countDown()
                return@post
            }
            try {
                created.set(block())
            } finally {
                latch.countDown()
            }
        }
        if (!posted) return null

        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            timedOut.set(true)
            handler.post { created.get()?.let(discard) }
            return null
        }
        return created.get()
    }
}
