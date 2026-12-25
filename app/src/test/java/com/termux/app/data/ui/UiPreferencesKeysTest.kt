package com.termux.app.data.ui

import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Pins the UI preference key set to the keys still read or written by the app. */
class UiPreferencesKeysTest {

    @Test
    fun `only used preference keys remain`() {
        val keys = UiPreferenceKeys::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java }
            .map { it.get(null) as String }
            .toSet()
        assertEquals(
            setOf(
                UiPreferenceKeys.SNIPPETS,
                UiPreferenceKeys.LINK_ACTION_SHEET,
                UiPreferenceKeys.BACKGROUND_FIT,
                UiPreferenceKeys.BACKGROUND_TINT,
                UiPreferenceKeys.BACKGROUND_TINT_ALPHA,
            ),
            keys,
        )
        assertFalse(keys.contains("tab_subtitles"))
        assertFalse(keys.contains("command_palette"))
    }
}
