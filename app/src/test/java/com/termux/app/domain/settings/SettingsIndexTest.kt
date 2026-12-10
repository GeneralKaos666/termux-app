package com.termux.app.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The hub index plus the leaf catalog entries the search has to offer. */
class SettingsIndexTest {

    private fun entry(key: String, title: String, summary: String) =
        SettingsEntry(key, title, summary, fragment = null, target = null)

    @Test
    fun aRowMatchesByTitle() {
        val entries = listOf(entry("a", "Font size", "Display"), entry("b", "Cursor", "Display"))

        assertEquals(listOf("a"), filterSettings(entries, "font size").map { it.key })
    }

    @Test
    fun aRowMatchesBySummarySoTheScreenNameFindsIt() {
        val entries = listOf(entry("a", "Font size", "Display"), entry("b", "Cursor", "Display"))

        assertEquals(listOf("a", "b"), filterSettings(entries, "display").map { it.key })
    }

    @Test
    fun aLeafRowCarriesItsTarget() {
        val target = SettingsTarget.Activity(Any::class.java)
        val leaf = SettingsEntry("leaf", "Font size", "Display", fragment = null, target = target)

        assertEquals(target, leaf.target)
    }

    @Test
    fun aHubRowHasNoTargetBecauseItIsItselfTheScreen() {
        assertNull(entry("hub", "Display", "Font").target)
    }

    @Test
    fun aBlankQueryKeepsEveryRow() {
        val entries = listOf(entry("a", "Font size", "Display"), entry("b", "Cursor", "Display"))

        assertEquals(entries, filterSettings(entries, "  "))
    }

    @Test
    fun matchingIsCaseInsensitive() {
        val entries = listOf(entry("a", "Font size", "Display"))

        assertTrue(filterSettings(entries, "FONT").isNotEmpty())
    }
}
