package com.termux.app.data.help

import com.termux.app.data.settings.TermuxAdvancedPreferences
import com.termux.app.data.settings.TermuxKeyboardPreferences
import com.termux.app.domain.help.HelpCompanion
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpDiagnosticsFormatter
import com.termux.shared.logger.Logger
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpDiagnosticsCollectorTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `collects only fixed safe facts in order and reports unavailable data`() {
        val context = RuntimeEnvironment.getApplication()
        val mandoc = File(temp.root, "mandoc").apply { writeText("#!/bin/sh\n") }
        val apropos = File(temp.root, "apropos").apply { writeText("#!/bin/sh\n") }
        val statuses = HelpCompanions.apps.map { app ->
            HelpCompanionStatus(app.id, installed = app.id == HelpCompanion.API)
        }

        val facts = HelpDiagnosticsCollector(context, mandoc, apropos).collect(
            sessionCount = null,
            manPageCount = null,
            manPageScanFailed = true,
            companionStatuses = statuses,
            nightMode = null,
        )

        assertEquals(
            listOf(
                "App version", "Package", "Android", "ABIs", "Device", "Prefix", "Home",
                "Sessions", "Log level", "Night mode", "Soft keyboard",
                "Soft keyboard only without hardware", "Companions", "mandoc", "apropos",
                "Man pages",
            ),
            facts.map { it.label },
        )
        val byLabel = facts.associate { it.label to it.value }
        assertEquals(context.packageName, byLabel.getValue("Package"))
        assertEquals(TermuxConstants.TERMUX_PREFIX_DIR_PATH, byLabel.getValue("Prefix"))
        assertEquals(TermuxConstants.TERMUX_HOME_DIR_PATH, byLabel.getValue("Home"))
        assertEquals("unavailable", byLabel.getValue("Sessions"))
        assertEquals("unavailable", byLabel.getValue("Night mode"))
        assertEquals("present", byLabel.getValue("mandoc"))
        assertEquals("present", byLabel.getValue("apropos"))
        assertEquals("unavailable (scan failed)", byLabel.getValue("Man pages"))
        assertTrue(byLabel.getValue("Companions").contains("Termux:API: installed"))
        assertTrue(byLabel.getValue("Companions").contains("Termux:X11: not installed"))
        val text = HelpDiagnosticsFormatter.format(facts)
        assertTrue(text.startsWith("Termux Help diagnostics\n"))
        assertFalse(facts.any { it.label.contains("fingerprint", ignoreCase = true) })
        assertTrue(facts.none { it.label.contains('\n') || it.value.contains('\n') })
    }

    @Test
    fun `reads preference flags and reports tool and count state`() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = TermuxAppSharedPreferences.build(context, true)!!
        TermuxKeyboardPreferences(prefs).setSoftKeyboardEnabled(false)
        TermuxKeyboardPreferences(prefs).setSoftKeyboardEnabledOnlyIfNoHardware(true)
        val advanced = TermuxAdvancedPreferences(context, prefs)
        advanced.setLogLevel(2)

        val facts = HelpDiagnosticsCollector(
            context,
            File(temp.root, "missing-mandoc"),
            File(temp.root, "missing-apropos"),
        ).collect(
            sessionCount = 2,
            manPageCount = 5,
            manPageScanFailed = false,
            companionStatuses = emptyList(),
            nightMode = "dark",
        ).associate { it.label to it.value }

        assertEquals("2", facts.getValue("Sessions"))
        assertEquals("dark", facts.getValue("Night mode"))
        assertEquals("disabled", facts.getValue("Soft keyboard"))
        assertEquals("enabled", facts.getValue("Soft keyboard only without hardware"))
        assertEquals(Logger.getLogLevelLabel(context, 2, true), facts.getValue("Log level"))
        assertEquals("not present", facts.getValue("mandoc"))
        assertEquals("not present", facts.getValue("apropos"))
        assertEquals("5", facts.getValue("Man pages"))
    }
}
