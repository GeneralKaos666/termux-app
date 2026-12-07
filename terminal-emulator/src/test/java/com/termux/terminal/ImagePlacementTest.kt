package com.termux.terminal

import com.johnan.terminal.core.TerminalColor
import com.johnan.terminal.core.TerminalImagePlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the facade's view of engine image placements: sixel and kitty payloads surface as
 * [ImagePlacementInfo] with absolute anchor lines, cell spans and z-order, and virtual placements
 * are exposed for placeholder rendering while normal passes filter them out.
 */
class ImagePlacementTest {

    @Test
    fun sixelCreatesPlacementAtCursor() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val bytes = "\u001BPq\"1;1;20;40#0;2;100;0;0#0BB\u001B\\".toByteArray()
        emu.append(bytes, bytes.size)

        val placements = emu.screen.getImagePlacements()
        assertEquals(1, placements.size)
        val placement = placements.single()
        assertEquals(0, placement.zIndex)
        assertEquals("a 20 px image over 10 px cells spans two columns", 2, placement.columns)
        assertEquals("a 40 px image over 20 px rows spans two rows", 2, placement.rows)
        assertEquals("the image anchors on the cursor row before the advance", 0, placement.anchorLine)
        assertEquals("the engine advances rows - 1 lines after a sixel", 1, emu.cursorRow)
        assertEquals(false, placement.isVirtual)
    }

    @Test
    fun alternateScreenAnchorsAreNormalizedToAbsoluteRows() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 10, 4, 10, 20, 100, null)
        val lines = (1..20).joinToString("\r\n") { it.toString() }
        val linesBytes = lines.toByteArray()
        emu.append(linesBytes, linesBytes.size)
        val altScreen = "\u001B[?1049h".toByteArray()
        emu.append(altScreen, altScreen.size)
        val before = emu.screen.activeTranscriptRows
        assertTrue("the test needs retained primary scrollback", before > 0)

        val payload = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val kitty = "\u001B_Ga=T,f=100,q=2,i=8,C=1;$payload\u001B\\".toByteArray()
        emu.append(kitty, kitty.size)

        val placement = emu.screen.getImagePlacements().single()
        assertEquals(
            "alt-screen anchors are screen rows; the facade must add the retained transcript",
            before + emu.cursorRow,
            placement.anchorLine,
        )
    }

    @Test
    fun graphicsVersionChangesForceARepaint() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val payload = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val beforePlacement = emu.changeCounter
        val kitty = "\u001B_Ga=T,f=100,q=2,i=9,C=1;$payload\u001B\\".toByteArray()
        emu.append(kitty, kitty.size)
        assertTrue("a placement without a cursor move must repaint", emu.changeCounter > beforePlacement)

        val beforeDelete = emu.changeCounter
        val delete = "\u001B_Ga=d,q=2,i=9\u001B\\".toByteArray()
        emu.append(delete, delete.size)
        assertTrue("a deletion must repaint", emu.changeCounter > beforeDelete)
    }

    @Test
    fun kittyPngCreatesPlacement() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val payload = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val bytes = "\u001B_Ga=T,f=100,i=7;$payload\u001B\\".toByteArray()
        emu.append(bytes, bytes.size)

        val placements = emu.screen.getImagePlacements()
        assertEquals(1, placements.size)
        assertEquals(7, placements.single().imageId)
        assertEquals(1, placements.single().columns)
        assertEquals(1, placements.single().rows)
    }

    @Test
    fun virtualPlacementsAreReturnedForPlaceholderRendering() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        emu.johNan.getScreenBuffer().addPlacement(
            TerminalImagePlacement(
                imageId = 99,
                anchorLine = 0,
                col = 0,
                cols = 1,
                rows = 1,
                isVirtual = true,
                placementId = 5,
            ),
        )
        emu.johNan.snapshotScreenState()

        val placement = emu.screen.getImagePlacements().single()
        assertEquals(99, placement.imageId)
        assertEquals(5, placement.placementId)
        assertTrue(placement.isVirtual)
    }

    @Test
    fun placeholderColorsResolveIds() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val screen = emu.screen

        assertEquals(7, screen.resolvePlaceholderImageId(TerminalColor.Rgb(0, 0, 7), 0))
        assertEquals(42, screen.resolvePlaceholderImageId(TerminalColor.Palette256(42), 0))
        assertEquals(0, screen.resolvePlaceholderImageId(TerminalColor.Default, 0))
        assertEquals(
            "the info MSB extends the 24-bit color id",
            0x1000007,
            screen.resolvePlaceholderImageId(TerminalColor.Rgb(0, 0, 7), 2 shl 20),
        )

        assertEquals(9, screen.resolvePlaceholderId(TerminalColor.Rgb(0, 0, 9)))
        assertEquals(3, screen.resolvePlaceholderId(TerminalColor.Standard(3)))
        assertEquals(0, screen.resolvePlaceholderId(TerminalColor.Default))
    }

    @Test
    fun placeholderCellsExposeResolvedIds() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 10, 4, 10, 20, 100, null)
        val rgba = ByteArray(4 * 2 * 4) { i ->
            when (i % 4) {
                0, 3 -> 0xFF.toByte()
                else -> 0
            }
        }
        val payload = java.util.Base64.getEncoder().encodeToString(rgba)
        val placeholder = "\uDBFB\uDEEE"
        val bytes = (
            "\u001B_Ga=t,f=32,s=4,v=2,i=7;$payload\u001B\\" +
                "\u001B_Ga=p,U=1,i=7,c=4,r=2\u001B\\" +
                "\u001B[38;2;0;0;7m" + placeholder.repeat(4)
            ).toByteArray()

        emu.append(bytes, bytes.size)

        val placement = emu.screen.getImagePlacements().single { it.isVirtual }
        assertTrue(placement.isVirtual)
        assertEquals(7, placement.imageId)

        val row = emu.screen.snapshotRow(0)
        for (column in 0 until 4) {
            assertEquals("column $column resolves the foreground image id", 7, row.placeholderImageId[column])
            assertEquals("no underline color means placement 0", 0, row.placeholderPlacementId[column])
            assertEquals(0, row.placeholderInfo[column])
        }
        assertEquals("cells after the placeholders stay normal", 0, row.placeholderImageId[4])
        assertEquals("the placeholder glyph is not drawn as text", ' ', row.text[0])
    }

    @Test
    fun relativePlacementsAreResolvedToAbsoluteAnchors() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val rgba = ByteArray(4 * 2 * 4) { i ->
            when (i % 4) {
                0, 3 -> 0xFF.toByte()
                else -> 0
            }
        }
        val payload = java.util.Base64.getEncoder().encodeToString(rgba)
        val bytes = (
            "\u001B_Ga=t,f=32,s=2,v=1,i=1;$payload\u001B\\" +
                "\u001B_Ga=p,i=1,c=2,r=1,C=1\u001B\\" +
                "\u001B_Ga=t,f=32,s=2,v=1,i=2;$payload\u001B\\" +
                "\u001B_Ga=p,i=2,P=1,H=3,V=1\u001B\\"
            ).toByteArray()

        emu.append(bytes, bytes.size)

        val child = emu.screen.getImagePlacements().single { it.imageId == 2 }
        assertEquals("relative rows resolve against the parent anchor", 1, child.anchorLine)
        assertEquals("relative columns resolve against the parent column", 3, child.column)
    }

    @Test
    fun placementsSnapshotIsStableUntilNextRead() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val bytes = "\u001BPq\"1;1;20;40#0;2;100;0;0#0BB\u001B\\".toByteArray()
        emu.append(bytes, bytes.size)

        val first = emu.screen.getImagePlacements()
        val payload = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val kitty = "\u001B_Ga=T,f=100,q=2,i=10,C=1;$payload\u001B\\".toByteArray()
        emu.append(kitty, kitty.size)
        val second = emu.screen.getImagePlacements()

        assertEquals("the snapshot must not change retroactively", 1, first.size)
        assertEquals(2, second.size)
    }
}
