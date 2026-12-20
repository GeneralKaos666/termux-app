package com.termux.app.ui.settings

import com.termux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsSummariesTest {

    @Test
    fun `keyboard summary maps all three outcomes`() {
        assertEquals(R.string.settings_keyboard_summary_off, keyboardSummaryRes(false, false))
        assertEquals(R.string.settings_keyboard_summary_off, keyboardSummaryRes(false, true))
        assertEquals(R.string.settings_keyboard_summary_only_no_hardware, keyboardSummaryRes(true, true))
        assertEquals(R.string.settings_keyboard_summary_on, keyboardSummaryRes(true, false))
    }

    @Test
    fun `build summaries formats keyboard and advanced values`() {
        val summaries = buildSettingsSummaries(
            softKeyboardEnabled = true,
            onlyIfNoHardware = true,
            logLevel = 3,
            formatKeyboard = { "K:$it" },
            formatLogLevel = { "L:$it" },
            formatAdvanced = { "A:$it" },
        )
        assertEquals("K:${R.string.settings_keyboard_summary_only_no_hardware}", summaries.keyboard)
        assertEquals("A:L:3", summaries.advanced)
    }

    @Test
    fun `null inputs keep static fallback summaries`() {
        val summaries = buildSettingsSummaries(
            softKeyboardEnabled = null,
            onlyIfNoHardware = null,
            logLevel = null,
            formatKeyboard = { "unused" },
            formatLogLevel = { "unused" },
            formatAdvanced = { "unused" },
        )
        assertNull(summaries.keyboard)
        assertNull(summaries.advanced)
    }
}
