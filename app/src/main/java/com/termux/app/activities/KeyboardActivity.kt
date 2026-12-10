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

        // A null build means the app cannot open its preferences at all (the builder has already
        // told the user); a fake would silently show and discard values, so close instead.
        val preferences = TermuxAppSharedPreferences.build(this, true) ?: run {
            finish()
            return
        }
        val state = KeyboardState(TermuxKeyboardPreferences(preferences))
        this.keyboardState = state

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

    override fun onResume() {
        super.onResume()
        // The key-layout gallery writes the same preset key, so re-read it on return.
        keyboardState?.refresh()
    }

    private var keyboardState: KeyboardState? = null
}
