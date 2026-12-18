package com.termux.app.settings

import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun everyEntryOpensAnActivityOrDestination() {
        assertTrue(LEAF_SETTINGS.isNotEmpty())
        assertTrue(
            LEAF_SETTINGS.all {
                it.target is SettingsTarget.Activity || it.target is SettingsTarget.Destination
            },
        )
    }

    @Test
    fun studioEntriesTargetStudioDestinations() {
        val byKey = LEAF_SETTINGS.associateBy { it.key }
        assertEquals(
            SettingsTarget.Destination(SettingsDestination.STUDIO_SESSION_BAR),
            byKey.getValue("leaf.studio.session_bar").target,
        )
        assertEquals(
            SettingsTarget.Destination(SettingsDestination.STUDIO_EXTRA_KEYS),
            byKey.getValue("leaf.studio.extra_keys").target,
        )
    }

    @Test
    fun keyLayoutsLeafEntryIsRemoved() {
        assertFalse(LEAF_SETTINGS.any { it.key == "leaf.keyboard.key_layouts" })
    }

    @Test
    fun backupDuplicateLeafEntryIsRemoved() {
        assertFalse(LEAF_SETTINGS.any { it.key == "leaf.advanced.backup" })
    }

    @Test
    fun resolvingTurnsEveryEntryIntoASearchRow() {
        val entries = leafSettings { "x" }

        assertEquals(LEAF_SETTINGS.size, entries.size)
        assertTrue(entries.all { it.target != null && it.title == "x" })
    }
}
