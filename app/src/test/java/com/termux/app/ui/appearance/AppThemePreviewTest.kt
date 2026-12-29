package com.termux.app.ui.appearance

import androidx.compose.ui.graphics.toArgb
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.ColorMath
import com.termux.app.ui.theme.resolveChromeScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** The App theme preview must resolve to the same scheme the runtime theme applies. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppThemePreviewTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private fun display(transparency: Int = 30) = DisplaySettings(
        mode = TerminalBackgroundMode.SOLID,
        imagePresent = false,
        dim = 60,
        blur = 0,
        opacity = 100,
        marginEnabled = false,
        linkActionSheet = true,
        interfaceTransparency = transparency,
    )

    @Test
    fun `preview matches the runtime scheme for every mode and source combination`() {
        val terminal = ColorSchemes.SOLARIZED_LIGHT.colors
        val display = display()
        for (systemDark in listOf(false, true)) {
            for (mode in AppearanceMode.entries) {
                for (source in ChromeThemeSource.entries) {
                    val chrome = ChromeThemeSettings(
                        source = source,
                        mode = mode,
                        presetName = ColorSchemes.TERMUX_DEFAULT.name,
                    )
                    val scheme = resolveChromeScheme(
                        context = context,
                        settings = chrome,
                        terminalColors = terminal,
                        terminalAvailable = true,
                        systemDark = systemDark,
                    )
                    val preview = appThemePreviewColors(
                        context = context,
                        chrome = chrome,
                        display = display,
                        terminalColors = terminal,
                        systemDark = systemDark,
                    )
                    val label = "mode=$mode source=$source systemDark=$systemDark"
                    assertEquals("$label background", scheme.background.toArgb(), preview.backdrop.toArgb())
                    assertEquals("$label onBackground", scheme.onBackground.toArgb(), preview.onBackdrop.toArgb())
                    assertEquals("$label accent", scheme.primary.toArgb(), preview.accent.toArgb())
                    assertEquals("$label terminal", terminal.background, preview.terminalBackground.toArgb())
                }
            }
        }
    }

    @Test
    fun `system brightness changes preview backdrop in System mode`() {
        val terminal = ColorSchemes.TERMUX_DEFAULT.colors
        val display = display()
        val chrome = ChromeThemeSettings(
            source = ChromeThemeSource.BUNDLED,
            mode = AppearanceMode.SYSTEM,
            presetName = ColorSchemes.TERMUX_DEFAULT.name,
        )

        val light = appThemePreviewColors(context, chrome, display, terminal, systemDark = false)
        val dark = appThemePreviewColors(context, chrome, display, terminal, systemDark = true)

        assertNotEquals(light.backdrop.toArgb(), dark.backdrop.toArgb())
        org.junit.Assert.assertTrue(
            "System+light preview must resolve a light backdrop",
            ColorMath.relativeLuminance(light.backdrop.toArgb()) > 0.5,
        )
        org.junit.Assert.assertTrue(
            "System+dark preview must resolve a dark backdrop",
            ColorMath.relativeLuminance(dark.backdrop.toArgb()) < 0.5,
        )
    }
}
