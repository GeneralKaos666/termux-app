package com.termux.app.ui.search

import com.termux.terminal.SearchMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchUiStateTest {

    private val matches = listOf(
        SearchMatch(0, 0, 0, 3),
        SearchMatch(1, 2, 1, 5),
    )

    @Test
    fun nextWrapsForward() {
        var state = SearchUiState(visible = true, matches = matches, activeIndex = 0)
        state = next(state)
        assertEquals(1, state.activeIndex)
        state = next(state)
        assertEquals(0, state.activeIndex)
    }

    @Test
    fun previousWrapsBackward() {
        var state = SearchUiState(visible = true, matches = matches, activeIndex = 0)
        state = previous(state)
        assertEquals(1, state.activeIndex)
        state = previous(state)
        assertEquals(0, state.activeIndex)
    }

    @Test
    fun noMatchesMeansMinusOne() {
        val state = SearchUiState(visible = true)
        assertEquals(-1, next(state).activeIndex)
        assertEquals(-1, previous(state).activeIndex)
    }

    @Test
    fun queryResetsActiveMatch() {
        val state = withQuery(
            SearchUiState(visible = true, activeIndex = 1),
            "abc",
            matches,
            null,
        )
        assertEquals(0, state.activeIndex)
        assertEquals("abc", state.query)
        assertEquals(matches, state.matches)
    }

    @Test
    fun queryWithoutMatchesClearsTheIndex() {
        val state = withQuery(SearchUiState(visible = true), "zzz", emptyList(), null)
        assertEquals(-1, state.activeIndex)
    }

    @Test
    fun regexErrorSurvivesNavigationAndClearsOnTheNextQuery() {
        var state = SearchUiState(visible = true, query = "(", useRegex = true, regexError = "bad pattern")
        state = next(state)
        assertEquals("bad pattern", state.regexError)
        state = withQuery(state, "a", matches, null)
        assertNull(state.regexError)
    }

    @Test
    fun closeClearsEverything() {
        val state = close(
            SearchUiState(visible = true, query = "abc", matches = matches, activeIndex = 1, regexError = "e"),
        )
        assertFalse(state.visible)
        assertEquals("", state.query)
        assertTrue(state.matches.isEmpty())
        assertEquals(-1, state.activeIndex)
        assertNull(state.regexError)
    }
}
