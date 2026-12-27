package com.termux.app.data.help

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpManPageHtmlTest {

    private val background = 0xFF101418.toInt()
    private val foreground = 0xFFE6EDF3.toInt()
    private val accent = 0xFF7CC4FF.toInt()

    @Test
    fun `wrap includes utf8 viewport and only the passed colors`() {
        val html = HelpManPageHtml.wrap(
            manPageHtml = "<div class=\"manual-text\"><h1>GIT</h1></div>",
            backgroundArgb = background,
            foregroundArgb = foreground,
            accentArgb = accent,
        )

        assertTrue(html.contains("<meta charset=\"utf-8\">", ignoreCase = true))
        assertTrue(html.contains("name=\"viewport\"", ignoreCase = true))
        assertTrue(html.contains("#101418", ignoreCase = true))
        assertTrue(html.contains("#E6EDF3", ignoreCase = true))
        assertTrue(html.contains("#7CC4FF", ignoreCase = true))
        assertTrue(html.contains("<div class=\"manual-text\"><h1>GIT</h1></div>"))
        assertFalse(html.contains("<script", ignoreCase = true))
        assertFalse(html.contains("http://", ignoreCase = true))
        assertFalse(html.contains("https://", ignoreCase = true))
    }

    @Test
    fun `wrap styles code tables and headings without adding scripts`() {
        val html = HelpManPageHtml.wrap(
            manPageHtml = "<pre><code>git status</code></pre><table><tr><td>a</td></tr></table>",
            backgroundArgb = background,
            foregroundArgb = foreground,
            accentArgb = accent,
        )

        assertTrue(html.contains("pre"))
        assertTrue(html.contains("code"))
        assertTrue(html.contains("table"))
        assertTrue(html.contains("th"))
        assertTrue(html.contains("h1"))
        assertFalse(html.contains("<script", ignoreCase = true))
    }

    @Test
    fun `wrap strips script elements from unsafe input`() {
        val html = HelpManPageHtml.wrap(
            manPageHtml = "<p>safe</p><script>alert('x')</script><SCRIPT src=\"x\"></SCRIPT>",
            backgroundArgb = background,
            foregroundArgb = foreground,
            accentArgb = accent,
        )

        assertTrue(html.contains("<p>safe</p>"))
        assertFalse(html.contains("<script", ignoreCase = true))
        assertFalse(html.contains("alert('x')", ignoreCase = true))
    }
}
