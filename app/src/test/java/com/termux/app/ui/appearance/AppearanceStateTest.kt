package com.termux.app.ui.appearance

import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT

import com.termux.app.domain.appearance.ColorSchemes

import com.termux.app.domain.appearance.TerminalColorSet

import com.termux.app.domain.appearance.TerminalAppearance

import com.termux.app.domain.appearance.colorLabel
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.CursorBlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the staged appearance state: load/apply/discard/reset, the dirty flag, and the
 * cursor style/blink mappings the store and screen rely on.
 */
class AppearanceStateTest {

    private fun color(hex: Int) = hex

    private fun appearance(
        foreground: Int = 0xffffffff.toInt(),
        fontPath: String? = null,
        fontSize: Int = 14,
        cursorStyle: CursorStyle? = CursorStyle.BLOCK,
        cursorBlinkRate: Int? = 0,
        ligatures: Boolean = true,
    ) = TerminalAppearance(
        colors = TerminalColorSet(
            foreground = foreground,
            background = 0xff000000.toInt(),
            cursor = 0xffffffff.toInt(),
            ansi = List(256) { it },
        ),
        fontPath = fontPath,
        fontSize = fontSize,
        cursorStyle = cursorStyle,
        cursorBlinkRate = cursorBlinkRate,
        ligatures = ligatures,
    )

    @Test
    fun `loaded appearance is the draft and starts clean`() {
        val state = AppearanceState(appearance())
        assertEquals(appearance(), state.loaded)
        assertEquals(appearance(), state.draft)
        assertFalse(state.isDirty)
    }

    @Test
    fun `load replaces both loaded and draft and clears dirty`() {
        val state = AppearanceState(appearance())
        state.setForeground(0xff123456.toInt())
        assertTrue(state.isDirty)

        val read = appearance(foreground = 0xffabcdef.toInt())
        state.load(read)

        assertEquals(read, state.loaded)
        assertEquals(read, state.draft)
        assertFalse(state.isDirty)
    }

    @Test
    fun `editing the draft marks the state dirty`() {
        val state = AppearanceState(appearance())
        state.setForeground(0xff112233.toInt())

        assertTrue(state.isDirty)
        assertEquals(0xff112233.toInt(), state.draft.colors.foreground)
        assertEquals(0xffffffff.toInt(), state.loaded.colors.foreground)
    }

    @Test
    fun `apply commits the draft and clears dirty`() {
        val state = AppearanceState(appearance())
        state.setForeground(0xff112233.toInt())
        state.apply()

        assertEquals(0xff112233.toInt(), state.loaded.colors.foreground)
        assertEquals(state.draft, state.loaded)
        assertFalse(state.isDirty)
    }

    @Test
    fun `discard restores the loaded appearance`() {
        val state = AppearanceState(appearance())
        state.setForeground(0xff112233.toInt())
        state.setFontSize(30)
        state.discard()

        assertEquals(0xffffffff.toInt(), state.draft.colors.foreground)
        assertEquals(14, state.draft.fontSize)
        assertFalse(state.isDirty)
    }

