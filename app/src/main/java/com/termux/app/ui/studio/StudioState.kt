package com.termux.app.ui.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_1
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_2
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.customization.component.defaultSessionBarControls
import com.termux.app.domain.customization.component.legacySessionBarControls
import com.termux.app.domain.customization.component.sanitized
import com.termux.app.domain.customization.component.validateComponentCustomization

/** The two panes of the component studio. */
enum class StudioTab { SESSION_BAR, EXTRA_KEYS }

/** Result of one validation-and-save attempt, so callers do not re-run validation. */
internal sealed interface StudioSaveOutcome {
    data object Saved : StudioSaveOutcome
    data class Invalid(val issues: List<ValidationIssue>) : StudioSaveOutcome
    data object Rejected : StudioSaveOutcome
}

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

    /**
     * Extra-key pages the user explicitly cleared with "Use property/preset instead" in this
     * studio session (or through a component reset). Untouched unset pages are seeded on Save, but
     * these pages must stay null so property/preset/default resolution remains active.
     */
    private val clearedExtraKeysPages = mutableSetOf<Int>()

    internal val explicitlyClearedExtraKeysPages: Set<Int>
        get() = clearedExtraKeysPages.toSet()

    val isDirty: Boolean
        get() = draft != saved

    fun update(transform: (ComponentCustomization) -> ComponentCustomization) {
        draft = transform(draft)
    }

    fun discard() {
        draft = saved
        clearedExtraKeysPages.clear()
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
        clearedExtraKeysPages += listOf(EXTRA_KEYS_PAGE_1, EXTRA_KEYS_PAGE_2)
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
        clearedExtraKeysPages += page
    }

    /** Marks a page as explicitly edited again after a previous clear. */
    fun markExtraKeysPageEdited(page: Int) {
        clearedExtraKeysPages -= page
    }

    /** Restores the explicit-clear intent across rotation/process recreation. */
    fun restoreExplicitlyClearedExtraKeysPages(pages: Set<Int>) {
        clearedExtraKeysPages.clear()
        clearedExtraKeysPages += pages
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
     *
     * Saving always materializes the legacy session-bar controls and both extra-key pages from
     * the effective seed (valid imported property page, else selected preset/default), except
     * pages explicitly cleared in this studio session.
     */
    fun save(
        repository: ComponentCustomizationRepository,
        layout: LayoutSettings = LayoutSettings(),
        sourceSnapshot: ExtraKeysSourceSnapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = false,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
        ),
    ): Boolean = saveWithOutcome(repository, layout, sourceSnapshot) == StudioSaveOutcome.Saved

    /**
     * Validates and persists the draft once, returning the validation issues when they block the
     * save or [StudioSaveOutcome.Rejected] when the repository rejects the write.
     */
    fun saveWithOutcome(
        repository: ComponentCustomizationRepository,
        layout: LayoutSettings = LayoutSettings(),
        sourceSnapshot: ExtraKeysSourceSnapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = false,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
        ),
    ): StudioSaveOutcome {
        val resolvedDraft = draft.copy(
            sessionBar = draft.sessionBar.withMaterializedControls(layout),
            extraKeys = draft.extraKeys.withMaterializedPages(sourceSnapshot),
        )
        val issues = validateComponentCustomization(resolvedDraft)
        if (issues.isNotEmpty()) return StudioSaveOutcome.Invalid(issues)
        val clean = resolvedDraft.sanitized()
        if (!repository.replace(clean)) return StudioSaveOutcome.Rejected
        saved = clean
        draft = clean
        return StudioSaveOutcome.Saved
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
        page1 = page1 ?: if (EXTRA_KEYS_PAGE_1 in clearedExtraKeysPages) {
            null
        } else {
            seededPage(EXTRA_KEYS_PAGE_1, snapshot)
        },
        page2 = page2 ?: if (EXTRA_KEYS_PAGE_2 in clearedExtraKeysPages) {
            null
        } else {
            seededPage(EXTRA_KEYS_PAGE_2, snapshot)
        },
    )
}
