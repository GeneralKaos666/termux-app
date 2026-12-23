package com.termux.view

import android.app.Activity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSession
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private class KeyHandlerOutput : TerminalOutput() {
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String?, newTitle: String?) {}
    override fun onCopyTextToClipboard(text: String?) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}

private class KeyHandlerClient : TerminalViewClient {
    override fun onScale(scale: Float) = scale
    override fun onSingleTapUp(e: MotionEvent) {}
    override fun shouldBackButtonBeMappedToEscape() = false
    override fun shouldEnforceCharBasedInput() = false
    override fun shouldUseCtrlSpaceWorkaround() = false
    override fun isTerminalViewSelected() = true
    override fun copyModeChanged(copyMode: Boolean) {}
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession) = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent) = false
    override fun onLongPress(event: MotionEvent) = false
    override fun readControlKey() = false
    override fun readAltKey() = false
    override fun readShiftKey() = false
    override fun readFnKey() = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession) = false
    override fun onEmulatorSet() {}
    override fun logError(tag: String, message: String) {}
    override fun logWarn(tag: String, message: String) {}
    override fun logInfo(tag: String, message: String) {}
    override fun logDebug(tag: String, message: String) {}
    override fun logVerbose(tag: String, message: String) {}
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
    override fun logStackTrace(tag: String, e: Exception) {}
}

private class KeyHandlerHost(
    override val view: View,
    override val client: TerminalViewClient,
    override val session: TerminalSession,
    override val emulator: TerminalEmulator,
) : TerminalKeyHandler.Host {
    override var combiningAccent: Int = 0
    override fun isSelectingText() = false
    override fun stopTextSelectionMode() {}
    override fun invalidate() {}
    override fun doScroll(event: MotionEvent, rowsDown: Int) {}
    override fun superKeyDown(keyCode: Int, event: KeyEvent) = false
    override fun superKeyUp(keyCode: Int, event: KeyEvent) = false
}

/**
 * Pins the IME/key path against blocking the UI thread when the child is not draining input, and
 * verifies that all input still reaches the session queue in the order it was entered.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class KeyHandlerInputTest {

    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun startedSession(): TerminalSession {
        val session = TerminalSession("/bin/sh", "/", emptyArray(), emptyArray(), 1000, null)
        val pidField = TerminalSession::class.java.getDeclaredField("mShellPid")
        pidField.isAccessible = true
        pidField.setInt(session, 1234)
        return session
    }

    private fun queuedBytes(session: TerminalSession): ByteArray {
        val queueField = TerminalSession::class.java.getDeclaredField("mTerminalToProcessIOQueue")
        queueField.isAccessible = true
        val queue = queueField.get(session)
        val read = queue.javaClass.getDeclaredMethod("read", ByteArray::class.java, java.lang.Boolean.TYPE)
        read.isAccessible = true
        val sink = ByteArray(64 * 1024)
        val out = ByteArrayOutputStream()
        while (true) {
            val count = read.invoke(queue, sink, false) as Int
            if (count <= 0) break
            out.write(sink, 0, count)
        }
        return out.toByteArray()
    }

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
        }, "ui-key-input-test")
        worker.isDaemon = true
        worker.start()
        val finished = done.await(1000, TimeUnit.MILLISECONDS)
        if (!finished) {
            val queueField = TerminalSession::class.java.getDeclaredField("mTerminalToProcessIOQueue")
            queueField.isAccessible = true
            val queue = queueField.get(session)
            queue.javaClass.getDeclaredMethod("close").apply { isAccessible = true }.invoke(queue)
            worker.join(1000)
            fail("IME/key input blocked for more than 1000 ms")
        }
        val thrown = error.get()
        if (thrown != null) throw AssertionError("IME/key input threw", thrown)
    }

    private fun newHandler(session: TerminalSession): TerminalKeyHandler {
        val emulator = TerminalEmulator(KeyHandlerOutput(), 20, 6, 10, 20, 100, null)
        return TerminalKeyHandler(KeyHandlerHost(View(activity), KeyHandlerClient(), session, emulator))
    }

    @Test
    fun largeCommitTextReturnsWithoutBlockingAndStaysOrdered() {
        val session = startedSession()
        val handler = newHandler(session)
        val connection = handler.onCreateInputConnection(EditorInfo())
        val payload = "abc123".repeat(3000)

        runWithinDeadline(session) { connection.commitText(payload, 1) }

        assertArrayEquals(payload.toByteArray(StandardCharsets.UTF_8), queuedBytes(session))
    }

    @Test
    fun commitTextAndInputCodePointShareOneOrder() {
        val session = startedSession()
        val handler = newHandler(session)
        val connection = handler.onCreateInputConnection(EditorInfo())

        connection.commitText("ab", 1)
        handler.inputCodePoint(TerminalView.KEY_EVENT_SOURCE_SOFT_KEYBOARD, 'c'.code, false, false)

        assertArrayEquals("abc".toByteArray(StandardCharsets.UTF_8), queuedBytes(session))
    }
}
