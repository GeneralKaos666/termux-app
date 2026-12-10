package com.termux.app.settings

import com.termux.R
import com.termux.app.data.ui.UiPreferenceKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SettingsPreferencesXmlTest {

    @Test
    fun `hub points the keyboard entry at the Compose keyboard screen`() {
        val entry = parsePreferenceScreen(R.xml.termux_preferences).single { it.key == "keyboard" }
        assertNull("the keyboard row must open an activity, not a preference fragment", entry.fragment)
    }

    @Test
    fun `plugin settings xml keeps referencing the shared termux strings`() {
        val pluginXmls = listOf(
            R.xml.termux_api_preferences, R.xml.termux_float_preferences,
            R.xml.termux_tasker_preferences, R.xml.termux_widget_preferences,
            R.xml.termux_api_debugging_preferences, R.xml.termux_float_debugging_preferences,
            R.xml.termux_tasker_debugging_preferences, R.xml.termux_widget_debugging_preferences,
        )
        // app:title comes back as "@<id>", so assert the resolved text, not the "@string/name" form.
        val titles = pluginXmls.flatMap { parsePreferenceScreen(it) }.mapNotNull { resolveString(it.title) }
        assertTrue("plugin xml no longer resolves the shared 'Debugging' title", titles.contains("Debugging"))
        assertTrue("plugin xml no longer resolves the shared 'Logging' header", titles.contains("Logging"))
    }

    @Test
    fun `hub points the display entry at the Compose appearance screen`() {
        val entry = parsePreferenceScreen(R.xml.termux_preferences).single { it.key == "display" }
        assertEquals("Display", resolveString(entry.title))
        assertNull("the display entry opens an activity, so it carries no fragment", entry.fragment)
    }

    @Test
    fun `the superseded terminal screens are gone`() {
        val res = RuntimeEnvironment.getApplication().resources
        val pkg = RuntimeEnvironment.getApplication().packageName
        for (name in listOf(
            "termux_terminal_view_preferences",
            "termux_terminal_io_preferences",
            "termux_display_preferences",
            "termux_debugging_preferences",
        )) {
            assertEquals("$name should have been deleted", 0, res.getIdentifier(name, "xml", pkg))
        }
    }

    @Test
    fun `hub points the advanced entry at the Compose advanced screen`() {
        val entry = parsePreferenceScreen(R.xml.termux_preferences).single { it.key == "advanced" }
        assertEquals("Advanced", resolveString(entry.title))
        assertNull("the advanced row must open an activity, not a preference fragment", entry.fragment)
    }

    @Test
    fun `hub lists display, snippets, keyboard, backup and advanced in that order`() {
        val entries = parsePreferenceScreen(R.xml.termux_preferences).filter { it.tag == "Preference" }
        assertEquals(
            listOf("display", "snippets", "keyboard", "backup", "advanced"),
            entries.mapNotNull { it.key },
        )
        assertEquals(
            listOf(
                null,
                null,
                null,
                null,
                null,
            ),
            entries.map { it.fragment },
        )
        assertEquals(
            listOf("Display", "Snippets", "Keyboard", "Backup & restore", "Advanced"),
            entries.map { resolveString(it.title) },
        )
        assertEquals(
            listOf(
                "Colours, font, background and layout",
                "Save commands and insert them from the key bar",
                "On-screen keyboard and extra keys",
                "Create, restore and export backups of this Termux environment",
                "Logging, notifications and diagnostics",
            ),
            entries.map { resolveString(it.summary) },
        )
    }

    @Test
    fun `the display preference keys keep their names`() {
        val constants = Class.forName(
            "com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants\$TERMUX_APP",
        )
        val expected = mapOf(
            "KEY_TERMINAL_BACKGROUND" to "terminal_background",
            "KEY_TERMINAL_BACKGROUND_DIM" to "terminal_background_dim",
            "KEY_TERMINAL_BACKGROUND_BLUR" to "terminal_background_blur",
            "KEY_TERMINAL_BACKGROUND_OPACITY" to "terminal_background_opacity",
            "KEY_TERMINAL_MARGIN_ADJUSTMENT" to "terminal_margin_adjustment",
            "KEY_INTERFACE_TRANSPARENCY" to "interface_transparency",
        )
        for ((field, key) in expected) {
            assertEquals(key, constants.getField(field).get(null))
        }
        assertEquals("link_action_sheet", UiPreferenceKeys.LINK_ACTION_SHEET)
    }
}
