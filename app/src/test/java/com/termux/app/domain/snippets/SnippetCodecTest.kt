package com.termux.app.domain.snippets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnippetCodecTest {

    @Test
    fun `blank lines are skipped`() {
        val snippets = parseSnippets("\n\nbuild\tnpm run build\n\n")
        assertEquals(listOf("build"), snippets.map { it.label })
    }

    @Test
    fun `tabs inside command are preserved`() {
        val snippets = parseSnippets("build\tnpm\trun\tbuild -- --watch")
        assertEquals("npm\trun\tbuild -- --watch", snippets.single().command)
    }

    @Test
    fun `label and command are trimmed`() {
        val snippets = parseSnippets("  build  \t  make all  ")
        assertEquals("build", snippets.single().label)
        assertEquals("make all", snippets.single().command)
    }

    @Test
    fun `a row without a command is dropped`() {
        assertEquals(emptyList<Snippet>(), parseSnippets("no tab here\n"))
    }

    @Test
    fun `a row with a blank label is dropped`() {
        assertEquals(emptyList<Snippet>(), parseSnippets("\tnpm run build\n"))
    }

    @Test
    fun `null input is empty`() {
        assertEquals(emptyList<Snippet>(), parseSnippets(null))
    }

    @Test
    fun `ids are assigned in order`() {
        val snippets = parseSnippets("a\ta\nb\tb")
        assertEquals(listOf("snippet-1", "snippet-2"), snippets.map { it.id })
    }

    @Test
    fun `serialize round trips through parse`() {
        val snippets = parseSnippets("build\tnpm run build\nls\tls -la")
        assertEquals(snippets.map { it.label to it.command }, parseSnippets(serializeSnippets(snippets)).map { it.label to it.command })
    }

    @Test
    fun `deleting a snippet does not renumber remaining ids`() {
        val original = parseSnippets("a\ta\nb\tb\nc\tc")
        assertEquals(listOf("snippet-1", "snippet-2", "snippet-3"), original.map { it.id })

        val reloaded = parseSnippets(serializeSnippets(original.drop(1)))

        assertEquals(listOf("snippet-2", "snippet-3"), reloaded.map { it.id })
        assertEquals(listOf("b" to "b", "c" to "c"), reloaded.map { it.label to it.command })
    }

    @Test
    fun `reordering preserves ids`() {
        val original = parseSnippets("a\ta\nb\tb")

        val reloaded = parseSnippets(serializeSnippets(original.reversed()))

        assertEquals(listOf("snippet-2", "snippet-1"), reloaded.map { it.id })
        assertEquals(listOf("b" to "b", "a" to "a"), reloaded.map { it.label to it.command })
    }

    @Test
    fun `legacy rows still get positional ids on first migration`() {
        val legacy = "build\tnpm run build\nls\tls -la\npwd\tpwd"

        val parsed = parseSnippets(legacy)

        assertEquals(listOf("snippet-1", "snippet-2", "snippet-3"), parsed.map { it.id })
        assertEquals(listOf("build", "ls", "pwd"), parsed.map { it.label })
    }

    @Test
    fun `serialized rows use the versioned header`() {
        val snippets = parseSnippets("build\tnpm run build")
        val raw = serializeSnippets(snippets)
        assertTrue(raw.startsWith("#termux-snippets-v2\n"))
        assertEquals(snippets.map { it.id }, parseSnippets(raw).map { it.id })
    }

    @Test
    fun `invalid or duplicate stored ids are repaired without collision`() {
        val raw = listOf(
            "#termux-snippets-v2",
            "not-an-id\tbad\tcmd 1",
            "snippet-2\tkeep\tcmd 2",
            "snippet-2\tduplicate\tcmd 3",
            "snippet-21\tout of range\tcmd 4",
        ).joinToString("\n")

        val parsed = parseSnippets(raw)

        assertEquals(listOf("snippet-1", "snippet-2", "snippet-3", "snippet-4"), parsed.map { it.id })
        assertEquals(listOf("bad", "keep", "duplicate", "out of range"), parsed.map { it.label })
        assertEquals(listOf("cmd 1", "cmd 2", "cmd 3", "cmd 4"), parsed.map { it.command })
    }

    @Test
    fun `snippet ids use the generated format and bounds`() {
        assertTrue(isValidSnippetId("snippet-1"))
        assertTrue(isValidSnippetId("snippet-20"))
        assertFalse(isValidSnippetId("snippet-0"))
        assertFalse(isValidSnippetId("snippet-21"))
        assertFalse(isValidSnippetId("snippet-01"))
        assertFalse(isValidSnippetId("snippet-" + "1".repeat(5000)))
        assertFalse(isValidSnippetId("keep-me"))
    }
}
