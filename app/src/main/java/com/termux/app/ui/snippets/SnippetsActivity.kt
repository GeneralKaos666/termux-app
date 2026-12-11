package com.termux.app.ui.snippets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.termux.app.data.snippets.SnippetStore
import com.termux.app.data.ui.AndroidUiPreferences
import com.termux.app.domain.snippets.parseSnippets
import com.termux.app.domain.snippets.serializeSnippets
import com.termux.app.ui.theme.TermuxShellTheme

/**
 * Hosts the Compose [SnippetsScreen]. Apply persists the list through [SnippetStore] and closes, so
 * the terminal picks the new chips up on its next resume.
 */
class SnippetsActivity : ComponentActivity() {

    private lateinit var state: SnippetsState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        state = SnippetsState(SnippetStore(AndroidUiPreferences(this)))
        // Edits live in memory until Apply; keep them across process death and font/ui mode
        // recreation instead of silently dropping the draft.
        savedInstanceState?.getString(STATE_DRAFT)?.let { state.restore(parseSnippets(it)) }

        setContent {
            TermuxShellTheme {
                SnippetsScreen(
                    state = state,
                    onApply = {
                        state.save()
                        finish()
                    },
                    onDiscard = { finish() },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DRAFT, serializeSnippets(state.items))
    }

    private companion object {
        const val STATE_DRAFT = "snippets_draft"
    }
}
