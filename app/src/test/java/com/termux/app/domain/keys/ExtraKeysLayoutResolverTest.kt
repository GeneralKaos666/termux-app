package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
        assertTrue(resolved.json.contains("APPKEY"))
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
        assertTrue(resolved.page1.json.contains("APP1"))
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
}
