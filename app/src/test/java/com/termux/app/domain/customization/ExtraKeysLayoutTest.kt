package com.termux.app.domain.customization

import org.junit.Assert.assertEquals
import org.junit.Test

class ExtraKeysLayoutTest {

    @Test
    fun `scale multiplies the base height and clamps`() {
        assertEquals(120, scaledExtraKeysHeight(100, 120))
        assertEquals(100, scaledExtraKeysHeight(100, 100))
        assertEquals(80, scaledExtraKeysHeight(100, 10))
        assertEquals(140, scaledExtraKeysHeight(100, 999))
    }

    @Test
    fun `page count exposes one or two key grids`() {
        assertEquals(1, extraKeysPageCount(LayoutSettings(extraKeysPages = 1)))
        assertEquals(2, extraKeysPageCount(LayoutSettings(extraKeysPages = 2)))
        assertEquals(2, extraKeysPageCount(LayoutSettings(extraKeysPages = 99)))
    }

    @Test
    fun `flat style disables keycap visuals`() {
        assertEquals(false, keycapVisualsEnabled(KeycapStyle.FLAT))
        assertEquals(true, keycapVisualsEnabled(KeycapStyle.OUTLINED))
        assertEquals(true, keycapVisualsEnabled(KeycapStyle.ELEVATED))
        assertEquals(true, keycapVisualsEnabled(KeycapStyle.DIVIDED))
    }
}
