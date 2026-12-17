package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** Loader-level precedence: saved app layout, raw property, selected preset, built-in default. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysLoaderPrecedenceTest {

    @Test
    fun `saved app page wins over property and selected preset`() {
        val resolved = resolveTerminalExtraKeysLayouts(
            customization = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("APPKEY")))),
            ),
            propertyPage1 = "[[\"PROPERTY\"]]",
            propertyPage2 = null,
            presetPage1Id = KeySetPresets.PRESET_VIM,
            presetPage2Id = null,
        ).page1

        assertEquals(ExtraKeysLayoutSource.APP_LAYOUT, resolved.source)
        assertEquals("[[\"APPKEY\"]]", resolved.json)
    }

    @Test
    fun `property wins over selected preset`() {
        val resolved = resolveTerminalExtraKeysLayouts(
            customization = ExtraKeysCustomization(),
            propertyPage1 = "[[\"PROPERTY\"]]",
            propertyPage2 = null,
            presetPage1Id = KeySetPresets.PRESET_VIM,
            presetPage2Id = null,
        ).page1

        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.source)
        assertEquals("[[\"PROPERTY\"]]", resolved.json)
    }

    @Test
    fun `raw property macro json is passed through unchanged`() {
        val raw = "[[{macro: 'HOME RIGHT', display: 'END'}]]"
        val resolved = resolveTerminalExtraKeysLayouts(
            customization = ExtraKeysCustomization(),
            propertyPage1 = raw,
            propertyPage2 = null,
            presetPage1Id = KeySetPresets.PRESET_VIM,
            presetPage2Id = null,
        ).page1

        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.source)
        assertEquals(raw, resolved.json)
    }

    @Test
    fun `selected non-default preset resolves to preset json`() {
        val resolved = resolveTerminalExtraKeysLayouts(
            customization = ExtraKeysCustomization(),
            propertyPage1 = null,
            propertyPage2 = null,
            presetPage1Id = KeySetPresets.PRESET_VIM,
            presetPage2Id = ExtraKeysPage2Presets.PRESET_FUNCTION,
        )

        assertEquals(ExtraKeysLayoutSource.PRESET, resolved.page1.source)
        assertEquals(KeySetPresets.jsonFor(KeySetPresets.PRESET_VIM), resolved.page1.json)
        assertEquals(ExtraKeysLayoutSource.PRESET, resolved.page2.source)
        assertEquals(
            ExtraKeysPage2Presets.jsonFor(ExtraKeysPage2Presets.PRESET_FUNCTION),
            resolved.page2.json,
        )
    }

    @Test
    fun `default preset falls back to built-in defaults`() {
        val resolved = resolveTerminalExtraKeysLayouts(
            customization = ExtraKeysCustomization(),
            propertyPage1 = null,
            propertyPage2 = null,
            presetPage1Id = KeySetPresets.PRESET_DEFAULT,
            presetPage2Id = ExtraKeysPage2Presets.PRESET_DEFAULT,
        )

        assertEquals(ExtraKeysLayoutSource.DEFAULT, resolved.page1.source)
        assertEquals(TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS, resolved.page1.json)
        assertEquals(ExtraKeysLayoutSource.DEFAULT, resolved.page2.source)
        assertEquals(TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2, resolved.page2.json)
    }

    @Test
    fun `invalid property page falls through to selected preset without affecting other page`() {
        val resolved = resolveTerminalExtraKeysLayouts(
            customization = ExtraKeysCustomization(),
            propertyPage1 = "{bad",
            propertyPage2 = "[[\"PROPERTY2\"]]",
            presetPage1Id = KeySetPresets.PRESET_VIM,
            presetPage2Id = KeySetPresets.PRESET_VIM,
        )

        assertEquals(ExtraKeysLayoutSource.PRESET, resolved.page1.source)
        assertEquals(KeySetPresets.jsonFor(KeySetPresets.PRESET_VIM), resolved.page1.json)
        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.page2.source)
        assertEquals("[[\"PROPERTY2\"]]", resolved.page2.json)
    }

    @Test
    fun `invalid property page falls through to default without selected preset`() {
        val resolved = resolveTerminalExtraKeysLayouts(
            customization = ExtraKeysCustomization(),
            propertyPage1 = "{bad",
            propertyPage2 = "[1,2]",
            presetPage1Id = KeySetPresets.PRESET_DEFAULT,
            presetPage2Id = ExtraKeysPage2Presets.PRESET_DEFAULT,
        )

        assertEquals(ExtraKeysLayoutSource.DEFAULT, resolved.page1.source)
        assertEquals(TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS, resolved.page1.json)
        assertEquals(ExtraKeysLayoutSource.DEFAULT, resolved.page2.source)
        assertEquals(TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2, resolved.page2.json)
    }
}
