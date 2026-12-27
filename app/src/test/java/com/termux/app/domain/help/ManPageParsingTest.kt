package com.termux.app.domain.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManPageParsingTest {

    @Test
    fun `filename parser accepts plain and gzipped manpage names`() {
        assertEquals(ManPageKey("foo", 1), ManPageFileName.parse("foo.1"))
        assertEquals(ManPageKey("my-tool", 8), ManPageFileName.parse("my-tool.8"))
        assertEquals(ManPageKey("printf", 3), ManPageFileName.parse("printf.3.gz"))
    }

    @Test
    fun `filename parser rejects invalid sections names and suffixes`() {
        for (name in listOf(
            "",
            ".1",
            "foo.0",
            "foo.9",
            "foo.10",
            "foo.1.bz2",
            "foo.1.gz.gz",
            "dir/foo.1",
            "..",
            "foo",
            "foo.",
            "foo.1/",
            "foo bar.1",
        )) {
            assertNull("expected rejected: $name", ManPageFileName.parse(name))
        }
    }

    @Test
    fun `canonical path guard keeps candidates inside the root boundary`() {
        val root = "/prefix/share/man/man1"

        assertTrue(ManPagePathPolicy.isInside(root, "/prefix/share/man/man1/foo.1"))
        assertTrue(ManPagePathPolicy.isInside(root, "/prefix/share/man/man1/sub/foo.1"))
        assertTrue(ManPagePathPolicy.isInside(root, "/prefix/share/man/man1/../man1/foo.1"))

        assertFalse(ManPagePathPolicy.isInside(root, root))
        assertFalse(ManPagePathPolicy.isInside(root, "/prefix/share/man/man1-evil/foo.1"))
        assertFalse(ManPagePathPolicy.isInside(root, "/prefix/share/man/man2/foo.2"))
        assertFalse(ManPagePathPolicy.isInside(root, "/prefix/share/man/man1/../../etc/passwd"))
        assertFalse(ManPagePathPolicy.isInside(root, "/prefix/share/man/man1/"))
        assertFalse(ManPagePathPolicy.isInside("", "/prefix/share/man/man1/foo.1"))
    }

    @Test
    fun `apropos parser reads names aliases sections and descriptions`() {
        val output = """
            ls (1) - list directory contents
            foo, bar (3) - Example API
              git-commit (1)   -   Record changes
            broken line
            no-desc (1) -
            (2) - empty name
            foo (9) - invalid section
            dup (1) - first
            dup (1) - second
            dup (1) - first
        """.trimIndent()

        val parsed = AproposParser.parse(output)

        assertEquals("list directory contents", parsed[ManPageKey("ls", 1)])
        assertEquals("Example API", parsed[ManPageKey("foo", 3)])
        assertEquals("Example API", parsed[ManPageKey("bar", 3)])
        assertEquals("Record changes", parsed[ManPageKey("git-commit", 1)])
        assertEquals("first", parsed[ManPageKey("dup", 1)])
        assertEquals(5, parsed.size)
        assertNull(parsed[ManPageKey("no-desc", 1)])
        assertNull(parsed[ManPageKey("foo", 9)])
    }

    @Test
    fun `apropos parser tolerates empty and garbage output`() {
        assertTrue(AproposParser.parse("").isEmpty())
        assertTrue(AproposParser.parse("\n \t \nnot apropos at all\n").isEmpty())
    }
}
