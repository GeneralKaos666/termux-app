package com.termux.app.ui.settings

import android.os.Looper
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.domain.settings.ExtraKeysPreset
import com.termux.app.domain.settings.KeyboardPreferences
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
    fun `extra keys controls are gone from the keyboard screen`() {
        compose.setContent {
            KeyboardScreen(state = KeyboardState(ScreenKeyboardPreferences()), onBack = {})
        }

        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD).assertExists()
        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE).assertExists()
        compose.onNodeWithText("Extra keys").assertDoesNotExist()
        compose.onNodeWithText("Preset").assertDoesNotExist()
        compose.onNodeWithText("Show extra-keys chevron").assertDoesNotExist()
    }

    @Test
    fun `keyboard screen shows clearer intro and toggle copy`() {
        compose.setContent {
            KeyboardScreen(state = KeyboardState(ScreenKeyboardPreferences()), onBack = {})
        }

        compose.onNodeWithText("Choose when the on-screen keyboard appears in terminal sessions.").assertExists()
        compose.onNodeWithText("On-screen keyboard").assertExists()
        compose.onNodeWithText("Soft keyboard").assertExists()
        compose.onNodeWithText("Hide soft keyboard with a hardware keyboard").assertExists()
        compose.onNodeWithText("Keep the on-screen keyboard hidden.").assertExists()
        compose.onNodeWithText("Turn on the on-screen keyboard to change this.").assertExists()
        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE).assertIsNotEnabled()
    }

    @Test
    fun `dependent switch enables and explains its copy once soft keyboard is on`() {
        val preferences = ScreenKeyboardPreferences()
        val state = KeyboardState(preferences)
        compose.setContent { KeyboardScreen(state = state, onBack = {}) }

        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE).assertIsEnabled()
        compose.onNodeWithText("Shown even when a physical keyboard is connected. (Default)").assertExists()
        compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE).performClick()
        compose.waitForIdle()
        assertTrue(preferences.onlyIfNoHardware)
        compose.onNodeWithText("Hidden while a physical keyboard is connected.").assertExists()
    }
}
