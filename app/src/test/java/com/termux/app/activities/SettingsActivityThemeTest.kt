package com.termux.app.activities

import android.graphics.drawable.ColorDrawable
import androidx.appcompat.widget.Toolbar
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.data.customization.CustomizationStore
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** The legacy XML settings host must paint the same chrome background as the Compose screens. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SettingsActivityThemeTest {

    private val previousRepository = CustomizationProvider.repository

    @After
    fun restoreRepository() {
        CustomizationProvider.repository = previousRepository
    }

    @Test
    fun `settings host and toolbar use the bundled chrome background`() {
        val repository = CustomizationRepository(EmptyStore(), AppearanceMode.DARK) {
            ColorSchemes.NORD.colors
        }
        repository.updateChrome(
            ChromeThemeSettings(
                source = ChromeThemeSource.BUNDLED,
                mode = AppearanceMode.DARK,
                presetName = ColorSchemes.NORD.name,
            ),
        )
        CustomizationProvider.repository = repository

        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val expected = ThemePalette.build(
            repository.state.value.chrome,
            repository.terminalColors.value,
            dark = true,
        ).background

        assertEquals(
            "window background must follow the chrome palette",
            expected,
            (activity.window.decorView.background as ColorDrawable).color,
        )
        assertEquals(
            "toolbar background must follow the chrome palette",
            expected,
            (activity.findViewById<Toolbar>(com.termux.shared.R.id.toolbar).background as ColorDrawable).color,
        )
    }

    private class EmptyStore : CustomizationStore {
        override fun load(defaultMode: AppearanceMode): AppCustomization =
            AppCustomization(chrome = ChromeThemeSettings(mode = defaultMode))

        override fun saveChrome(settings: ChromeThemeSettings) = Unit

        override fun saveLayout(settings: LayoutSettings) = Unit
    }
}
