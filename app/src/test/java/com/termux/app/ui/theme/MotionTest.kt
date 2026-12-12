package com.termux.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class MotionTest {

    @Test
    fun `the shell motion scale is short, medium, long`() {
        assertEquals(120, ShellMotion.SHORT_MS)
        assertEquals(200, ShellMotion.MEDIUM_MS)
        assertEquals(300, ShellMotion.LONG_MS)
    }
}
