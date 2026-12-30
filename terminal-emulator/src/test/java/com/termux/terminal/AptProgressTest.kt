package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * apt's Dpkg::Progress-Fancy draws its status row on the bottom line after reserving that line
 * with DECSTBM `CSI 0;<rows - 1>r`. Zero margins are VT defaults, so the progress row must stay
 * intact while package lines scroll above it.
 */
class AptProgressTest {

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray()
        append(bytes, bytes.size)
    }

    private fun rowText(emu: TerminalEmulator, row: Int): String =
        String(emu.screen.snapshotRow(row).text).trim()

    private fun progressLine(percent: Int, columns: Int = 60): String {
        val label = "Progress: [" + percent.toString().padStart(3) + "%]"
        val innerBar = columns - 4 - label.length - 2
        val done = Math.floor(percent / 100.0 * innerBar).toInt()
        return label + " [" + "#".repeat(done) + ".".repeat(innerBar - done) + "]"
    }

    private fun drawStatus(percent: Int, columns: Int = 60): String {
        val label = "Progress: [" + percent.toString().padStart(3) + "%]"
        val innerBar = columns - 4 - label.length - 2
        val done = Math.floor(percent / 100.0 * innerBar).toInt()
        val bar = "[" + "#".repeat(done) + ".".repeat(innerBar - done) + "]"
        return "\u001B7\u001B[6;0f\u001B[42m\u001B[30m$label\u001B[49m\u001B[39m $bar \u001B8"
    }

    private fun aptSessionText(): String = buildString {
        append("l1\r\nl2\r\nl3\r\nl4\r\nl5\r\nl6\r\n")
        // apt's PackageManagerFancy::SetupTerminalScrollArea(6):
        // newline, save, DECSTBM 0;5, restore, cursor up one.
        append("\n\u001B7\u001B[0;5r\u001B8\u001B[1A")
        append(drawStatus(20))
        append("Unpacking nodejs (26.15.0-1) over (26.15.0) ...\r\n")
        append(drawStatus(40))
        append("Setting up nodejs (26.15.0-1) ...\r\n")
    }

    private fun assertAptProgressVisible(emu: TerminalEmulator) {
        assertEquals("Setting up nodejs (26.15.0-1) ...", rowText(emu, 3))
        assertEquals(progressLine(40), rowText(emu, 5))
        val transcript = emu.screen.getTranscriptTextWithFullLinesJoined()
        for (line in listOf(
            "l1", "l2", "l3", "l4", "l5", "l6",
            "Unpacking nodejs (26.15.0-1) over (26.15.0) ...",
            "Setting up nodejs (26.15.0-1) ...",
        )) {
            assertTrue("missing \"$line\" from transcript:\n$transcript", transcript.contains(line))
        }
    }

    @Test
    fun aptFancyProgressStaysOnItsReservedBottomRow() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 60, 6, 10, 20, 100, null)
        emu.feed(aptSessionText())

        assertAptProgressVisible(emu)
    }

    @Test
    fun aptFancyProgressSurvivesEveryChunkBoundary() {
        val text = aptSessionText()
        for (split in 1 until text.length) {
            val emu = TerminalEmulator(FakeTerminalOutput(), 60, 6, 10, 20, 100, null)
            emu.feed(text.substring(0, split))
            emu.feed(text.substring(split))

            assertAptProgressVisible(emu)
        }
    }
}
