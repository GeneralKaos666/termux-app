package com.termux.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.termux.shared.errors.Error
import com.termux.shared.net.socket.local.LocalSocketManager
import com.termux.shared.termux.shell.am.TermuxAmSocketServer
import java.io.File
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
        const val FAULT_CLEAR = "clear"

        private const val RESULTS_FILE = "d54-faults.txt"
        private const val SERVER_SOCKET_CLASS = "com.termux.shared.net.socket.local.LocalServerSocket"
        private const val POLL_MILLIS = 25L
    }
}
