package com.termux.view

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The code-point decision behind `TerminalKeyHandler.inputCodePoint`: control first, then the
 * external-keyboard normalisation, and only for a physical device.
 */
class KeyEventPolicyTest {

    @Test
    fun softKeyboardCodePointIsNotNormalised() {
        // 0x02DC is the dead-key tilde a physical keyboard reports; an IME sends it literally.
        assertEquals(0x02DC, KeyEventPolicy.resolve(0x02DC, false, 0))
    }

    @Test
    fun physicalKeyboardCodePointIsNormalised() {
        assertEquals('~'.code, KeyEventPolicy.resolve(0x02DC, false, 3))
    }

    @Test
    fun virtualKeyboardIsNotNormalised() {
        assertEquals(0x02DC, KeyEventPolicy.resolve(0x02DC, false, -1))
    }

    @Test
    fun controlIsAppliedForSoftKeyboardSource() {
        assertEquals(1, KeyEventPolicy.resolve('a'.code, true, 0))
    }

    @Test
    fun invalidCodePointIsReturnedUnchanged() {
        assertEquals(-1, KeyEventPolicy.resolve(-1, true, 3))
    }
}
