package com.termux.terminal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Pins the UI-facing input path: a paste, raw write or code point must return promptly even when
 * the child process is not draining the pty, while the accepted bytes stay in input order.
 */
class TerminalSessionWriteBackpressureTest {

    private class RecordingClient : TerminalSessionClient {
        val warnings = ArrayList<String>()

        override fun onTextChanged(changedSession: TerminalSession) {}
        override fun onTitleChanged(changedSession: TerminalSession) {}
        override fun onSessionFinished(finishedSession: TerminalSession) {}
        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {}
        override fun onBell(session: TerminalSession) {}
        override fun onColorsChanged(session: TerminalSession) {}
        override fun logError(tag: String, message: String) {}
        override fun logWarn(tag: String, message: String) {
            warnings.add(message)
        }
        override fun logInfo(tag: String, message: String) {}
        override fun logDebug(tag: String, message: String) {}
        override fun logVerbose(tag: String, message: String) {}
        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
        override fun logStackTrace(tag: String, e: Exception) {}
    }

    private fun startedSession(client: TerminalSessionClient? = null): TerminalSession {
        val session = TerminalSession("/bin/sh", "/", emptyArray(), emptyArray(), 1000, client)
        session.mShellPid = 1234
        return session
    }

    private fun readAllAvailable(session: TerminalSession): ByteArray {
        val sink = ByteArray(64 * 1024)
        val out = ByteArrayOutputStream()
        while (true) {
            val read = session.mTerminalToProcessIOQueue.read(sink, false)
            if (read <= 0) break
            out.write(sink, 0, read)
        }
        return out.toByteArray()
    }

    /** Runs [action] on a worker and fails instead of hanging if it does not return in time. */
    private fun runWithinDeadline(session: TerminalSession, action: () -> Unit) {
        val done = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        val worker = Thread({
            try {
                action()
            } catch (t: Throwable) {
                error.set(t)
            } finally {
                done.countDown()
            }
        }, "ui-input-test")
        worker.isDaemon = true
        worker.start()
        val finished = done.await(1000, TimeUnit.MILLISECONDS)
        if (!finished) {
            // Wake any blocked writer so the test process can still exit cleanly.
            session.mTerminalToProcessIOQueue.close()
            worker.join(1000)
            fail("UI input write blocked for more than 1000 ms")
        }
        val thrown = error.get()
        if (thrown != null) throw AssertionError("UI input write threw", thrown)
    }

    @Test
    fun pasteReturnsWithoutBlockingWhenChildDoesNotDrain() {
        val session = startedSession()
        val emulator = TerminalEmulator(session, 80, 24, 10, 20, 1000, null)
        val pasted = "x".repeat(16 * 1024) + "\n"

        runWithinDeadline(session) { emulator.paste(pasted) }

        val expected = pasted.replace("\n", "\r").toByteArray(StandardCharsets.UTF_8)
        assertArrayEquals(expected, readAllAvailable(session))
    }

    @Test
    fun largeWriteIsQueuedInOrderWithoutBlocking() {
        val session = startedSession()
        val payload = ByteArray(32 * 1024) { ((it % 251) + 1).toByte() }

        runWithinDeadline(session) { session.write(payload, 0, payload.size) }

        assertArrayEquals(payload, readAllAvailable(session))
    }

    @Test
    fun writesAndCodePointsAfterSpillStayOrdered() {
        val session = startedSession()
        val first = ByteArray(4090) { 'a'.code.toByte() }
        val second = ByteArray(100) { 'b'.code.toByte() }
        val expected = ByteArrayOutputStream()
        expected.write(first)
        expected.write(second)
        expected.write("€".toByteArray(StandardCharsets.UTF_8))

        runWithinDeadline(session) {
            session.write(first, 0, first.size)
            session.write(second, 0, second.size)
            session.writeCodePoint(false, 0x20AC)
        }

        assertArrayEquals(expected.toByteArray(), readAllAvailable(session))
    }

    @Test
    fun overflowIsRejectedWithoutBlockingOrThrowingAndKeepsEarlierBytesOrdered() {
        val client = RecordingClient()
        val session = startedSession(client)
        val accepted = ByteArray(1024 * 1024) { ((it % 251) + 1).toByte() }
        val rejected = ByteArray(64) { 0x55 }

        runWithinDeadline(session) {
            session.write(accepted, 0, accepted.size)
            session.write(rejected, 0, rejected.size)
            session.writeCodePoint(false, 'Z'.code)
        }

        assertArrayEquals("overflow must not disturb the ordered prefix", accepted, readAllAvailable(session))
        assertEquals("an overflow episode must warn once", 1, client.warnings.size)
    }

    @Test
    fun pasteNearBacklogLimitIsAllOrNothing() {
        val session = startedSession()
        val emulator = TerminalEmulator(session, 80, 24, 10, 20, 1000, null)
        val enableBracketedPaste = "\u001B[?2004h".toByteArray(StandardCharsets.UTF_8)
        emulator.append(enableBracketedPaste, enableBracketedPaste.size)

        val filler = ByteArray(1024 * 1024 - 6) { 'f'.code.toByte() }
        session.write(filler, 0, filler.size)

        val body = "0123456789".repeat(8)
        emulator.paste(body)

        assertArrayEquals(
            "a paste that cannot fit must not leave a lone bracketed-paste prefix",
            filler,
            readAllAvailable(session),
        )
    }

    @Test
    fun normalWritesAndCodePointsStayOrdered() {
        val session = startedSession()
        val expected = ByteArrayOutputStream()
        expected.write("ab".toByteArray(StandardCharsets.UTF_8))
        expected.write(byteArrayOf(0xE2.toByte(), 0x82.toByte(), 0xAC.toByte()))
        expected.write(byteArrayOf(27, 'c'.code.toByte()))

        session.write("ab".toByteArray(StandardCharsets.UTF_8), 0, 2)
        session.writeCodePoint(false, 0x20AC)
        session.writeCodePoint(true, 'c'.code)

        assertArrayEquals(expected.toByteArray(), readAllAvailable(session))
    }
}
