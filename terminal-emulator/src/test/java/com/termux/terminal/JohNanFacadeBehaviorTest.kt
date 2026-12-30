package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/**
 * Behavior tests for the facade over JohNan's engine. They pin the contract `:terminal-view` and
 * `:app` rely on: cursor style from the client and DECSCUSR, scroll counters that count rows (not
 * write chunks), row-level dirty tracking, SGR mouse releases, link registry bound, and the
 * bottom-anchored row resize.
 */
class JohNanFacadeBehaviorTest {

    private class StubClient(var cursorStyle: Int? = null) : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {}
        override fun onTitleChanged(changedSession: TerminalSession) {}
        override fun onSessionFinished(finishedSession: TerminalSession) {}
        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {}
        override fun onBell(session: TerminalSession) {}
        override fun onColorsChanged(session: TerminalSession) {}
        override fun getTerminalCursorStyle(): Int? = cursorStyle
        override fun logError(tag: String, message: String) {}
        override fun logWarn(tag: String, message: String) {}
        override fun logInfo(tag: String, message: String) {}
        override fun logDebug(tag: String, message: String) {}
        override fun logVerbose(tag: String, message: String) {}
        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
        override fun logStackTrace(tag: String, e: Exception) {}
    }

    @Test
    fun cursorStaysVisibleWhenBlinkingIsDisabled() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)

        // "Remove animations" and the Steady blink option disable blinking; the cursor must stay.
        emu.setCursorBlinkingEnabled(false)
        assertTrue(emu.shouldCursorBeVisible())

        // While blinking runs, the phase still hides it between fades.
        emu.setCursorBlinkingEnabled(true)
        emu.setCursorBlinkState(false)
        assertFalse(emu.shouldCursorBeVisible())
        emu.setCursorBlinkState(true)
        assertTrue(emu.shouldCursorBeVisible())
    }

    private class RecordingOutput : TerminalOutput() {
        val titles = mutableListOf<Pair<String?, String?>>()
        override fun write(data: ByteArray, offset: Int, count: Int) {}
        override fun titleChanged(oldTitle: String?, newTitle: String?) {
            titles.add(oldTitle to newTitle)
        }
        override fun onCopyTextToClipboard(text: String?) {}
        override fun onPasteTextFromClipboard() {}
        override fun onBell() {}
        override fun onColorsChanged() {}
    }

    private fun newEmulator(
        columns: Int = 20,
        rows: Int = 6,
        transcriptRows: Int = 100,
        client: TerminalSessionClient? = null,
        output: TerminalOutput = FakeTerminalOutput(),
    ) = TerminalEmulator(output, columns, rows, 10, 20, transcriptRows, client)

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        append(bytes, bytes.size)
    }

    @Test
    fun clientCursorPreferenceIsAppliedAndCanBeReloaded() {
        val client = StubClient(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE)
        val emu = newEmulator(client = client)
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE, emu.cursorStyle)

        client.cursorStyle = TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR
        emu.setCursorStyle()
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR, emu.cursorStyle)
    }

    @Test
    fun decscusrShapeOverridesTheClientPreferenceOnce() {
        val client = StubClient(TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK)
        val emu = newEmulator(client = client)

        emu.feed("\u001B[6 q")
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR, emu.cursorStyle)

        // A styling reload re-applies the preference; a later DECSCUSR wins again.
        emu.setCursorStyle()
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK, emu.cursorStyle)
        emu.feed("\u001B[4 q")
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE, emu.cursorStyle)
    }

    @Test
    fun newCursorStylesAreAcceptedAndRestoredAfterDecscusr() {
        val client = StubClient(TerminalEmulator.TERMINAL_CURSOR_STYLE_HOLLOW_BLOCK)
        val emu = newEmulator(client = client)
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_HOLLOW_BLOCK, emu.cursorStyle)

        client.cursorStyle = TerminalEmulator.TERMINAL_CURSOR_STYLE_DOUBLE_UNDERLINE
        emu.setCursorStyle()
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_DOUBLE_UNDERLINE, emu.cursorStyle)

        emu.feed("\u001B[6 q")
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR, emu.cursorStyle)

        emu.feed("\u001B[0 q")
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_DOUBLE_UNDERLINE, emu.cursorStyle)

        client.cursorStyle = TerminalEmulator.TERMINAL_CURSOR_STYLE_HOLLOW_BAR
        emu.setCursorStyle()
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_HOLLOW_BAR, emu.cursorStyle)
    }

    @Test
    fun decscusrResetRestoresTheClientStyle() {
        val client = StubClient(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE)
        val emu = newEmulator(client = client)

        emu.feed("\u001B[5 q")
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR, emu.cursorStyle)

        emu.feed("\u001B[0 q")
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE, emu.cursorStyle)
    }

    @Test
    fun clientReloadDuringAnOverrideIsReapplied() {
        val client = StubClient(TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK)
        val emu = newEmulator(client = client)

        emu.feed("\u001B[5 q")
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR, emu.cursorStyle)

        emu.setCursorStyle()
        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK, emu.cursorStyle)

        emu.feed("x")
        assertEquals("an active override must win again after a client reload", TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR, emu.cursorStyle)
    }

    @Test
    fun sameShapeIsReappliedAfterReset() {
        val client = StubClient(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE)
        val emu = newEmulator(client = client)

        emu.feed("\u001B[5 q")
        emu.feed("\u001B[0 q")
        emu.feed("\u001B[5 q")

        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR, emu.cursorStyle)
    }

    @Test
    fun resetWithoutOverrideKeepsTheClientStyle() {
        val client = StubClient(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE)
        val emu = newEmulator(client = client)

        emu.feed("\u001B[0 q")

        assertEquals(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE, emu.cursorStyle)
    }

    @Test
    fun outputChunksDoNotCountAsScrolls() {
        val emu = newEmulator(columns = 10, rows = 4)

        emu.feed("abc")
        assertEquals(0, emu.scrollCounter)
        assertEquals(0L, emu.changeCounter)

        emu.feed("\r\ndef")
        assertEquals(0, emu.scrollCounter)

        emu.feed("\r\n\r\n\r\n")
        assertTrue("rows that leave the screen must count as a scroll", emu.scrollCounter > 0)
        assertTrue("a scroll must force a full repaint", emu.changeCounter > 0)
    }

    @Test
    fun dirtyRowsFollowContentNotWriteChunks() {
        val emu = newEmulator(columns = 10, rows = 3)
        emu.feed("abc")

        assertTrue("an untracked row is reported dirty", emu.screen.isRowDirty(0))
        assertTrue("an untracked row is reported dirty", emu.screen.isRowDirty(1))
        emu.screen.clearDirtyState()
        assertFalse(emu.screen.isRowDirty(0))
        assertFalse(emu.screen.isRowDirty(1))

        emu.feed("d")
        assertTrue("the written row is dirty", emu.screen.isRowDirty(0))
        assertFalse("the untouched row stays clean", emu.screen.isRowDirty(1))
    }

    @Test
    fun sgrMouseReleaseKeepsTheButtonIdentity() {
        val output = FakeTerminalOutput()
        val emu = newEmulator(output = output)
        emu.feed("\u001B[?1000h\u001B[?1006h")
        output.written.setLength(0)

        val rightButton = 2
        emu.sendMouseEvent(rightButton, 3, 4, true)
        emu.sendMouseEvent(rightButton, 3, 4, false)

        assertEquals("\u001B[<2;3;4M\u001B[<2;3;4m", output.written.toString())
    }

    @Test
    fun linkRegistryStaysBounded() {
        val emu = newEmulator(columns = 4, rows = 2)
        emu.screen.maxLinkIds = 2
        emu.feed(link("https://a.example", "a") + link("https://b.example", "b"))

        assertTrue(emu.screen.getLinkIdAt(0, 0) != 0)
        val secondId = emu.screen.getLinkIdAt(0, 1)
        assertTrue(secondId != 0)

        emu.feed("\u001B[1;1H" + link("https://c.example", "c"))
        val thirdId = emu.screen.getLinkIdAt(0, 0)
        assertNull("the overflowing registry is dropped", emu.screen.getLink(secondId))
        assertEquals("https://c.example", emu.screen.getLink(thirdId))
    }

    @Test
    fun shrinkAndGrowKeepTheBottomRowsVisible() {
        val emu = newEmulator(columns = 10, rows = 4)
        emu.feed("one\r\ntwo\r\nthree\r\nfour")

        emu.resize(10, 2, 10, 20)
        assertEquals("the rows that left the screen stay in the transcript", 2, emu.screen.activeTranscriptRows)
        assertEquals("three", rowText(emu, 0))
        assertEquals("four", rowText(emu, 1))

        emu.resize(10, 4, 10, 20)
        assertEquals("growing pulls the transcript back onto the screen", 0, emu.screen.activeTranscriptRows)
        assertEquals("one", rowText(emu, 0))
        assertEquals("four", rowText(emu, 3))
    }

    @Test
    fun activeRowsCountsTheTranscript() {
        val emu = newEmulator(columns = 10, rows = 4)
        emu.feed("one\r\ntwo\r\nthree\r\nfour\r\nfive\r\nsix")

        // Selection and the scrollbar clamp against the whole buffer: visible rows plus the rows
        // that have scrolled off. Reporting only the visible rows caps a drag at the viewport.
        assertEquals(2, emu.screen.activeTranscriptRows)
        assertEquals(emu.mRows + emu.screen.activeTranscriptRows, emu.screen.activeRows)
    }

    @Test
    fun selectionReturnsVisibleText() {
        val emu = newEmulator(columns = 10, rows = 2)
        emu.feed("abc")
        assertEquals("abc", emu.screen.getSelectedText(0, 0, 3, 0))
    }

    @Test
    fun oscTitleChangeNotifiesTheSessionClient() {
        val output = RecordingOutput()
        val emu = newEmulator(output = output)

        emu.feed("\u001B]0;build\u0007")
        assertEquals(listOf<Pair<String?, String?>>(null to "build"), output.titles)
        assertEquals("build", emu.getTitle())

        emu.feed("\u001B]0;build\u0007")
        assertEquals("an unchanged title is not reported twice", 1, output.titles.size)

        emu.reset()
        emu.feed("\u001B]0;build\u0007")
        assertEquals("a reset must not re-report an unchanged title", 1, output.titles.size)

        emu.feed("\u001B]0;foo\u0007")
        assertEquals(listOf<Pair<String?, String?>>(null to "build", "build" to "foo"), output.titles)
    }

    @Test
    fun cursorUpAtTopStopsAtTheMarginInsteadOfScrollingDown() {
        val emu = newEmulator(columns = 10, rows = 4)
        emu.feed("L1\r\nL2\r\nL3\r\nL4")

        emu.feed("\u001B[1;1H\u001B[A")

        assertEquals(0, emu.cursorRow)
        val text = emu.screen.getTranscriptTextWithFullLinesJoined()
        for (line in listOf("L1", "L2", "L3", "L4")) {
            assertTrue("missing $line after cursor-up at top:\n$text", text.contains(line))
        }
    }

    @Test
    fun oversizedCursorUpClampsToTheTopMargin() {
        val emu = newEmulator(columns = 10, rows = 5)
        emu.feed("L1\r\nL2\r\nL3\r\nL4\r\nL5")

        emu.feed("\u001B[3A")
        assertEquals(1, emu.cursorRow)

        emu.feed("\u001B[9A")
        assertEquals(0, emu.cursorRow)
        assertTrue(emu.screen.getTranscriptTextWithFullLinesJoined().contains("L5"))
    }

    @Test
    fun splitCursorUpSequenceStillClampsAtTheTop() {
        val emu = newEmulator(columns = 10, rows = 4)
        emu.feed("L1\r\nL2\r\nL3\r\nL4")
        for (ch in "\u001B[1;1H\u001B[2A") emu.feed(ch.toString())

        assertEquals(0, emu.cursorRow)
        assertTrue(emu.screen.getTranscriptTextWithFullLinesJoined().contains("L4"))
    }

    private fun rowText(emu: TerminalEmulator, row: Int): String =
        String(emu.screen.snapshotRow(row).text).trim()

    private fun link(url: String, text: String): String =
        "\u001B]8;;$url\u001B\\$text\u001B]8;;\u001B\\"
}
