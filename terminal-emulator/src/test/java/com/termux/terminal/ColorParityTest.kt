package com.termux.terminal

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Properties

/**
 * Pins the color contract the old in-house engine had: SGR colors land in `TextStyle` with the
 * same encoding, OSC overrides reach `TerminalColors`, OSC resets restore the scheme defaults, and
 * a real palette change reaches `TerminalOutput.onColorsChanged` exactly once per output chunk.
 */
class ColorParityTest {

    private class CountingOutput : TerminalOutput() {
        var colorsChanged = 0
        override fun write(data: ByteArray, offset: Int, count: Int) {}
        override fun titleChanged(oldTitle: String?, newTitle: String?) {}
        override fun onCopyTextToClipboard(text: String?) {}
        override fun onPasteTextFromClipboard() {}
        override fun onBell() {}
        override fun onColorsChanged() {
            colorsChanged++
        }
    }

    private lateinit var output: CountingOutput
    private lateinit var emulator: TerminalEmulator

    @Before
    fun setUp() {
        TerminalColors.COLOR_SCHEME.updateWith(Properties())
        output = CountingOutput()
        emulator = TerminalEmulator(output, 20, 6, 10, 20, 100, null)
    }

    @After
    fun restoreScheme() {
        TerminalColors.COLOR_SCHEME.updateWith(Properties())
    }

    private fun feed(text: String) {
        emulator.feedOsc(text)
    }

    private fun TerminalEmulator.feedOsc(text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        append(bytes, bytes.size)
    }

