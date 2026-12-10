package com.termux.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The static leaf catalog the settings search offers on top of the hub rows. */
class LeafSettingsTest {

    @Test
    fun everyEntryHasATitleAndAScreenToName() {
        val missing = LEAF_SETTINGS.filter { it.titleRes == 0 || it.summaryRes == 0 }

        assertEquals(emptyList<LeafSetting>(), missing)
    }

    @Test
    fun keysAreUnique() {
        val keys = LEAF_SETTINGS.map { it.key }

        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun everyEntryOpensAnActivity() {
        assertTrue(LEAF_SETTINGS.isNotEmpty())
        // The catalog only ever points at an activity today; a future fragment target would need
        // the hub to navigate into it, so this test is the reminder to extend the opener too.
        assertTrue(LEAF_SETTINGS.all { it.target is com.termux.app.domain.settings.SettingsTarget.Activity })
    }

    @Test
    fun resolvingTurnsEveryEntryIntoASearchRow() {
        val entries = leafSettings { "x" }

        assertEquals(LEAF_SETTINGS.size, entries.size)
        assertTrue(entries.all { it.target != null && it.title == "x" })
    }
}
