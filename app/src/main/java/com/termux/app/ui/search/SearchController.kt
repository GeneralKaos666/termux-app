package com.termux.app.ui.search

import com.termux.terminal.SearchMatch

/**
 * Boundary between the find bar and the terminal. Implemented by the activity; kept as an
 * interface so `ui.search` never imports the activity or service layers.
 */
interface SearchController {
    fun search(query: String, ignoreCase: Boolean, useRegex: Boolean, wholeWord: Boolean): List<SearchMatch>
    fun validateRegex(query: String): String?
    fun applyHighlights(matches: List<SearchMatch>, activeIndex: Int)
    fun clearHighlights()
    fun scrollTo(match: SearchMatch)
}
