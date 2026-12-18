package com.termux.app.ui.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_1
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_2
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.defaultSessionBarControls
import com.termux.app.domain.customization.component.legacySessionBarControls

/** The two panes of the component studio. */
enum class StudioTab { SESSION_BAR, EXTRA_KEYS }

/**
 * Compose-observable staged component edits.
 *
 * [saved] is the last applied customization, [draft] is what the previews and editors show. The
 * owning [com.termux.app.ui.appearance.AppearanceState] includes [isDirty] in its shared dirty
 * state; Apply validates and persists the resolved draft.
 */
class StudioState(saved: ComponentCustomization) {

    var saved: ComponentCustomization by mutableStateOf(saved)
        private set

    var draft: ComponentCustomization by mutableStateOf(saved)

    /**
     * Extra-key pages the user explicitly cleared with "Use property/preset instead" in this
     * studio session (or through a component reset). Untouched unset pages are seeded on Apply,
     * but these pages must stay null so property/preset/default resolution remains active.
     */
    private var clearedExtraKeysPages: Set<Int> by mutableStateOf(emptySet())
    private var savedClearedExtraKeysPages: Set<Int> by mutableStateOf(emptySet())

    internal val explicitlyClearedExtraKeysPages: Set<Int>
        get() = clearedExtraKeysPages

    val isDirty: Boolean
        get() = draft != saved || explicitlyClearedExtraKeysPages != savedClearedExtraKeysPages

    fun update(transform: (ComponentCustomization) -> ComponentCustomization) {
        draft = transform(draft)
    }

    fun discard() {
        draft = saved
        clearedExtraKeysPages = savedClearedExtraKeysPages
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
        clearedExtraKeysPages = clearedExtraKeysPages + listOf(EXTRA_KEYS_PAGE_1, EXTRA_KEYS_PAGE_2)
    }

    /** Clears one extra-key page back to property/preset/default resolution in the draft. */
    fun clearExtraKeysPage(page: Int) {
        draft = draft.copy(
            extraKeys = if (page == EXTRA_KEYS_PAGE_2) {
                draft.extraKeys.copy(page2 = null)
            } else {
                draft.extraKeys.copy(page1 = null)
            },
        )
        clearedExtraKeysPages = clearedExtraKeysPages + page
    }

    /** Marks a page as explicitly edited again after a previous clear. */
    fun markExtraKeysPageEdited(page: Int) {
        clearedExtraKeysPages = clearedExtraKeysPages - page
    }

    /** Restores the explicit-clear intent across rotation/process recreation. */
    fun restoreExplicitlyClearedExtraKeysPages(pages: Set<Int>) {
        clearedExtraKeysPages = pages
    }

    /**
     * Materializes the legacy session-bar controls from [layout] and the extra-key pages from
     * [sourceSnapshot], except pages explicitly cleared in this session. The result is the draft
     * that validation and Apply operate on.
     */
    fun materialize(
        layout: LayoutSettings,
        sourceSnapshot: ExtraKeysSourceSnapshot = DefaultExtraKeysSourceSnapshot,
    ): ComponentCustomization = draft.copy(
        sessionBar = draft.sessionBar.withMaterializedControls(layout),
        extraKeys = draft.extraKeys.withMaterializedPages(sourceSnapshot),
    )

    /**
     * Records a successful Apply. When [keepDraft] is true a later edit made during Apply stays
     * dirty against the newly saved baseline; otherwise the draft becomes the applied value.
     */
    fun markApplied(
        clean: ComponentCustomization,
        keepDraft: Boolean = false,
        appliedClearedPages: Set<Int> = explicitlyClearedExtraKeysPages,
    ) {
        saved = clean
        savedClearedExtraKeysPages = appliedClearedPages
        if (!keepDraft) {
            draft = clean
            clearedExtraKeysPages = appliedClearedPages
        }
    }

    private fun SessionBarCustomization.withMaterializedControls(
        layout: LayoutSettings,
    ): SessionBarCustomization = if (controls == null) {
        copy(controls = legacySessionBarControls(layout))
    } else {
        this
    }

    private fun ExtraKeysCustomization.withMaterializedPages(
        snapshot: ExtraKeysSourceSnapshot,
    ): ExtraKeysCustomization = copy(
        page1 = materializePage(EXTRA_KEYS_PAGE_1, page1, snapshot),
        page2 = materializePage(EXTRA_KEYS_PAGE_2, page2, snapshot),
    )

    private fun ExtraKeysCustomization.materializePage(
        page: Int,
        current: ExtraKeysPage?,
        snapshot: ExtraKeysSourceSnapshot,
    ): ExtraKeysPage? = current ?: if (page in clearedExtraKeysPages) {
        null
    } else {
        seededPage(page, snapshot)
    }
}
