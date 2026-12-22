package com.termux.app.settings

import com.termux.R
import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsTarget
import com.termux.app.ui.appearance.AppearanceActivity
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
    fun keyboardExtraKeysLeafEntriesAreRemoved() {
        assertFalse(LEAF_SETTINGS.any { it.key == "leaf.keyboard.extra_keys" })
        assertFalse(LEAF_SETTINGS.any { it.key == "leaf.keyboard.extra_keys_handle" })
        assertTrue(LEAF_SETTINGS.any { it.key == "leaf.keyboard.soft_keyboard" })
        assertTrue(LEAF_SETTINGS.any { it.key == "leaf.keyboard.soft_keyboard_enabled" })
        assertTrue(LEAF_SETTINGS.any { it.key == "leaf.keyboard.soft_keyboard_only_if_no_hardware" })
    }

    @Test
    fun backupDuplicateLeafEntryIsRemoved() {
        assertFalse(LEAF_SETTINGS.any { it.key == "leaf.advanced.backup" })
    }

    @Test
    fun snippetsDuplicateLeafEntryIsRemoved() {
        assertFalse(LEAF_SETTINGS.any { it.key == "leaf.display.snippets" })
    }

    @Test
    fun linksLeafEntryTargetsAppearance() {
        val entry = LEAF_SETTINGS.single { it.key == "leaf.display.links" }
        assertEquals(R.string.termux_terminal_view_link_action_sheet_title, entry.titleRes)
        assertEquals(R.string.termux_display_preferences_title, entry.summaryRes)
        assertEquals(SettingsTarget.Activity(AppearanceActivity::class.java), entry.target)
    }

    @Test
    fun statusIndicatorLeafEntryTargetsAppearance() {
        val entry = LEAF_SETTINGS.single { it.key == "leaf.appearance.status_indicator" }
        assertEquals(R.string.appearance_tab_status_indicator, entry.titleRes)
        assertEquals(R.string.termux_display_preferences_title, entry.summaryRes)
        assertEquals(SettingsTarget.Activity(AppearanceActivity::class.java), entry.target)
    }

    @Test
    fun extraKeysChevronLeafEntryTargetsAppearanceLayout() {
        val entry = LEAF_SETTINGS.single { it.key == "leaf.layout.extra_keys_handle" }
        assertEquals(R.string.appearance_layout_extra_keys_handle, entry.titleRes)
        assertEquals(SettingsTarget.Activity(AppearanceActivity::class.java), entry.target)
    }

    @Test
    fun resolvingTurnsEveryEntryIntoASearchRow() {
        val entries = leafSettings { "x" }

        assertEquals(LEAF_SETTINGS.size, entries.size)
        assertTrue(entries.all { it.target != null && it.title == "x" })
    }

    @Test
    fun marginsLeafMatchesTheMarginsSearchTerm() {
        val entries = leafSettings { "Appearance" }

        assertEquals(
            listOf("leaf.layout.margins"),
            com.termux.app.domain.settings.filterSettings(entries, "margins").map { it.key },
        )
    }
}
