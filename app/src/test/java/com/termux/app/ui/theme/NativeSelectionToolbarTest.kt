package com.termux.app.ui.theme

import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.shared.theme.TermuxCornerDrawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class NativeSelectionToolbarTest {

    @Test
    fun `cut corner and custom outline reach the styled selection toolbar`() {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density
        val colors = ShellColors(
            background = 0xFF101014.toInt(),
            onBackground = 0xFFECECEC.toInt(),
            surface = 0xFF1A1A1E.toInt(),
            surfaceVariant = 0xFF26222C.toInt(),
            onSurface = 0xFFECECEC.toInt(),
            onSurfaceVariant = 0xFFBDBDBD.toInt(),
            primary = 0xFFD0BCFF.toInt(),
            onPrimary = 0xFF000000.toInt(),
        )
        val layout = LayoutSettings(
            cornerStyle = CornerStyle.CUT,
            cornerRadiusDp = 8,
            outlineColor = 0xFFB56CFF.toInt(),
        )

        val style = buildSelectionToolbarStyle(context, layout, colors)

        val background = style.background as TermuxCornerDrawable
        assertTrue(background.isCornerCut)
        assertEquals(8f * density, background.cornerRadiusPx, 0.01f)
        assertEquals(0xFFB56CFF.toInt(), background.outlineColor)
        assertEquals(density, background.outlineWidthPx, 0.01f)
        assertEquals(colors.surfaceVariant, background.fillColor)
        assertEquals(colors.onSurface, style.textColor)
    }
}
