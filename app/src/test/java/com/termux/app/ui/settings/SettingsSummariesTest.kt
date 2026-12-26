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

    @Test
    fun `floating state maps to shown summary and matching action`() {
        assertEquals(FloatDisplayState.HIDDEN, floatDisplayState(false, false, false))
        assertEquals(FloatDisplayState.RUNNING, floatDisplayState(false, false, true))
        assertEquals(FloatDisplayState.OPEN, floatDisplayState(true, false, true))
        assertEquals(FloatDisplayState.BUBBLE, floatDisplayState(false, true, true))
        assertEquals(R.string.settings_float_summary_off, floatSummaryRes(FloatDisplayState.HIDDEN))
        assertEquals(R.string.settings_float_summary_running, floatSummaryRes(FloatDisplayState.RUNNING))
        assertEquals(R.string.settings_float_summary_open, floatSummaryRes(FloatDisplayState.OPEN))
        assertEquals(R.string.settings_float_summary_bubble, floatSummaryRes(FloatDisplayState.BUBBLE))
        assertEquals(R.string.settings_float_action_show, floatActionRes(FloatDisplayState.HIDDEN))
        assertEquals(R.string.settings_float_action_show, floatActionRes(FloatDisplayState.RUNNING))
        assertEquals(R.string.settings_float_action_hide, floatActionRes(FloatDisplayState.OPEN))
        assertEquals(R.string.settings_float_action_expand, floatActionRes(FloatDisplayState.BUBBLE))
    }
}
