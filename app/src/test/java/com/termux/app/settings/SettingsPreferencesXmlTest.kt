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
    fun `keyboard screen has exactly its expected leaves`() {
        assertEquals(
            setOf(
                "soft_keyboard_enabled",
                "soft_keyboard_enabled_only_if_no_hardware",
                "extra_keys_preset",
                "key_layouts",
                "extra_keys_page2_preset",
                "extra_keys_preset_note",
            ),
            leafKeysOf(R.xml.termux_keyboard_preferences).toSet(),
        )
    }

    @Test
    fun `hub points the keyboard entry at the keyboard fragment`() {
        val entries = parsePreferenceScreen(R.xml.termux_preferences).filter { it.tag == "Preference" }
        assertTrue(
            "no hub entry targets KeyboardPreferencesFragment",
            entries.any {
                it.fragment == "com.termux.app.fragments.settings.termux.KeyboardPreferencesFragment"
            },
        )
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
        )) {
            assertEquals("$name should have been deleted", 0, res.getIdentifier(name, "xml", pkg))
        }
    }

    @Test
    fun `advanced screen separates logging from notifications`() {
        val elements = parsePreferenceScreen(R.xml.termux_debugging_preferences)
        assertEquals(
            setOf(
                "log_level",
                "terminal_view_key_logging_enabled",
                "plugin_error_notifications_enabled",
                "crash_report_notifications_enabled",
                "backup_restore",
            ),
            elements.filter { it.tag != "PreferenceCategory" }.mapNotNull { it.key }.toSet(),
        )

        val notificationsAt = elements.indexOfFirst {
            it.tag == "PreferenceCategory" && resolveString(it.title) == "Notifications"
        }
        assertTrue("no Notifications category", notificationsAt >= 0)
        val afterNotifications = elements.drop(notificationsAt + 1)
            .takeWhile { it.tag != "PreferenceCategory" }
            .mapNotNull { it.key }
        assertEquals(
            setOf("plugin_error_notifications_enabled", "crash_report_notifications_enabled"),
            afterNotifications.toSet(),
        )
    }

    @Test
    fun `backup row opens the backup activity`() {
        val row = parsePreferenceScreen(R.xml.termux_debugging_preferences).single { it.key == "backup_restore" }
        assertEquals("Backup & restore", resolveString(row.title))
        assertNull(row.fragment)
    }

    @Test
    fun `hub titles the advanced entry Advanced and keeps the debugging fragment`() {
        val entries = parsePreferenceScreen(R.xml.termux_preferences).filter { it.tag == "Preference" }
        val advanced = entries.single {
            it.fragment == "com.termux.app.fragments.settings.termux.DebuggingPreferencesFragment"
        }
        assertEquals("Advanced", resolveString(advanced.title))
    }

    @Test
    fun `hub lists display, snippets, keyboard and advanced in that order`() {
        val entries = parsePreferenceScreen(R.xml.termux_preferences).filter { it.tag == "Preference" }
        assertEquals(
            listOf("display", "snippets", "keyboard", "advanced"),
            entries.mapNotNull { it.key },
        )
        assertEquals(
            listOf(
                null,
                null,
                "com.termux.app.fragments.settings.termux.KeyboardPreferencesFragment",
                "com.termux.app.fragments.settings.termux.DebuggingPreferencesFragment",
            ),
            entries.map { it.fragment },
        )
        assertEquals(
            listOf("Display", "Snippets", "Keyboard", "Advanced"),
            entries.map { resolveString(it.title) },
        )
        assertEquals(
            listOf(
                "Colours, font, background and layout",
                "Save commands and insert them from the key bar",
                "On-screen keyboard and extra keys",
                "Logging, notifications and diagnostics",
            ),
            entries.map { resolveString(it.summary) },
        )
    }

    @Test
    fun `every termux leaf key appears exactly once`() {
        val all = listOf(
            R.xml.termux_keyboard_preferences,
            R.xml.termux_debugging_preferences,
        ).flatMap { leafKeysOf(it) }
        assertEquals(all.size, all.toSet().size)
        assertEquals(
            setOf(
                "soft_keyboard_enabled",
                "soft_keyboard_enabled_only_if_no_hardware", "extra_keys_preset",
                "extra_keys_page2_preset", "extra_keys_preset_note", "key_layouts",
                "log_level", "terminal_view_key_logging_enabled", "plugin_error_notifications_enabled",
                "crash_report_notifications_enabled", "backup_restore",
            ),
            all.toSet(),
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
