package com.termux.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.LocalSocket
import android.net.LocalSocketAddress
import com.termux.shared.errors.Error
import com.termux.shared.net.socket.local.LocalSocketManager
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.shell.am.TermuxAmSocketServer
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Debug-only trigger for the D-54 socket fault rows, declared in `src/debug/AndroidManifest.xml`
 * only. The app has no other way to stop or restart its am socket server, so these rows cannot be
 * driven from adb without it.
 *
 * Results are appended to `files/d54-faults.txt` because this device's logcat buffers report no
 * readable bytes; `adb shell run-as com.termux cat files/d54-faults.txt` reads them back.
 */
class D54FaultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val fault = intent.getStringExtra(EXTRA_FAULT)?.trim() ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        Thread({
            val line = try {
                "$fault: " + runFault(appContext, fault)
            } catch (t: Throwable) {
                "$fault: EXCEPTION $t"
            }
            record(appContext, line)
            pendingResult.finish()
        }, "d54-fault").start()
    }

    private fun runFault(context: Context, fault: String): String = when (fault) {
        FAULT_SECOND_START -> secondStart(context)
        FAULT_STOP_BLOCKED -> stopBlocked(context)
        FAULT_EMFILE -> emfile(context)
        FAULT_CLEAR -> {
            resultsFile(context).delete()
            "results cleared"
        }
        else -> "unknown fault '$fault'"
    }

    /**
     * Row "second start": a second `start()` without a `stop()` must report an error instead of
     * silently succeeding. The server is left running.
     */
    private fun secondStart(context: Context): String {
        val manager = ensureServer(context)
        val runningBefore = manager.isRunning
        val blockedBefore = acceptListenerThreads().size

        val error: Error? = manager.start()

        return buildString {
            append("runningBefore=").append(runningBefore)
            append(" blockedAcceptThreadsBefore=").append(blockedBefore)
            append(" secondStartReturned=").append(if (error == null) "null" else "error")
            append(" error=\"").append(error?.message?.replace('\n', ' ') ?: "").append('"')
            append(" runningAfter=").append(manager.isRunning)
            append(" blockedAcceptThreadsAfter=").append(acceptListenerThreads().size)
        }
    }

    /**
     * Row "stop while blocked": `stop()` must return while the listener sits in `accept()`, the
     * listener must end, and no client thread may leak. The server is restarted afterwards so the
     * app is left as it was found.
     */
    private fun stopBlocked(context: Context): String {
        val manager = ensureServer(context)
        val runningBefore = manager.isRunning
        // Let the freshly started listener reach the blocking accept() before stopping it.
        waitForAcceptListeners(1, 2_000)
        val blockedBefore = acceptListenerThreads().size
        val threadsBefore = threadCount()

        val startedAt = System.nanoTime()
        TermuxAmSocketServer.stop()
        val stopMillis = (System.nanoTime() - startedAt) / 1_000_000

        val listenerGone = waitForAcceptListeners(0, 2_000)
        val threadsAfterStop = threadCount()

        TermuxAmSocketServer.start(context)
        val restartedManager = TermuxAmSocketServer.getTermuxAmSocketServer()
        val restartedListening = waitForAcceptListeners(1, 2_000)

        return buildString {
            append("runningBefore=").append(runningBefore)
            append(" blockedAcceptThreadsBefore=").append(blockedBefore)
            append(" threadsBefore=").append(threadsBefore)
            append(" stopReturnedMillis=").append(stopMillis)
            append(" oldManagerRunningAfterStop=").append(manager.isRunning)
            append(" allAcceptThreadsEnded=").append(listenerGone)
            append(" threadsAfterStop=").append(threadsAfterStop)
            append(" restartedRunning=").append(restartedManager?.isRunning)
            append(" restartedAcceptThread=").append(restartedListening)
        }
    }

    /**
     * Row "forced accept failure": fill the process file-descriptor table so the listener's
     * `accept()` fails with the transient `EMFILE`, then connect a client. The accept loop must hit
     * its consecutive-failure cap and end instead of retrying forever or spawning a thread per pass.
     *
     * The fds are released and the server restarted in a `finally` block, so a failure still leaves
     * the app usable.
     */
    private fun emfile(context: Context): String {
        ensureServer(context)
        waitForAcceptListeners(1, 2_000)
        val listener = acceptListenerThreads().firstOrNull()
        val threadsBefore = threadCount()
        val fileLimit = readFileLimit()

        val held = ArrayList<FileInputStream>()
        var connected = false
        var listenerEnded = false
        var elapsedMillis = 0L
        var refillCount = 0

        try {
            // One fd is kept in reserve for the client connection below, so accept() sees a full
            // table while the client is already pending.
            val bound = if (fileLimit in 2..1_000_000) (fileLimit + 100).toInt() else 100_000
            while (held.size < bound) {
                try {
                    held.add(FileInputStream("/dev/null"))
                } catch (e: IOException) {
                    break
                }
            }
            if (held.isNotEmpty()) held.removeAt(held.size - 1).close()

            val client = LocalSocket()
            client.connect(
                LocalSocketAddress(
                    TermuxConstants.TERMUX_APP.TERMUX_AM_SOCKET_FILE_PATH,
                    LocalSocketAddress.Namespace.FILESYSTEM,
                )
            )
            connected = true

            // Other app threads free fds all the time, and the accept loop retries for about 2.3 s
            // between attempts. A refill thread re-consumes any freed fd immediately, so every
            // retry keeps seeing a full table instead of winning the race and accepting.
            val stopRefill = AtomicBoolean(false)
            val refillFds = Collections.synchronizedList(ArrayList<FileInputStream>())
            val refiller = Thread({
                while (!stopRefill.get()) {
                    try {
                        refillFds.add(FileInputStream("/dev/null"))
                    } catch (e: IOException) {
                        Thread.sleep(1)
                    }
                }
            }, "d54-fd-refill")
            refiller.start()

            val startedAt = System.nanoTime()
            val deadline = startedAt + ACCEPT_CAP_WAIT_MILLIS * 1_000_000
            while (listener != null && listener.isAlive && System.nanoTime() < deadline) {
                Thread.sleep(POLL_MILLIS)
            }
            elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000
            listenerEnded = listener != null && !listener.isAlive

            stopRefill.set(true)
            refiller.join(ACCEPT_CAP_WAIT_MILLIS)
            refillCount = refillFds.size
            refillFds.forEach { runCatching { it.close() } }

            runCatching { client.close() }
        } finally {
            held.forEach { runCatching { it.close() } }
        }

        TermuxAmSocketServer.start(context)
        val restartedListening = waitForAcceptListeners(1, 2_000)
        val threadsAfter = threadCount()

        return buildString {
            append("fileLimit=").append(fileLimit)
            append(" heldFds=").append(held.size)
            append(" refilledFds=").append(refillCount)
            append(" clientConnected=").append(connected)
            append(" listenerEndedMillis=").append(elapsedMillis)
            append(" allAcceptThreadsEnded=").append(listenerEnded)
            append(" threadsBefore=").append(threadsBefore)
            append(" threadsAfter=").append(threadsAfter)
            append(" restartedRunning=")
                .append(TermuxAmSocketServer.getTermuxAmSocketServer()?.isRunning)
            append(" restartedAcceptThread=").append(restartedListening)
        }
    }

    /** The process's soft `RLIMIT_NOFILE`, or `-1` when `/proc/self/limits` cannot be read. */
    private fun readFileLimit(): Long = runCatching {
        File("/proc/self/limits").readLines()
            .first { it.startsWith("Max open files") }
            .split(Regex("\\s+"))[3]
            .toLong()
    }.getOrDefault(-1L)

    private fun ensureServer(context: Context): LocalSocketManager {
        val existing = TermuxAmSocketServer.getTermuxAmSocketServer()
        if (existing != null && existing.isRunning) return existing

        TermuxAmSocketServer.start(context)
        return checkNotNull(TermuxAmSocketServer.getTermuxAmSocketServer()) {
            "the am socket server did not start"
        }
    }

    /** The Threads blocked in `LocalServerSocket.accept()`, which is where the listener waits. */
    private fun acceptListenerThreads(): List<Thread> =
        Thread.getAllStackTraces().entries
            .filter { (_, stackTrace) ->
                stackTrace.any { SERVER_SOCKET_CLASS == it.className && "accept" == it.methodName }
            }
            .map { it.key }

    private fun waitForAcceptListeners(expected: Int, timeoutMillis: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (acceptListenerThreads().size == expected) return true
            Thread.sleep(POLL_MILLIS)
        }
        return acceptListenerThreads().size == expected
    }

    private fun threadCount(): Int = Thread.getAllStackTraces().size

    private fun record(context: Context, line: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        resultsFile(context).appendText("$stamp $line\n")
    }

    private fun resultsFile(context: Context): File = File(context.filesDir, RESULTS_FILE)

    companion object {
        const val EXTRA_FAULT = "fault"
        const val FAULT_SECOND_START = "second_start"
        const val FAULT_STOP_BLOCKED = "stop_blocked"
        const val FAULT_EMFILE = "emfile"
        const val FAULT_CLEAR = "clear"

        private const val RESULTS_FILE = "d54-faults.txt"
        private const val SERVER_SOCKET_CLASS = "com.termux.shared.net.socket.local.LocalServerSocket"
        private const val POLL_MILLIS = 25L

        /** Waits past the accept retry cap (10 attempts, 50-450 ms backoff) before declaring it hit. */
        private const val ACCEPT_CAP_WAIT_MILLIS = 4_000L
    }
}
