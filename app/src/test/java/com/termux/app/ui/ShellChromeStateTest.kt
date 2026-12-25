package com.termux.app.ui

import com.termux.app.ui.theme.chromeSurfaceAlpha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellChromeStateTest {

    @Test
    fun `transparency maps to the inverse background alpha`() {
        assertEquals(1f, chromeBackgroundAlpha(0), 0f)
        assertEquals(0.7f, chromeBackgroundAlpha(30), 0f)
        assertEquals(0f, chromeBackgroundAlpha(100), 0f)
    }

    @Test
    fun `transparency is clamped at full transparency`() {
        assertEquals(0f, chromeBackgroundAlpha(100), 0f)
        assertEquals(0f, chromeBackgroundAlpha(250), 0f)
        assertEquals(1f, chromeBackgroundAlpha(-10), 0f)
    }

    @Test
    fun `surface alpha fades all the way to transparent`() {
        assertEquals(1f, chromeSurfaceAlpha(0), 0f)
        assertEquals(0.5f, chromeSurfaceAlpha(50), 0f)
        assertEquals(0f, chromeSurfaceAlpha(100), 0f)
        assertEquals(0f, chromeSurfaceAlpha(150), 0f)
    }

    @Test
    fun `contrast warning starts above the safe transparency threshold`() {
        assertFalse(chromeTransparencyNeedsContrastWarning(0))
        assertFalse(chromeTransparencyNeedsContrastWarning(30))
        assertTrue(chromeTransparencyNeedsContrastWarning(31))
        assertTrue(chromeTransparencyNeedsContrastWarning(100))
    }

    @Test
    fun `a bell flash starts on and clears`() {
        val state = ShellChromeState()
        assertEquals(false, state.bellFlash)

        state.flashBell()
        assertEquals(true, state.bellFlash)
        assertEquals(1, state.bellSequence)

        state.clearBellFlash()
        assertEquals(false, state.bellFlash)
        assertEquals(1, state.bellSequence)
    }

    @Test
    fun `a repeated bell bumps the sequence so the host restarts its timer`() {
        val state = ShellChromeState()
        state.flashBell()
        state.flashBell()
        assertEquals(2, state.bellSequence)
    }

    @Test
    fun `state clamps the stored percentage`() {
        val state = ShellChromeState()
        assertEquals(30, state.barTransparencyPercent)

        state.update(60)
        assertEquals(60, state.barTransparencyPercent)

        state.update(-5)
        assertEquals(0, state.barTransparencyPercent)

        state.update(100)
        assertEquals(100, state.barTransparencyPercent)

        state.update(150)
        assertEquals(100, state.barTransparencyPercent)
    }
}
