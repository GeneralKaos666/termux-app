package com.termux.app.data.settings

import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** The extra-keys chevron switch round-trips through the app preferences. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxKeyboardPreferencesTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private fun preferences(): TermuxKeyboardPreferences =
        TermuxKeyboardPreferences(TermuxAppSharedPreferences.build(context, true)!!)

    @After
    fun reset() {
        preferences().setShowExtraKeysHandle(true)
    }

    @Test
    fun `the extra-keys chevron defaults on`() {
        assertTrue(preferences().shouldShowExtraKeysHandle())
    }

    @Test
    fun `the extra-keys chevron preference round-trips`() {
        preferences().setShowExtraKeysHandle(false)
        assertFalse(preferences().shouldShowExtraKeysHandle())

        preferences().setShowExtraKeysHandle(true)
        assertTrue(preferences().shouldShowExtraKeysHandle())
    }
}