    @Test
    fun resetDropsEngineOverrides() {
        emulator.feedOsc("\u001B]4;1;#ff0000\u001B\\")
        emulator.feedOsc("\u001B]10;rgb:ffff/0000/0000\u001B\\")
        assertEquals(0xffff0000.toInt(), emulator.mColors.mCurrentColors[1])

        val notificationsBeforeReset = output.colorsChanged
        emulator.reset()

        assertEquals(notificationsBeforeReset + 1, output.colorsChanged)
        assertEquals(
            TerminalColors.COLOR_SCHEME.mDefaultColors[1],
            emulator.mColors.mCurrentColors[1],
        )
        assertEquals(
            TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_FOREGROUND],
            emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND],
        )
    }

    @Test
    fun reloadColorSchemeDropsEngineOverrides() {
        val reloadOutput = CountingOutput()
        val emu = TerminalEmulator(reloadOutput, 20, 6, 10, 20, 100, null)
        emu.feedOsc("\u001B]4;1;#ff0000\u001B\\")
        emu.feedOsc("\u001B]10;rgb:ffff/0000/0000\u001B\\")
        assertEquals(0xffff0000.toInt(), emu.mColors.mCurrentColors[1])

        TerminalColors.COLOR_SCHEME.updateWith(
            Properties().apply { setProperty("color1", "#123456") },
        )
        val notificationsBeforeReload = reloadOutput.colorsChanged
        emu.reloadColorScheme()

        assertEquals(notificationsBeforeReload + 1, reloadOutput.colorsChanged)
        assertEquals(0xff123456.toInt(), emu.mColors.mCurrentColors[1])
        assertEquals(
            TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_FOREGROUND],
            emu.mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND],
        )

        val state = emu.johNan.screenState.value
        assertTrue("the engine must drop palette overrides", state.dynamicPaletteOverrides.isEmpty())
        assertNull("the engine must drop the foreground override", state.dynamicForegroundRgb)

        val notificationsAfterReload = reloadOutput.colorsChanged
        emu.feedOsc("x")
        assertEquals("a later output chunk must not resurrect the override", 0xff123456.toInt(), emu.mColors.mCurrentColors[1])
        assertEquals(notificationsAfterReload, reloadOutput.colorsChanged)
    }

    @Test
    fun reloadDuringIncompleteEscapeDropsOverridesAfterNextChunk() {
        val reloadOutput = CountingOutput()
        val emu = TerminalEmulator(reloadOutput, 20, 6, 10, 20, 100, null)
        emu.feedOsc("\u001B]4;1;#ff0000\u001B\\")
        emu.feedOsc("\u001B]10;rgb:ffff/0000\u001B\\")
        assertEquals(0xffff0000.toInt(), emu.mColors.mCurrentColors[1])
        emu.feedOsc("\u001B[3")
        TerminalColors.COLOR_SCHEME.updateWith(
            Properties().apply { setProperty("color1", "#123456") },
        )
        val notificationsBeforeReload = reloadOutput.colorsChanged
        emu.reloadColorScheme()
        assertEquals(0xff123456.toInt(), emu.mColors.mCurrentColors[1])
        assertEquals(notificationsBeforeReload + 1, reloadOutput.colorsChanged)

        emu.feedOsc("1m\u001B\\x")
        val state = emu.johNan.screenState.value
        assertTrue("the engine must drop palette overrides", state.dynamicPaletteOverrides.isEmpty())
        assertNull("the engine must drop the foreground override", state.dynamicForegroundRgb)
        assertNull("the engine must drop the background override", state.dynamicBackgroundRgb)
        assertNull("the engine must drop the cursor override", state.dynamicCursorRgb)
        assertEquals(0xff123456.toInt(), emu.mColors.mCurrentColors[1])
        assertEquals(notificationsBeforeReload + 1, reloadOutput.colorsChanged)
    }

    @Test
    fun reloadWithoutOverridesNotifiesOnce() {
        val before = output.colorsChanged
        emulator.reloadColorScheme()
        assertEquals(before + 1, output.colorsChanged)
        feed("x")
        assertEquals(before + 1, output.colorsChanged)
    }

    @Test
    fun schemeChangeReachesAnotherSessionOnItsNextOutput() {
        val otherOutput = CountingOutput()
        val other = TerminalEmulator(otherOutput, 20, 6, 10, 20, 100, null)

        TerminalColors.COLOR_SCHEME.updateWith(
            Properties().apply { setProperty("color1", "#654321") },
        )
        val bytes = "x".toByteArray(StandardCharsets.UTF_8)
        other.append(bytes, bytes.size)

        assertEquals(0xff654321.toInt(), other.mColors.mCurrentColors[1])
    }

    private fun style(): Long = emulator.screen.snapshotRow(0).styles[0]

    @Test
    fun sgrIndexedForeground() {
        feed("\u001B[2J\u001B[H\u001B[31mX")
        assertEquals(1, TextStyle.decodeForeColor(style()))
        feed("\u001B[2J\u001B[H\u001B[91mX")
        assertEquals(9, TextStyle.decodeForeColor(style()))
        feed("\u001B[2J\u001B[H\u001B[39mX")
        assertEquals(TextStyle.COLOR_INDEX_FOREGROUND, TextStyle.decodeForeColor(style()))
    }

    @Test
    fun sgrIndexedBackground() {
        feed("\u001B[2J\u001B[H\u001B[41mX")
        assertEquals(1, TextStyle.decodeBackColor(style()))
        feed("\u001B[2J\u001B[H\u001B[101mX")
        assertEquals(9, TextStyle.decodeBackColor(style()))
        feed("\u001B[2J\u001B[H\u001B[49mX")
        assertEquals(TextStyle.COLOR_INDEX_BACKGROUND, TextStyle.decodeBackColor(style()))
    }

    @Test
    fun sgr256Colors() {
        feed("\u001B[38;5;196mX")
        assertEquals(196, TextStyle.decodeForeColor(style()))
        feed("\u001B[2J\u001B[H\u001B[48;5;21mX")
        assertEquals(21, TextStyle.decodeBackColor(style()))
    }

    @Test
    fun sgr24BitColor() {
        feed("\u001B[38;2;10;20;30mX")
        assertEquals(0xff0a141e.toInt(), TextStyle.decodeForeColor(style()))
        feed("\u001B[2J\u001B[H\u001B[48;2;10;20;30mX")
        assertEquals(0xff0a141e.toInt(), TextStyle.decodeBackColor(style()))
    }

    @Test
    fun boldKeepsIndex() {
        feed("\u001B[1;31mX")
        val style = style()
        assertEquals(1, TextStyle.decodeForeColor(style))
        assertNotEquals(0, TextStyle.decodeEffect(style) and TextStyle.CHARACTER_ATTRIBUTE_BOLD)
    }

    @Test
    fun osc4UpdatesPalette() {
        val before = emulator.mColors.changeCounter
        feed("\u001B]4;1;#ff0000\u001B\\")
        assertEquals(0xffff0000.toInt(), emulator.mColors.mCurrentColors[1])
        assertEquals(1, output.colorsChanged)
        assertEquals(before + 1, emulator.mColors.changeCounter)
    }

    @Test
    fun osc104SingleRestoresOne() {
        feed("\u001B]4;1;#ff0000\u001B\\")
        feed("\u001B]104;1\u001B\\")
        assertEquals(
            TerminalColors.COLOR_SCHEME.mDefaultColors[1],
            emulator.mColors.mCurrentColors[1],
        )
        assertEquals(2, output.colorsChanged)
    }

    @Test
    fun osc104BareRestoresAll() {
        feed("\u001B]4;1;#ff0000\u001B\\")
        feed("\u001B]4;2;#00ff00\u001B\\")
        feed("\u001B]104\u001B\\")
        for (i in 0 until 256) {
            assertEquals(
                "palette index $i must be back to the scheme",
                TerminalColors.COLOR_SCHEME.mDefaultColors[i],
                emulator.mColors.mCurrentColors[i],
            )
        }
    }

    @Test
    fun oscSpecialColorsAndResets() {
        feed("\u001B]10;rgb:ffff/0000/0000\u001B\\")
        feed("\u001B]11;rgb:0000/ffff/0000\u001B\\")
        feed("\u001B]12;rgb:0000/0000/ffff\u001B\\")
        assertEquals(
            0xffff0000.toInt(),
            emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND],
        )
        assertEquals(
            0xff00ff00.toInt(),
            emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND],
        )
        assertEquals(
            0xff0000ff.toInt(),
            emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR],
        )

        feed("\u001B]110\u001B\\")
        feed("\u001B]111\u001B\\")
        feed("\u001B]112\u001B\\")
        assertEquals(
            TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_FOREGROUND],
            emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND],
        )
        assertEquals(
            TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_BACKGROUND],
            emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND],
        )
        assertEquals(
            TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_CURSOR],
            emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR],
        )
    }

    @Test
    fun repeatedOverrideNotifiesOnce() {
        val before = emulator.mColors.changeCounter
        feed("\u001B]4;1;#ff0000\u001B\\")
        feed("\u001B]4;1;#ff0000\u001B\\")
        assertEquals(1, output.colorsChanged)
        assertEquals(before + 1, emulator.mColors.changeCounter)
    }

    @Test
    fun plainOutputDoesNotNotify() {
        val before = emulator.mColors.changeCounter
        feed("plain")
        assertEquals(0, output.colorsChanged)
        assertEquals(before, emulator.mColors.changeCounter)
    }

    @Test
    fun twoColorChangesInOneChunkNotifyOnce() {
        feed("\u001B]4;1;#ff0000\u001B\\\u001B]4;2;#00ff00\u001B\\")
        assertEquals(1, output.colorsChanged)
    }

    @Test
    fun schemeChangeAppearsOnNextOutput() {
        TerminalColors.COLOR_SCHEME.updateWith(
            Properties().apply { setProperty("color1", "#123456") },
        )
        feed("x")
        assertEquals(0xff123456.toInt(), emulator.mColors.mCurrentColors[1])
    }
}
