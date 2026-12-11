package com.termux.app.domain.background

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundFitTest {

    @Test
    fun `fit center preserves aspect and stays inside the frame`() {
        val fit = BackgroundFx.fitCenter(srcW = 200, srcH = 100, dstW = 100, dstH = 100)
        assertEquals(100, fit.width)
        assertEquals(50, fit.height)
        assertEquals(0, fit.left)
        assertEquals(25, fit.top)
    }

    @Test
    fun `fit center centers a tall picture horizontally`() {
        val fit = BackgroundFx.fitCenter(srcW = 100, srcH = 200, dstW = 100, dstH = 100)
        assertEquals(50, fit.width)
        assertEquals(100, fit.height)
        assertEquals(25, fit.left)
        assertEquals(0, fit.top)
    }

    @Test
    fun `degenerate sizes produce an empty rect`() {
        val fit = BackgroundFx.fitCenter(0, 100, 100, 100)
        assertTrue(fit.width == 0 && fit.height == 0)
    }

    @Test
    fun `tint alpha clamps to a percentage`() {
        assertEquals(0, BackgroundFx.clampTintAlpha(-5))
        assertEquals(50, BackgroundFx.clampTintAlpha(50))
        assertEquals(100, BackgroundFx.clampTintAlpha(500))
    }
}
