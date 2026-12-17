package com.termux.app.ui.studio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.R
import com.termux.app.data.customization.ComponentCodec
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.keys.ExtraKeysSourceReader
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.data.snippets.SnippetStore
import com.termux.app.data.ui.AndroidUiPreferences
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.ui.theme.TermuxShellTheme

/**
 * Hosts [StudioScreen]: edits both component bars in one shared draft, previews them live and
 * persists the draft only on Save.
 */
class StudioActivity : ComponentActivity() {

    internal lateinit var studioState: StudioState
        private set

    internal var currentTab: StudioTab by mutableStateOf(StudioTab.SESSION_BAR)

    private lateinit var sourceSnapshot: ExtraKeysSourceSnapshot

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val repository = CustomizationProvider.componentRepository
        val persisted = repository?.state?.value ?: ComponentCustomization()
        val snippets = SnippetStore(AndroidUiPreferences(this)).load()
        sourceSnapshot = ExtraKeysSourceReader(this).snapshot()
        val restoredDraft = savedInstanceState?.let { state ->
            val sessionBar = state.getString(STATE_SESSION_BAR)
            val extraKeys = state.getString(STATE_EXTRA_KEYS)
            if (sessionBar != null || extraKeys != null) {
                ComponentCustomization(
                    sessionBar = ComponentCodec.decodeSessionBarDraft(sessionBar),
                    extraKeys = ComponentCodec.decodeExtraKeysDraft(extraKeys),
                )
            } else {
                null
            }
        }
        studioState = StudioState(persisted).also { state ->
            if (restoredDraft != null) state.draft = restoredDraft
            val cleared = savedInstanceState
                ?.getString(STATE_CLEARED_PAGES)
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.toSet()
                .orEmpty()
            if (cleared.isNotEmpty()) state.restoreExplicitlyClearedExtraKeysPages(cleared)
        }
        currentTab = savedInstanceState?.getString(STATE_TAB)?.toStudioTab()
            ?: intent.getStringExtra(EXTRA_TAB)?.toStudioTab()
            ?: StudioTab.SESSION_BAR

        setContent {
            TermuxShellTheme {
                StudioScreen(
                    state = studioState,
                    tab = currentTab,
                    onTabChange = { currentTab = it },
                    onSave = { saveDraft() },
                    onDiscard = {
                        studioState.discard()
                        finish()
                    },
                    onBack = { finish() },
                    snippets = snippets,
                    sourceSnapshot = sourceSnapshot,
                )
            }
        }
    }

    /** Validates and persists the draft; failures leave the screen open with an error. */
    internal fun saveDraft() {
        val repository = CustomizationProvider.componentRepository
        if (repository == null) {
            studioState.reportMessage(getString(R.string.studio_save_failed))
            return
        }
        val layout = CustomizationProvider.repository?.state?.value?.layout ?: LayoutSettings()
        when (studioState.saveWithOutcome(repository, layout, sourceSnapshot)) {
            StudioSaveOutcome.Saved -> {
                setResult(RESULT_OK)
                finish()
            }
            is StudioSaveOutcome.Invalid -> {
                studioState.reportMessage(getString(R.string.studio_validation_failed))
            }
            StudioSaveOutcome.Rejected -> {
                studioState.reportMessage(getString(R.string.studio_save_failed))
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::studioState.isInitialized) {
            outState.putString(
                STATE_SESSION_BAR,
                ComponentCodec.encodeSessionBarDraft(studioState.draft.sessionBar),
            )
            outState.putString(
                STATE_EXTRA_KEYS,
                ComponentCodec.encodeExtraKeysDraft(studioState.draft.extraKeys),
            )
            outState.putString(STATE_TAB, currentTab.name)
            outState.putString(
                STATE_CLEARED_PAGES,
                studioState.explicitlyClearedExtraKeysPages.sorted().joinToString(","),
            )
        }
    }

    companion object {
        const val EXTRA_TAB = "com.termux.app.extra.STUDIO_TAB"
        private const val STATE_SESSION_BAR = "studio_state_session_bar"
        private const val STATE_EXTRA_KEYS = "studio_state_extra_keys"
        private const val STATE_TAB = "studio_state_tab"
        private const val STATE_CLEARED_PAGES = "studio_state_cleared_pages"

        internal fun intent(context: Context, tab: StudioTab): Intent =
            Intent(context, StudioActivity::class.java).putExtra(EXTRA_TAB, tab.name)

        fun start(context: Context, tab: StudioTab) {
            context.startActivity(intent(context, tab))
        }

        private fun String.toStudioTab(): StudioTab? =
            StudioTab.entries.firstOrNull { it.name == this }
    }
}
