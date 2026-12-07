package com.termux.view

import android.view.KeyEvent
import android.graphics.Typeface
import android.view.MotionEvent
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import android.app.Activity
import com.termux.terminal.TerminalSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

private class SelectionOutput : TerminalOutput() {
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String, newTitle: String) {}
    override fun onCopyTextToClipboard(text: String) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}

private class SelectionClient : TerminalViewClient {
    val copyModes = ArrayList<Boolean>()
    override fun onScale(scale: Float) = scale
    override fun onSingleTapUp(e: MotionEvent) {}
    override fun shouldBackButtonBeMappedToEscape() = false
    override fun shouldEnforceCharBasedInput() = false
    override fun shouldUseCtrlSpaceWorkaround() = false
    override fun isTerminalViewSelected() = true
    override fun copyModeChanged(copyMode: Boolean) { copyModes.add(copyMode) }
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TextSelectionDelegateTest {

    private val client = SelectionClient()
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val view = TerminalView(activity, null).apply {
        setTerminalViewClient(client)
        isFocusable = true
        isFocusableInTouchMode = true
        mEmulator = TerminalEmulator(SelectionOutput(), 20, 6, 10, 20, 0, null)
        mRenderer = TerminalRenderer(14, Typeface.MONOSPACE)
    }.also {
        activity.setContentView(it)
        it.requestFocus()
    }
    private val delegate = TextSelectionDelegate(view) { client }

    @Test
    fun startNotifiesCopyModeOnce() {
        val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
        val started = delegate.start(event)

        assertTrue("view must take focus", started)
        assertEquals("one copy-mode notification per start", listOf(delegate.isSelecting()), client.copyModes)
    }

    @Test
    fun stopWithoutSelectionIsANoOp() {
        assertFalse(delegate.stop())
        assertTrue(client.copyModes.isEmpty())
    }

    @Test
    fun handleTintRoundTrips() {
        delegate.handleTint(0xFF00FF)
        assertEquals(0xFF00FF, delegate.currentHandleTint())
    }
}
