package com.termux.app.ui.settings

import android.os.Looper
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.domain.settings.KeyboardPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

private class ScreenKeyboardPreferences : KeyboardPreferences {
    var softEnabled = false
    var onlyIfNoHardware = false
    var extraKeysHandle = true
    var preset: String? = ExtraKeysPreset.DEFAULT
    var preset2: String? = ExtraKeysPreset.PAGE2_DEFAULT

    override fun isSoftKeyboardEnabled(): Boolean = softEnabled
    override fun setSoftKeyboardEnabled(value: Boolean) { softEnabled = value }
    override fun isSoftKeyboardEnabledOnlyIfNoHardware(): Boolean = onlyIfNoHardware
    override fun setSoftKeyboardEnabledOnlyIfNoHardware(value: Boolean) { onlyIfNoHardware = value }
    override fun shouldShowExtraKeysHandle(): Boolean = extraKeysHandle
    override fun setShowExtraKeysHandle(value: Boolean) { extraKeysHandle = value }
    override fun getExtraKeysPreset(): String? = preset
    override fun setExtraKeysPreset(value: String?) { preset = value }
    override fun getExtraKeysPage2Preset(): String? = preset2
    override fun setExtraKeysPage2Preset(value: String?) { preset2 = value }
}

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class KeyboardScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `toggling the soft keyboard persists it`() {
        val preferences = ScreenKeyboardPreferences()
        val state = KeyboardState(preferences)
        compose.setContent {
            KeyboardScreen(state = state, onBack = {})
        }

        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD).assertIsOff()
        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(preferences.softEnabled)
        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD).assertIsOn()
    }

    @Test
    fun `toggling the extra-keys chevron persists it`() {
        val preferences = ScreenKeyboardPreferences()
        val state = KeyboardState(preferences)
        compose.setContent {
            KeyboardScreen(state = state, onBack = {})
        }

        compose.onNodeWithTag(KeyboardTags.EXTRA_KEYS_HANDLE).assertIsOn()
        compose.onNodeWithTag(KeyboardTags.EXTRA_KEYS_HANDLE).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(false, preferences.extraKeysHandle)
        assertEquals(false, state.showExtraKeysHandle)
        compose.onNodeWithTag(KeyboardTags.EXTRA_KEYS_HANDLE).assertIsOff()
    }

    @Test
    fun `selecting a page one preset persists and shows it`() {
        val preferences = ScreenKeyboardPreferences()
        val state = KeyboardState(preferences)
        compose.setContent {
            KeyboardScreen(state = state, onBack = {})
        }

        compose.onNodeWithTag(KeyboardTags.presetChip(1, "vim")).performScrollTo().performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("vim", preferences.preset)
        assertEquals("vim", state.pageOnePreset)
    }

    @Test
    fun `key layouts preview row is gone`() {
        compose.setContent {
            KeyboardScreen(state = KeyboardState(ScreenKeyboardPreferences()), onBack = {})
        }

        compose.onNodeWithText("Key layouts").assertDoesNotExist()
    }
}
