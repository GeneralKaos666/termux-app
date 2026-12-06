package com.termux.app.ui.search

import com.termux.terminal.SearchMatch

/**
 * Find-bar state. Pure data so the wrap/count/close rules are unit-tested without Compose or
 * Android; the activity adapter owns the terminal calls.
 */
data class SearchUiState(
    val visible: Boolean = false,
    val query: String = "",
    val ignoreCase: Boolean = true,
    val useRegex: Boolean = false,
    val wholeWord: Boolean = false,
    val matches: List<SearchMatch> = emptyList(),
    val activeIndex: Int = -1,
    val regexError: String? = null,
)

fun next(state: SearchUiState): SearchUiState {
    val count = state.matches.size
    if (count == 0) return state.copy(activeIndex = -1)
    val index = if (state.activeIndex !in 0 until count) 0 else (state.activeIndex + 1) % count
    return state.copy(activeIndex = index)
}

fun previous(state: SearchUiState): SearchUiState {
    val count = state.matches.size
    if (count == 0) return state.copy(activeIndex = -1)
    val index = if (state.activeIndex !in 0 until count) count - 1 else (state.activeIndex - 1 + count) % count
    return state.copy(activeIndex = index)
}

fun withQuery(
    state: SearchUiState,
    query: String,
    matches: List<SearchMatch>,
    regexError: String?,
): SearchUiState = state.copy(
    query = query,
    matches = matches,
    activeIndex = if (matches.isEmpty()) -1 else 0,
    regexError = regexError,
)

fun withMatches(state: SearchUiState, matches: List<SearchMatch>): SearchUiState =
    state.copy(matches = matches, activeIndex = if (matches.isEmpty()) -1 else 0)

fun close(state: SearchUiState): SearchUiState = SearchUiState(visible = false)
