package com.termux.app.ui.search

import com.termux.terminal.SearchMatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SearchSessionTest {

    private class FakeController : SearchController {
        var searches = mutableListOf<String>()
        var lastOptions: Triple<Boolean, Boolean, Boolean>? = null
        var highlights: Pair<List<SearchMatch>, Int>? = null
        var cleared = 0
        var scrolled: SearchMatch? = null
        var regexError: String? = null
        var results: List<SearchMatch> = emptyList()
        var onSearch: (() -> Unit)? = null

        override fun search(query: String, ignoreCase: Boolean, useRegex: Boolean, wholeWord: Boolean): List<SearchMatch> {
            onSearch?.invoke()
            searches.add(query)
            lastOptions = Triple(ignoreCase, useRegex, wholeWord)
            return results
        }

        override fun validateRegex(query: String): String? = regexError

        override fun applyHighlights(matches: List<SearchMatch>, activeIndex: Int) {
            highlights = matches to activeIndex
        }

        override fun clearHighlights() {
            cleared++
            highlights = null
        }

        override fun scrollTo(match: SearchMatch) {
            scrolled = match
        }
    }

    private val matches = listOf(SearchMatch(0, 0, 0, 3), SearchMatch(2, 1, 2, 4))

    @Test
    fun querySearchesAndAppliesFirstMatch() {
        val controller = FakeController().apply { results = matches }
        val session = SearchSession(controller).apply { open() }

        session.updateQuery("abc")

        assertEquals(listOf("abc"), controller.searches)
        assertEquals(matches, session.state.matches)
        assertEquals(0, session.state.activeIndex)
        assertEquals(matches to 0, controller.highlights)
        assertEquals(matches[0], controller.scrolled)
    }

    @Test
    fun nextAndPreviousApplyTheWrappedHighlight() {
        val controller = FakeController().apply { results = matches }
        val session = SearchSession(controller).apply { open() }
        session.updateQuery("abc")

        session.next()
        assertEquals(1, session.state.activeIndex)
        assertEquals(matches to 1, controller.highlights)

        session.next()
        assertEquals(0, session.state.activeIndex)
    }

    @Test
    fun optionChangeRerunsSearchWithNewOptions() {
        val controller = FakeController().apply { results = matches }
        val session = SearchSession(controller).apply { open() }
        session.updateQuery("abc")

        session.setUseRegex(true)

        assertEquals(2, controller.searches.size)
        assertEquals(Triple(true, true, false), controller.lastOptions)
    }

    @Test
    fun invalidRegexClearsExistingHighlightsAndShowsTheError() {
        val controller = FakeController().apply { results = matches }
        val session = SearchSession(controller).apply { open() }
        session.updateQuery("abc")
        assertEquals(matches to 0, controller.highlights)

        controller.regexError = "bad pattern"
        controller.searches.clear()
        session.setUseRegex(true)
        session.updateQuery("(")

        assertEquals("bad pattern", session.state.regexError)
        assertTrue(controller.searches.isEmpty())
        assertTrue(session.state.matches.isEmpty())
        assertNull("existing highlights are cleared for an invalid pattern", controller.highlights)
        assertTrue("the view was told to clear", controller.cleared > 0)
    }

    @Test
    fun emptyQueryClearsExistingHighlights() {
        val controller = FakeController().apply { results = matches }
        val session = SearchSession(controller).apply { open() }
        session.updateQuery("abc")

        session.updateQuery("")

        assertTrue(session.state.matches.isEmpty())
        assertNull(controller.highlights)
    }

    @Test
    fun scopedSearchRunsOnTheSessionDispatcher() {
        val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "search-session") }
        val dispatcher = executor.asCoroutineDispatcher()
        val searched = CountDownLatch(1)
        var searchThread: String? = null
        val controller = FakeController().apply {
            results = matches
            onSearch = {
                searchThread = Thread.currentThread().name
                searched.countDown()
            }
        }
        val session = SearchSession(controller, CoroutineScope(dispatcher)).apply { open() }

        try {
            session.updateQuery("abc")
            assertTrue("search did not run", searched.await(5, TimeUnit.SECONDS))
            assertTrue(
                "the engine search must run on the session dispatcher so it cannot race PTY writes, was $searchThread",
                searchThread!!.startsWith("search-session"),
            )
        } finally {
            dispatcher.close()
        }
    }

    @Test
    fun closeClearsHighlightsAndState() {
        val controller = FakeController().apply { results = matches }
        val session = SearchSession(controller).apply { open() }
        session.updateQuery("abc")

        session.close()

        assertFalse(session.state.visible)
        assertEquals("", session.state.query)
        assertTrue(session.state.matches.isEmpty())
        assertEquals(1, controller.cleared)
        assertNull(session.state.regexError)
    }
}
