package com.termux.app.ui.statusindicator

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusIndicatorSafeInsetsTest {

    private val density = Density(1f)

    @Test
    fun `ime inset is excluded from status indicator safe drawing`() {
        val safe = statusIndicatorSafeDrawingInsets(
            safeDrawing = WindowInsets(left = 0, top = 60, right = 0, bottom = 1800),
            ime = WindowInsets(left = 0, top = 0, right = 0, bottom = 1800),
        )

        assertEquals(60, safe.getTop(density))
        assertEquals(0, safe.getBottom(density))
    }

    @Test
    fun `navigation inset remains when keyboard is closed`() {
        val safe = statusIndicatorSafeDrawingInsets(
            safeDrawing = WindowInsets(left = 0, top = 60, right = 0, bottom = 180),
            ime = WindowInsets(left = 0, top = 0, right = 0, bottom = 0),
        )

        assertEquals(60, safe.getTop(density))
        assertEquals(180, safe.getBottom(density))
    }
}