    @Test
    fun `reset to default restores the Termux default colors and clears the cursor overrides`() {
        val state = AppearanceState(appearance(fontPath = "/tmp/my.ttf", fontSize = 22, cursorStyle = CursorStyle.BAR, cursorBlinkRate = 500))
        state.setBackground(0xffffffff.toInt())
        state.setAnsiColor(3, 0xff00ff00.toInt())

        state.resetToDefault()

        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors, state.draft.colors)
        // Default means "follow termux.properties", so Reset must not pin a cursor value.
        assertNull(state.draft.cursorStyle)
        assertNull(state.draft.cursorBlinkRate)
        assertTrue(state.isDirty)
    }

    @Test
    fun `reset to default keeps the font family and size`() {
        val state = AppearanceState(appearance(fontPath = "/tmp/my.ttf", fontSize = 22))
        state.resetToDefault()

        assertEquals("/tmp/my.ttf", state.draft.fontPath)
        assertEquals(22, state.draft.fontSize)
    }

    @Test
    fun `set ansi color replaces only the addressed index`() {
        val state = AppearanceState(appearance())
        state.setAnsiColor(5, 0xff00ff00.toInt())
        state.setAnsiColor(200, 0xff00ff00.toInt())

        assertEquals(0xff00ff00.toInt(), state.draft.colors.ansi[5])
        assertEquals(0xff00ff00.toInt(), state.draft.colors.ansi[200])
        assertEquals(4, state.draft.colors.ansi[4])
        assertEquals(INDEXED_COLOR_COUNT, state.draft.colors.ansi.size)
    }

    @Test
    fun `set ansi color rejects an out of range index`() {
        val state = AppearanceState(appearance())
        assertThrows(IllegalArgumentException::class.java) { state.setAnsiColor(256, 0xff000000.toInt()) }
        assertThrows(IllegalArgumentException::class.java) { state.setAnsiColor(-1, 0xff000000.toInt()) }
    }

    @Test
    fun `a color set requires exactly two hundred fifty six indexed colors`() {
        assertThrows(IllegalArgumentException::class.java) {
            TerminalColorSet(0xff000000.toInt(), 0xff000000.toInt(), 0xff000000.toInt(), List(255) { 0 })
        }
    }

    // --- colour labels -----------------------------------------------------------------------

    @Test
    fun `color label names the ANSI colours`() {
        assertEquals("ANSI 0 · Black", colorLabel(0))
        assertEquals("ANSI 1 · Red", colorLabel(1))
        assertEquals("ANSI 7 · White", colorLabel(7))
        assertEquals("ANSI 8 · Bright Black", colorLabel(8))
        assertEquals("ANSI 9 · Bright Red", colorLabel(9))
        assertEquals("ANSI 15 · Bright White", colorLabel(15))
    }

    @Test
    fun `color label describes the RGB cube by coordinate`() {
        assertEquals("RGB cube · red=0 green=0 blue=0", colorLabel(16))
        assertEquals("RGB cube · red=0 green=0 blue=5", colorLabel(21))
        assertEquals("RGB cube · red=2 green=3 blue=4", colorLabel(16 + 2 * 36 + 3 * 6 + 4))
        assertEquals("RGB cube · red=5 green=5 blue=5", colorLabel(231))
    }

    @Test
    fun `color label describes the grayscale ramp`() {
        assertEquals("Grayscale · step 1 of 24", colorLabel(232))
        assertEquals("Grayscale · step 4 of 24", colorLabel(235))
        assertEquals("Grayscale · step 24 of 24", colorLabel(255))
    }

    @Test
    fun `color label rejects an out of range index`() {
        assertThrows(IllegalArgumentException::class.java) { colorLabel(-1) }
        assertThrows(IllegalArgumentException::class.java) { colorLabel(256) }
    }

    @Test
    fun `cursor style maps engine values and falls back to block`() {
        assertEquals(CursorStyle.BLOCK, CursorStyle.fromValue(0))
        assertEquals(CursorStyle.UNDERLINE, CursorStyle.fromValue(1))
        assertEquals(CursorStyle.BAR, CursorStyle.fromValue(2))
        assertEquals(CursorStyle.BLOCK, CursorStyle.fromValue(3))
        assertEquals(CursorStyle.BLOCK, CursorStyle.fromValue(-1))
        assertEquals(CursorStyle.BLOCK, CursorStyle.fromValue(null))
        assertEquals(0, CursorStyle.BLOCK.value)
        assertEquals(1, CursorStyle.UNDERLINE.value)
        assertEquals(2, CursorStyle.BAR.value)
    }

    @Test
    fun `blink rate is sanitized to zero or the engine range`() {
        assertEquals(0, CursorBlink.sanitize(0))
        assertEquals(100, CursorBlink.sanitize(100))
        assertEquals(750, CursorBlink.sanitize(750))
        assertEquals(2000, CursorBlink.sanitize(2000))
        assertEquals(0, CursorBlink.sanitize(99))
        assertEquals(0, CursorBlink.sanitize(2001))
        assertEquals(0, CursorBlink.sanitize(-5))
    }

    @Test
    fun `setting a blink rate outside the engine range disables blinking`() {
        val state = AppearanceState(appearance())
        state.setCursorBlinkRate(50)
        assertEquals(0, state.draft.cursorBlinkRate)

        state.setCursorBlinkRate(600)
        assertEquals(600, state.draft.cursorBlinkRate)
    }

    @Test
    fun `a cursor override can be cleared back to the default`() {
        val state = AppearanceState(appearance(cursorStyle = CursorStyle.BAR, cursorBlinkRate = 600))

        state.setCursorStyle(null)
        state.setCursorBlinkRate(null)

        assertNull(state.draft.cursorStyle)
        assertNull(state.draft.cursorBlinkRate)
    }

    @Test
    fun `clearing an override that was never set is not a change`() {
        val state = AppearanceState(appearance(cursorStyle = null, cursorBlinkRate = null))

        state.setCursorStyle(null)
        state.setCursorBlinkRate(null)

        assertFalse(state.isDirty)
    }

    @Test
    fun `setting a font path can clear it`() {
        val state = AppearanceState(appearance(fontPath = "/tmp/my.ttf"))
        assertEquals("/tmp/my.ttf", state.draft.fontPath)
        state.setFontPath(null)
        assertNull(state.draft.fontPath)
    }

    @Test
    fun `staging the ligature flag marks the state dirty`() {
        val state = AppearanceState(appearance())
        state.setLigatures(false)
        assertFalse(state.draft.ligatures)
        assertTrue(state.isDirty)
    }

    @Test
    fun `groups split dark and light`() {
        val groups = groupPresets(listOf(ColorSchemes.SOLARIZED_DARK, ColorSchemes.SOLARIZED_LIGHT))
        assertEquals(listOf(false, true), groups.map { it.light })
        assertEquals(listOf(ColorSchemes.SOLARIZED_DARK), groups[0].presets)
        assertEquals(listOf(ColorSchemes.SOLARIZED_LIGHT), groups[1].presets)
    }

    @Test
    fun `every preset appears in exactly one group`() {
        val grouped = groupPresets(ColorSchemes.presets).flatMap { it.presets }
        assertEquals(ColorSchemes.presets.size, grouped.size)
        assertEquals(ColorSchemes.presets.toSet(), grouped.toSet())
    }

    @Test
    fun `an empty preset list has no groups`() {
        assertEquals(emptyList<PresetGroup>(), groupPresets(emptyList()))
    }

    @Test
    fun `reset leaves the ligature flag alone`() {
        // Reset is documented as leaving the font settings (family, size) alone, so the toggle is not reset.
        val state = AppearanceState(appearance(ligatures = false))
        state.setForeground(0xff123456.toInt())
        state.resetToDefault()
        assertFalse(state.draft.ligatures)
    }

    @Test
    fun busyFlagTracksInFlightDiskWork() {
        val state = AppearanceState(appearance())
        assertFalse(state.busy)
        state.markBusy(true)
        assertTrue("the screen disables apply and font pick while disk work runs", state.busy)
        state.markBusy(false)
        assertFalse(state.busy)
    }

    @Test
    fun `publishing an applied value keeps a draft edited during the write`() {
        val state = AppearanceState(appearance())
        val written = appearance(fontSize = 18)
        state.setFontSize(24)

        state.publishApplied(written, keepDraft = true)

        assertEquals("the applied value follows the written files", written, state.loaded)
        assertEquals("the edit made during the write survives", 24, state.draft.fontSize)
        assertTrue("the screen stays dirty so the edit can be applied", state.isDirty)
    }
}
