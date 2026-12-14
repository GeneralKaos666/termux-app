package com.termux.view

import org.junit.Assert.assertEquals
import org.junit.Test

/** A cell always advances the row walk, even when its cluster reports no columns. */
class CellColumnAdvanceTest {

    @Test
    fun aZeroWidthClusterStillAdvancesOneColumn() {
        assertEquals(1, cellColumnAdvance(0))
    }

    @Test
    fun realWidthsAreKept() {
        assertEquals(1, cellColumnAdvance(1))
        assertEquals(2, cellColumnAdvance(2))
    }
}
