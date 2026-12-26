package com.termux.app.ui.settings

import com.termux.R
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The declarative settings catalog the Compose Settings screen renders. */
class SettingsCatalogTest {

    @Test
    fun `sections are appearance input system data companions about`() {
        val headers = settingsCatalog(emptySet()).map { it.headerRes }

        assertEquals(
            listOf(
                R.string.settings_section_appearance,
                R.string.settings_section_input,
                R.string.settings_section_system,
                R.string.settings_section_data,
                R.string.settings_section_companions,
                R.string.settings_section_about,
            ),
            headers,
        )
    }

    @Test
    fun `rows keep their section and destination`() {
        val sections = settingsCatalog(emptySet())

        assertEquals(listOf("display"), sections[0].rows.map { it.key })
        assertEquals(SettingsTarget.Destination(SettingsDestination.APPEARANCE), sections[0].rows[0].target)

        assertEquals(listOf("keyboard", "snippets"), sections[1].rows.map { it.key })
        assertEquals(SettingsTarget.Destination(SettingsDestination.KEYBOARD), sections[1].rows[0].target)
        assertEquals(SettingsTarget.Destination(SettingsDestination.SNIPPETS), sections[1].rows[1].target)

        assertEquals(listOf("termux_float", "advanced"), sections[2].rows.map { it.key })
        assertEquals(SettingsTarget.Destination(SettingsDestination.FLOAT), sections[2].rows[0].target)
        assertEquals(SettingsTarget.Destination(SettingsDestination.ADVANCED), sections[2].rows[1].target)

        assertEquals(listOf("backup"), sections[3].rows.map { it.key })
        assertEquals(SettingsTarget.Destination(SettingsDestination.BACKUP), sections[3].rows[0].target)

        assertEquals(listOf("help", "about", "donate"), sections[5].rows.map { it.key })
        assertEquals(SettingsTarget.Destination(SettingsDestination.HELP), sections[5].rows[0].target)
        assertEquals(SettingsTarget.Destination(SettingsDestination.ABOUT), sections[5].rows[1].target)
        assertEquals(SettingsTarget.Destination(SettingsDestination.DONATE), sections[5].rows[2].target)
    }

    @Test
    fun `plugin rows follow the installed set`() {
        val apiOnly = settingsCatalog(setOf(PluginKind.API))[4].rows

        assertEquals(listOf("termux_api"), apiOnly.map { it.key })
        assertEquals(SettingsTarget.Plugin(PluginKind.API), apiOnly[0].target)
        assertTrue("an absent plugin must not contribute a row", settingsCatalog(emptySet())[4].rows.isEmpty())

        val all = settingsCatalog(PluginKind.entries.toSet())[4].rows.map { it.key }
        assertEquals(listOf("termux_api", "termux_tasker", "termux_widget"), all)
    }

    @Test
    fun `every catalog key is unique`() {
        val keys = settingsCatalog(PluginKind.entries.toSet()).flatMap { section -> section.rows.map { it.key } }

        assertEquals(keys.size, keys.distinct().size)
    }
}
