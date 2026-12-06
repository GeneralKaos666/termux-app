package com.termux.terminal

import com.johnan.terminal.core.TerminalImagePlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the facade's view of engine image placements: sixel and kitty payloads surface as
 * [ImagePlacementInfo] with absolute anchor lines, cell spans and z-order, and virtual placements
 * stay invisible to the renderer.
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
        assertTrue("the cursor must end below the image", emu.cursorRow > 0)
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
    fun virtualPlacementsAreFilteredOut() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        emu.johNan.getScreenBuffer().addPlacement(
            TerminalImagePlacement(
                imageId = 99,
                anchorLine = 0,
                col = 0,
                cols = 1,
                rows = 1,
                isVirtual = true,
            ),
        )

        assertTrue(emu.screen.getImagePlacements().isEmpty())
    }

    @Test
    fun placementsSnapshotIsStableUntilNextRead() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val bytes = "\u001BPq\"1;1;20;40#0;2;100;0;0#0BB\u001B\\".toByteArray()
        emu.append(bytes, bytes.size)

        val first = emu.screen.getImagePlacements()
        val second = emu.screen.getImagePlacements()
        assertEquals(first.size, second.size)
        assertEquals(first.single().anchorLine, second.single().anchorLine)
    }
}
