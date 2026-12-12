package com.termux.app.ui.appearance

import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The gallery merges the user's schemes into the bundled Dark/Light groups. */
class ThemeGalleryPresetsTest {

    private val darkCustom = ColorSchemePreset("Mine Dark", ColorSchemes.NORD.colors)
    private val lightCustom = ColorSchemePreset("Mine Light", ColorSchemes.SOLARIZED_LIGHT.colors)

    @Test
    fun `custom presets join their brightness group after the bundled ones`() {
        val groups = galleryGroups(listOf(darkCustom, lightCustom))

        val dark = groups.single { !it.light }.presets
        val light = groups.single { it.light }.presets
        assertTrue(dark.indexOf(darkCustom) > dark.indexOf(ColorSchemes.NORD))
        assertTrue(light.indexOf(lightCustom) > light.indexOf(ColorSchemes.SOLARIZED_LIGHT))
        assertEquals(darkCustom, dark.last())
        assertEquals(lightCustom, light.last())
    }

    @Test
    fun `no custom presets keeps the bundled groups unchanged`() {
        assertEquals(groupPresets(ColorSchemes.presets), galleryGroups(emptyList()))
    }
}
