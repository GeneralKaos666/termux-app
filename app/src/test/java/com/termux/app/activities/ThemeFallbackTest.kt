package com.termux.app.activities

import android.graphics.Color
import com.termux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** The static themes are only pre-bridge fallbacks, but none of them is pure black anymore. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ThemeFallbackTest {

    private fun windowBackground(style: Int): Int {
        val context = RuntimeEnvironment.getApplication()
        val attributes = context.obtainStyledAttributes(style, intArrayOf(android.R.attr.windowBackground))
        return try {
            attributes.getColor(0, Color.BLACK)
        } finally {
            attributes.recycle()
        }
    }

    @Test
    fun `report fallback is not pure black`() {
        val background = windowBackground(R.style.Theme_TermuxReportActivity)

        assertNotEquals(Color.BLACK, background)
        assertEquals(0xFF101014.toInt(), background)
    }

    @Test
    fun `dialog fallback is not pure black`() {
        val background = windowBackground(R.style.Theme_TermuxDialog_Framework)

        assertNotEquals(Color.BLACK, background)
        assertEquals(0xFF1A1A1E.toInt(), background)
    }
}
