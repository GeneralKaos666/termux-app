package com.termux.app.ui.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.defaultSessionBarControls
import com.termux.app.domain.customization.component.sanitized
import com.termux.app.domain.customization.component.validateComponentCustomization

/** The two panes of the component studio. */
enum class StudioTab { SESSION_BAR, EXTRA_KEYS }

/**
 * Compose-observable staged component edits.
 *
 * [saved] is the last persisted customization, [draft] is what the previews and editors show. Save
 * validates the raw draft first, so invalid values stay visible instead of being silently dropped.
 */
internal class StudioState(saved: ComponentCustomization) {

    var saved: ComponentCustomization by mutableStateOf(saved)
        private set

    var draft: ComponentCustomization by mutableStateOf(saved)

    /** A transient message for the screen's snackbar, cleared after it is shown. */
    var message: String? by mutableStateOf(null)

    val isDirty: Boolean
        get() = draft != saved

    fun update(transform: (ComponentCustomization) -> ComponentCustomization) {
        draft = transform(draft)
    }

    fun discard() {
        draft = saved
    }

    /** Resets the session bar to the explicit default controls and default style. */
    fun resetSessionBar() {
        draft = draft.copy(
            sessionBar = SessionBarCustomization(controls = defaultSessionBarControls()),
        )
    }

    /** Resets the extra keys to defaults (unset pages, default style). */
    fun resetExtraKeys() {
        draft = draft.copy(extraKeys = ExtraKeysCustomization())
    }

    fun reportMessage(text: String) {
        message = text
    }

    fun clearMessage() {
        message = null
    }

    /**
     * Validates and persists the draft. An invalid or rejected draft stays in [draft] and [saved]
     * is unchanged, so the caller can keep the screen open.
     */
    fun save(repository: ComponentCustomizationRepository): Boolean {
        if (validateComponentCustomization(draft).isNotEmpty()) return false
        val clean = draft.sanitized()
        if (!repository.replace(clean)) return false
        saved = clean
        draft = clean
        return true
    }
}
