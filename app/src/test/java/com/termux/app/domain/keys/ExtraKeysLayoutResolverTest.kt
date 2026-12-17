package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysLayoutResolverTest {

    private val default1 = "[[\"DEFAULT1\"]]"
    private val default2 = "[[\"DEFAULT2\"]]"

    private fun resolve(
        customization: ExtraKeysCustomization = ExtraKeysCustomization(),
        propertyPage1: String? = null,
        propertyPage2: String? = null,
        presetPage1: String? = null,
        presetPage2: String? = null,
    ) = resolveExtraKeysLayouts(
        customization = customization,
        propertyPage1 = propertyPage1,
        propertyPage2 = propertyPage2,
        presetPage1 = presetPage1,
        presetPage2 = presetPage2,
        defaultPage1 = default1,
        defaultPage2 = default2,
    )

    @Test
    fun `saved app page wins over property preset and default`() {
        val page = ExtraKeysPage(listOf(listOf(ExtraKeySpec("APPKEY"))))
        val resolved = resolve(
            customization = ExtraKeysCustomization(page1 = page),
            propertyPage1 = "[[\"PROPERTY\"]]",
            presetPage1 = "[[\"PRESET\"]]",
        ).page1
        assertEquals(ExtraKeysLayoutSource.APP_LAYOUT, resolved.source)
        assertEquals("[[\"APPKEY\"]]", resolved.json)
    }

    @Test
    fun `explicit property wins over preset when no app page`() {
        val resolved = resolve(
            propertyPage1 = "[[\"PROPERTY\"]]",
            presetPage1 = "[[\"PRESET\"]]",
        ).page1
        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.source)
        assertEquals("[[\"PROPERTY\"]]", resolved.json)
    }

    @Test
    fun `property raw macro JSON is returned unchanged with source PROPERTY`() {
        val raw = "[[{macro: 'HOME RIGHT', display: 'END'}]]"
        val resolved = resolve(propertyPage1 = raw).page1
        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.source)
        assertEquals(raw, resolved.json)
    }

    @Test
    fun `property with macros labels and popups passes through unchanged`() {
        val raw = """[[{macro: 'HOME RIGHT', display: 'End', popup: {macro: 'CTRL c', display: 'Copy'}}, {key: 'A', popup: {key: 'B', display: 'Bee'}}]]"""
        val resolved = resolve(propertyPage1 = raw).page1
        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.source)
        assertEquals(raw, resolved.json)
    }

    @Test
    fun `oversized property still resolves raw at runtime`() {
        val raw = List(5) { "['A']" }.joinToString(",", "[", "]")
        val resolved = resolve(
            propertyPage1 = raw,
            presetPage1 = "[[\"PRESET\"]]",
        ).page1
        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.source)
        assertEquals(raw, resolved.json)
    }

    @Test
    fun `preset wins over default when property absent`() {
        val resolved = resolve(presetPage1 = "[[\"PRESET\"]]").page1
        assertEquals(ExtraKeysLayoutSource.PRESET, resolved.source)
        assertEquals("[[\"PRESET\"]]", resolved.json)
    }

    @Test
    fun `default is used when all optional sources absent`() {
        val resolved = resolve().page1
        assertEquals(ExtraKeysLayoutSource.DEFAULT, resolved.source)
        assertEquals(default1, resolved.json)
    }

    @Test
    fun `pages resolve independently`() {
        val page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("APP1"))))
        val resolved = resolve(
            customization = ExtraKeysCustomization(page1 = page1),
            propertyPage2 = "[[\"PROPERTY2\"]]",
            presetPage2 = "[[\"PRESET2\"]]",
        )
        assertEquals(ExtraKeysLayoutSource.APP_LAYOUT, resolved.page1.source)
        assertEquals("[[\"APP1\"]]", resolved.page1.json)
        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.page2.source)
        assertEquals("[[\"PROPERTY2\"]]", resolved.page2.json)
    }

    @Test
    fun `page two falls through preset and default`() {
        assertEquals(
            ResolvedExtraKeysPage("[[\"PRESET2\"]]", ExtraKeysLayoutSource.PRESET),
            resolve(presetPage2 = "[[\"PRESET2\"]]").page2,
        )
        assertEquals(
            ResolvedExtraKeysPage(default2, ExtraKeysLayoutSource.DEFAULT),
            resolve().page2,
        )
    }

    @Test
    fun `invalid property json falls through to preset on that page only`() {
        val resolved = resolve(
            propertyPage1 = "{bad",
            propertyPage2 = "[[\"PROPERTY2\"]]",
            presetPage1 = "[[\"PRESET1\"]]",
        )
        assertEquals(ExtraKeysLayoutSource.PRESET, resolved.page1.source)
        assertEquals("[[\"PRESET1\"]]", resolved.page1.json)
        assertEquals(ExtraKeysLayoutSource.PROPERTY, resolved.page2.source)
        assertEquals("[[\"PROPERTY2\"]]", resolved.page2.json)
    }

    @Test
    fun `invalid property json falls through to default when no preset`() {
        val resolved = resolve(propertyPage1 = "[1,2]")
        assertEquals(ExtraKeysLayoutSource.DEFAULT, resolved.page1.source)
        assertEquals(default1, resolved.page1.json)
    }

    @Test
    fun `property with unsupported key object falls through`() {
        val resolved = resolve(
            propertyPage1 = "[[{key: 'A', macro: 'B'}]]",
            presetPage1 = "[[\"PRESET1\"]]",
        )
        assertEquals(ExtraKeysLayoutSource.PRESET, resolved.page1.source)
        assertEquals("[[\"PRESET1\"]]", resolved.page1.json)
    }
}
