package com.termux.view

import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.Config

private class StubOutput : TerminalOutput() {
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String, newTitle: String) {}
    override fun onCopyTextToClipboard(text: String) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TerminalViewViewportIntegrationTest {

    @Test
    fun scrollMetricsAgreeWithTheViewport() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        val emulator = TerminalEmulator(StubOutput(), 20, 6, 10, 20, 100, null)
        view.mEmulator = emulator
        val history = "\r\n".repeat(40).toByteArray()
        emulator.append(history, history.size)

        view.setTopRow(-2)

        // The range spans the whole transcript, not only the visible rows: the scrollbar and the
        // selection drag both clamp against it.
        val activeRows = emulator.screen.activeRows
        assertEquals(emulator.mRows + emulator.screen.activeTranscriptRows, activeRows)
        assertEquals(activeRows, scrollMetric(view, "computeVerticalScrollRange"))
        assertEquals(6, scrollMetric(view, "computeVerticalScrollExtent"))
        assertEquals(activeRows - 2 - 6, scrollMetric(view, "computeVerticalScrollOffset"))
        assertEquals(-2, view.getTopRow())
    }

    @Test
    fun setTopRowClampsToTheTranscriptAndTheTop() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        val emulator = TerminalEmulator(StubOutput(), 20, 6, 10, 20, 100, null)
        view.mEmulator = emulator
        val bytes = "\r\n".repeat(40).toByteArray()
        emulator.append(bytes, bytes.size)

        view.setTopRow(-1000)
        assertEquals(-emulator.screen.activeTranscriptRows, view.getTopRow())
        view.setTopRow(5)
        assertEquals(0, view.getTopRow())
    }

    @Test
    fun unboundViewKeepsTheSingleStepScrollbar() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)

        assertEquals(1, scrollMetric(view, "computeVerticalScrollRange"))
        assertEquals(1, scrollMetric(view, "computeVerticalScrollExtent"))
        assertEquals(1, scrollMetric(view, "computeVerticalScrollOffset"))
    }

    private fun scrollMetric(view: TerminalView, name: String): Int {
        val method = TerminalView::class.java.getDeclaredMethod(name)
        method.isAccessible = true
        return method.invoke(view) as Int
    }
}
