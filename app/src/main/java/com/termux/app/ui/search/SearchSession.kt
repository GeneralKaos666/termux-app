package com.termux.app.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.terminal.SearchMatch

/**
 * Find-bar behavior: owns the [SearchUiState] and drives a [SearchController]. Compose observes
 * [state] directly; no Android or session types live here.
 */
class SearchSession(private val controller: SearchController) {

    var state by mutableStateOf(SearchUiState())
        private set

    fun open() {
        state = state.copy(visible = true)
    }

    fun close() {
        state = close(state)
        controller.clearHighlights()
    }

    fun updateQuery(query: String) {
        state = state.copy(query = query)
        reSearch()
    }

    fun setIgnoreCase(value: Boolean) {
        state = state.copy(ignoreCase = value)
        reSearch()
    }

    fun setUseRegex(value: Boolean) {
        state = state.copy(useRegex = value)
        reSearch()
    }

    fun setWholeWord(value: Boolean) {
        state = state.copy(wholeWord = value)
        reSearch()
    }

    fun next() {
        state = next(state)
        pushHighlights()
    }

    fun previous() {
        state = previous(state)
        pushHighlights()
    }

    private fun reSearch() {
        val query = state.query
        if (query.isEmpty()) {
            state = withQuery(state, query, emptyList(), null)
            controller.clearHighlights()
            return
        }
        val error = if (state.useRegex) controller.validateRegex(query) else null
        if (error != null) {
            state = withQuery(state, query, emptyList(), error)
            controller.clearHighlights()
            return
        }
        val matches = controller.search(query, state.ignoreCase, state.useRegex, state.wholeWord)
        state = withQuery(state, query, matches, null)
        pushHighlights()
    }

    private fun pushHighlights() {
        controller.applyHighlights(state.matches, state.activeIndex)
        state.matches.getOrNull(state.activeIndex)?.let(controller::scrollTo)
    }
}
