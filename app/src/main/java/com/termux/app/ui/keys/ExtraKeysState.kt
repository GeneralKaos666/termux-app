package com.termux.app.ui.keys

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf

/**
 * Compose-observable state of the bottom extra-keys bar.
 *
 * Owned by the Java [TermuxActivity], which mutates it as preferences and the
 * active key set change; Compose recomposes on assignment. The property setters are intentionally
 * public so Java can assign them directly.
 */
class ExtraKeysState {

    /** Whether the whole bar is shown. Mirrors the old "terminal toolbar" preference. */
    var visible: Boolean by mutableStateOf(false)

    /** Whether the floating extra-keys chevron handle and its outline are shown. */
    var handleVisible: Boolean by mutableStateOf(true)

    /**
     * Which page of the bar's pager is showing: [PAGE_KEYS] (the first key grid), [PAGE_KEYS_2] (the
     * second key grid, with its own layout) or [PAGE_WRITING] (the text-send field). Written by
     * Compose when the user swipes the pager, and by [textInputVisible] when Java toggles the
     * writing page. Out-of-range assignments are clamped.
     */
    var page: Int
        get() = pageState
        set(value) {
            pageState = value.coerceIn(PAGE_KEYS, PAGE_WRITING)
        }

    private var pageState: Int by mutableIntStateOf(PAGE_KEYS)

    /**
     * Whether the "type a line and send" field is showing, i.e. the pager is on [PAGE_WRITING].
     * Derived from [page] so the Java-facing contract in
     * [TermuxActivity] (get/setTextInputVisible) keeps working while Compose drives
     * the pager directly on swipes.
     */
    var textInputVisible: Boolean
        get() = page == PAGE_WRITING
        set(value) {
            page = if (value) PAGE_WRITING else PAGE_KEYS
        }

    /** Total height of the first key grid in pixels, or 0 when there are no keys to show. */
    var gridHeightPx: Int by mutableIntStateOf(0)

    /** Total height of the second key grid in pixels, or 0 when there are no keys to show. */
    var grid2HeightPx: Int by mutableIntStateOf(0)

    /**
     * Unsent text in the writing (text-send) field. Kept on the activity-owned state so hiding the
     * whole toolbar, which disposes the bar's writing field, preserves the draft until it is sent.
     */
    var textInputDraft: String by mutableStateOf("")

    companion object {
        /** Page index of the first extra-keys grid. */
        const val PAGE_KEYS = 0

        /** Page index of the second extra-keys grid, which has its own layout. */
        const val PAGE_KEYS_2 = 1

        /** Page index of the text-send field. */
        const val PAGE_WRITING = 2
    }
}
