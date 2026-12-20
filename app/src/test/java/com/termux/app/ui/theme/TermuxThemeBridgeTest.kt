package com.termux.app.ui.theme

import android.content.Context
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.data.customization.CustomizationStore
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.shared.theme.TermuxThemeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** The bridge keeps every ARGB role intact and republishes on terminal palette changes. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxThemeBridgeTest {

    private val store = object : CustomizationStore {
        override fun load(defaultMode: AppearanceMode) = AppCustomization()
        override fun saveChrome(settings: ChromeThemeSettings) = Unit
        override fun saveLayout(settings: LayoutSettings) = Unit
        override fun saveStatusIndicator(settings: StatusIndicatorSettings) = Unit
    }

    @After
    fun clear() {
        CustomizationProvider.repository = null
        TermuxThemeProvider.setColors(null)
    }

    @Test
    fun `shell colors map exposed roles into the shared palette`() {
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

    @Test
    fun `layout corner settings map into the shared palette`() {
        val colors = ShellColors(
            background = 0xFF000000.toInt(),
            onBackground = 0xFFFFFFFF.toInt(),
            surface = 0xFF101014.toInt(),
            surfaceVariant = 0xFF26222C.toInt(),
            onSurface = 0xFFFFFFFF.toInt(),
            onSurfaceVariant = 0xFFBDBDBD.toInt(),
            primary = 0xFFD0BCFF.toInt(),
            onPrimary = 0xFF000000.toInt(),
        )
        val layout = LayoutSettings(
            cornerStyle = CornerStyle.CUT,
            cornerRadiusDp = 8,
            outlineColor = 0xFFB56CFF.toInt(),
        )

        val mapped = colors.toTermuxThemeColors(layout)

        assertEquals(true, mapped.cornerCut)
        assertEquals(8, mapped.cornerRadiusDp)
        assertEquals(0xFFB56CFF.toInt(), mapped.cornerOutlineColor)
    }

    @Test
    fun `a custom colour scheme refresh republishes the colours`() {
        val context = RuntimeEnvironment.getApplication()
        var customSchemes = emptyList<com.termux.app.domain.appearance.ColorSchemePreset>()
        val repository = CustomizationRepository(
            store = store,
            defaultMode = AppearanceMode.DARK,
            readColorSchemes = { customSchemes },
            readTerminalColors = { ColorSchemes.TERMUX_DEFAULT.colors },
        )
        CustomizationProvider.repository = repository
        repository.updateChrome(
            ChromeThemeSettings(
                source = com.termux.app.domain.customization.ChromeThemeSource.BUNDLED,
                presetName = "custom",
            ),
        )
        val scope = CoroutineScope(Dispatchers.Unconfined)
        installTermuxThemeBridge(context, repository, scope)
        val before = TermuxThemeProvider.getColors()!!.background

        customSchemes = listOf(
            com.termux.app.domain.appearance.ColorSchemePreset("custom", ColorSchemes.NORD.colors),
        )
        repository.refreshColorSchemes()

        assertEquals(shellColors(context).background, TermuxThemeProvider.getColors()!!.background)
        assertTrue(before != TermuxThemeProvider.getColors()!!.background)
    }

    @Test
    fun `a terminal palette refresh republishes the colours`() {
        var terminalColors: TerminalColorSet = ColorSchemes.TOKYO_NIGHT.colors
        val context = RuntimeEnvironment.getApplication()
        val repository = CustomizationRepository(
            store = store,
            defaultMode = AppearanceMode.DARK,
            readTerminalColors = { terminalColors },
        )
        CustomizationProvider.repository = repository
        val scope = CoroutineScope(Dispatchers.Unconfined)

        installTermuxThemeBridge(context, repository, scope)
        val tokyoBackground = TermuxThemeProvider.getColors()!!.background
        assertEquals(shellColors(context).background, tokyoBackground)

        terminalColors = ColorSchemes.NORD.colors
        repository.refreshTerminalColors()

        assertEquals(shellColors(context).background, TermuxThemeProvider.getColors()!!.background)
        assertEquals(terminalColors.background, TermuxThemeProvider.getColors()!!.background)
    }
}
