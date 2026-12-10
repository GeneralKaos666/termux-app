package com.termux.app.activities

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.termux.app.data.settings.TermuxKeyboardPreferences
import com.termux.app.ui.settings.KeyboardScreen
import com.termux.app.ui.settings.KeyboardState
import com.termux.app.ui.keys.KeyLayoutGalleryActivity
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences

/**
 * Hosts the Compose [KeyboardScreen]. Every control persists immediately, so opening the terminal
 * again is enough for the change to take effect; there is no Apply action, matching the retired
 * XML screen.
 */
class KeyboardActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = TermuxAppSharedPreferences.build(this, true)
        val state = KeyboardState(
            if (preferences != null) TermuxKeyboardPreferences(preferences)
            else NoOpKeyboardPreferences,
        )

        setContent {
            TermuxShellTheme {
                KeyboardScreen(
                    state = state,
                    onBack = { finish() },
                    onOpenKeyLayouts = {
                        startActivity(Intent(this, KeyLayoutGalleryActivity::class.java))
                    },
                )
            }
        }
    }
}

/** Used when the shared preferences cannot be opened; the screen then shows defaults and ignores writes. */
private object NoOpKeyboardPreferences : com.termux.app.domain.settings.KeyboardPreferences {
    override fun isSoftKeyboardEnabled(): Boolean = false
    override fun setSoftKeyboardEnabled(value: Boolean) {}
    override fun isSoftKeyboardEnabledOnlyIfNoHardware(): Boolean = false
    override fun setSoftKeyboardEnabledOnlyIfNoHardware(value: Boolean) {}
    override fun getExtraKeysPreset(): String? = null
    override fun setExtraKeysPreset(value: String?) {}
    override fun getExtraKeysPage2Preset(): String? = null
    override fun setExtraKeysPage2Preset(value: String?) {}
}
