package com.termux.app.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Find-bar behavior: owns the [SearchUiState] and drives a [SearchController]. Compose observes
 * [state] directly; no Android or session types live here.
 */
class SearchSession(
    private val controller: SearchController,
    private val scope: CoroutineScope? = null,
    private val debounceMs: Long = 0,
) {

    var state by mutableStateOf(SearchUiState())
        private set

    private var searchJob: Job? = null

    /** Incremented per request; a background result for an older query is discarded. */
    private var searchGeneration = 0

    fun open() {
        state = state.copy(visible = true)
    }

    fun close() {
        searchJob?.cancel()
        searchGeneration++
        state = close(state)
        controller.clearHighlights()
    }

    fun updateQuery(query: String) {
        state = state.copy(query = query)
        searchJob?.cancel()
        if (query.isEmpty() || scope == null || debounceMs <= 0) {
            reSearch()
        } else {
            searchJob = scope.launch {
                delay(debounceMs)
                reSearch()
            }
        }
    }

    fun setIgnoreCase(value: Boolean) {
        searchJob?.cancel()
        state = state.copy(ignoreCase = value)
        reSearch()
    }

    fun setUseRegex(value: Boolean) {
        searchJob?.cancel()
        state = state.copy(useRegex = value)
        reSearch()
    }

    fun setWholeWord(value: Boolean) {
        searchJob?.cancel()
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
        val useRegex = state.useRegex
        val ignoreCase = state.ignoreCase
        val wholeWord = state.wholeWord
        if (query.isEmpty()) {
            searchGeneration++
            state = withQuery(state, query, emptyList(), null)
            controller.clearHighlights()
            return
        }
        val error = if (useRegex) controller.validateRegex(query) else null
        if (error != null) {
            searchGeneration++
            state = withQuery(state, query, emptyList(), error)
            controller.clearHighlights()
            return
        }

        val generation = ++searchGeneration
        fun publish(matches: List<com.termux.terminal.SearchMatch>) {
            if (generation != searchGeneration) return
            state = withQuery(state, query, matches, null)
            pushHighlights()
        }

        val searchScope = scope
        if (searchScope == null) {
            // Plain JVM callers/tests drive the session synchronously.
            publish(controller.search(query, ignoreCase, useRegex, wholeWord))
            return
        }
        searchJob?.cancel()
        searchJob = searchScope.launch {
            // A large scrollback or catastrophic regex must not block the frame that drew the
            // query. The engine read is read-only; generation guards against a late result.
            val matches = withContext(Dispatchers.Default) {
                controller.search(query, ignoreCase, useRegex, wholeWord)
            }
            publish(matches)
        }
    }

    private fun pushHighlights() {
        controller.applyHighlights(state.matches, state.activeIndex)
        state.matches.getOrNull(state.activeIndex)?.let(controller::scrollTo)
    }
}
