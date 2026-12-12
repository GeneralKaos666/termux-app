package com.termux.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/** The bridge keeps every ARGB role intact. */
class TermuxThemeBridgeTest {

    @Test
    fun `shell colors map every role into the shared palette`() {
        val colors = ShellColors(
            background = 0xFF101820.toInt(),
            onBackground = 0xFFE6EDF3.toInt(),
            surface = 0xFF16212B.toInt(),
            surfaceVariant = 0xFF1C2A36.toInt(),
            onSurface = 0xFFE6EDF3.toInt(),
            onSurfaceVariant = 0xFFAAB6C0.toInt(),
            primary = 0xFF7AA2F7.toInt(),
            onPrimary = 0xFF000000.toInt(),
        )

        val mapped = colors.toTermuxThemeColors()

        assertEquals(colors.background, mapped.background)
        assertEquals(colors.surface, mapped.surface)
        assertEquals(colors.surfaceVariant, mapped.surfaceContainerHigh)
        assertEquals(colors.onBackground, mapped.onBackground)
        assertEquals(colors.onSurface, mapped.onSurface)
        assertEquals(colors.onSurfaceVariant, mapped.onSurfaceVariant)
        assertEquals(colors.primary, mapped.primary)
    }
}
