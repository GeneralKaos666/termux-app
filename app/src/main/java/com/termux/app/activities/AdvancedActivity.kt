package com.termux.app.activities

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.termux.app.data.settings.TermuxAdvancedPreferences
import com.termux.app.ui.backup.BackupActivity
import com.termux.app.ui.settings.AdvancedScreen
import com.termux.app.ui.settings.AdvancedState
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences

/**
 * Hosts the Compose [AdvancedScreen]. Every control persists immediately, so opening the terminal
 * again is enough for the change to take effect; there is no Apply action, matching the retired
 * XML screen.
 */
class AdvancedActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // A null build means the app cannot open its preferences at all (the builder has already
        // told the user); a fake would silently show and discard values, so close instead.
        val preferences = TermuxAppSharedPreferences.build(this, true) ?: run {
            finish()
            return
        }
        val state = AdvancedState(TermuxAdvancedPreferences(applicationContext, preferences))

        setContent {
            TermuxShellTheme {
                AdvancedScreen(
                    state = state,
                    onBack = { finish() },
                    onOpenBackup = {
                        startActivity(Intent(this@AdvancedActivity, BackupActivity::class.java))
                    },
                )
            }
        }
    }
}
