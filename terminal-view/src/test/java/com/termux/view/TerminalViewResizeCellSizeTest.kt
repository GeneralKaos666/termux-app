package com.termux.view

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSession
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.Config
import java.time.Duration

private class ResizeOutput : TerminalOutput() {
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String, newTitle: String) {}
    override fun onCopyTextToClipboard(text: String) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}

private class ResizeClient : TerminalViewClient {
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

/** Paint with deterministic cell metrics so the renderer reports the exact values a test wants. */
private class MetricsPaint(
    private val glyphWidth: Float,
    private val spacing: Float,
    private val ascentValue: Float,
) : Paint() {
    override fun getFontSpacing(): Float = spacing
    override fun ascent(): Float = ascentValue
    override fun measureText(text: String): Float = text.length * glyphWidth
    override fun measureText(text: CharSequence?, start: Int, end: Int): Float = (end - start) * glyphWidth
    override fun measureText(text: CharArray?, start: Int, count: Int): Float = count * glyphWidth
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TerminalViewResizeCellSizeTest {

    private fun attachEmulator(session: TerminalSession, emulator: TerminalEmulator) {
        val field = TerminalSession::class.java.getDeclaredField("mEmulator")
        field.isAccessible = true
        field.set(session, emulator)
    }


    @Test
    fun gridResizeWaitsForInFlightOutputBeforeApplying() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        view.setTerminalViewClient(ResizeClient())
        val emulator = TerminalEmulator(ResizeOutput(), 10, 4, 10, 20, 100, null)
        val session = TerminalSession("/bin/sh", "/", emptyArray(), emptyArray(), 100, null)
        attachEmulator(session, emulator)
        view.mTermSession = session
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE, true, MetricsPaint(10.5f, 20f, -15f), null)
        view.layout(0, 0, 105, 85)
        assertEquals(4, emulator.mRows)

        // Growing from 4 to 7 rows (the keyboard hiding) waits one short settle window so output
        // already produced for the old grid is processed before the grid changes.
        view.layout(0, 0, 105, 145)
        assertEquals("grid resize must wait for in-flight output", 4, emulator.mRows)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        assertEquals(7, emulator.mRows)
    }

    @Test
    fun cellPixelChangeWithSameGridResizesTheSession() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        view.setTerminalViewClient(ResizeClient())
        val emulator = TerminalEmulator(ResizeOutput(), 10, 4, 10, 20, 100, null)
        val session = TerminalSession("/bin/sh", "/", emptyArray(), emptyArray(), 100, null)
        attachEmulator(session, emulator)
        view.mTermSession = session

        // 105 / 10.5 = 10 columns and (85 - 5) / 20 = 4 rows, matching the emulator's 10x4 grid.
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE, true, MetricsPaint(10.5f, 20f, -15f), null)
        view.layout(0, 0, 105, 85)
        assertEquals(10, emulator.mColumns)
        assertEquals(4, emulator.mRows)

        // Same grid (10x4) but the cell is now 9x18 pixels instead of 10x20.
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE, true, MetricsPaint(9.6f, 18f, -13f), null)
        view.updateSize()

        assertEquals(10, emulator.mColumns)
        assertEquals(4, emulator.mRows)
        assertEquals("cell pixel width change must reach the session", 9, emulator.getCellWidthPixels())
        assertEquals("cell pixel height change must reach the session", 18, emulator.getCellHeightPixels())
    }
}
