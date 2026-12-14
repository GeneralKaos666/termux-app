package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.StandardCharsets

/**
 * OSC 52 and BEL are host-side events: the payload belongs on the clipboard (never on the child's
 * stdin) and a BEL must reach the session so the user's bell preference can run.
 */
class Osc52AndBellTest {

    private class RecordingOutput : TerminalOutput() {
        val written = StringBuilder()
        val clipboard = mutableListOf<String?>()
        var bells = 0
        override fun write(data: ByteArray, offset: Int, count: Int) {
            written.append(String(data, offset, count, StandardCharsets.UTF_8))
        }
        override fun titleChanged(oldTitle: String?, newTitle: String?) {}
        override fun onCopyTextToClipboard(text: String?) {
            clipboard.add(text)
        }
        override fun onPasteTextFromClipboard() {}
        override fun onBell() {
            bells++
        }
        override fun onColorsChanged() {}
    }

    private fun newEmulator(output: TerminalOutput) =
        TerminalEmulator(output, 20, 6, 10, 20, 100, null)

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        append(bytes, bytes.size)
    }

    @Test
    fun osc52WritesTheClipboardAndNeverThePty() {
        val output = RecordingOutput()
        val emulator = newEmulator(output)

        // "hello" in base64, terminated with ST.
        emulator.feed("\u001B]52;c;aGVsbG8=\u001B\\")

        assertEquals(listOf<String?>("hello"), output.clipboard)
        assertEquals("", output.written.toString())
    }

    @Test
    fun bellReachesTheTerminalOutput() {
        val output = RecordingOutput()
        val emulator = newEmulator(output)

        emulator.feed("\u0007")
        assertEquals(1, output.bells)

        emulator.feed("plain text")
        assertEquals(1, output.bells)

        emulator.feed("\u0007")
        assertEquals(2, output.bells)
    }

    @Test
    fun severalBellsInOneChunkRingOnce() {
        val output = RecordingOutput()
        val emulator = newEmulator(output)

        emulator.feed("\u0007\u0007\u0007")

        assertEquals(1, output.bells)
    }
}
