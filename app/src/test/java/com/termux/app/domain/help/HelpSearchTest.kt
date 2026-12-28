package com.termux.app.domain.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpSearchTest {

    private fun topic(
        id: HelpTopicId,
        title: String,
        keywords: List<String> = emptyList(),
        blocks: List<HelpBlock> = emptyList(),
    ) = HelpTopic(
        id = id,
        title = title,
        summary = "",
        keywords = keywords,
        blocks = blocks,
    )

    private fun names(results: List<HelpGuideMatch>) = results.map { it.topic.title }

    @Test
    fun `guide ranking puts exact title before prefix before substring before body`() {
        val topics = listOf(
            topic(HelpTopicId.KEYBOARD, "Shell basics", blocks = listOf(HelpBlock.Paragraph("Use git daily"))),
            topic(HelpTopicId.APPEARANCE, "Using git daily"),
            topic(HelpTopicId.BACKUP_RESTORE, "GitHub"),
            topic(HelpTopicId.SESSIONS_AND_FLOAT, "Git"),
        )

        val results = HelpSearch.search("git", topics, emptyList())

        assertEquals(listOf("Git", "GitHub", "Using git daily", "Shell basics"), names(results.guides))
    }

    @Test
    fun `guide search is case insensitive and matches keywords and blocks`() {
        val topics = listOf(
            topic(
                id = HelpTopicId.TERMINAL_CONTROLS,
                title = "Terminal controls",
                keywords = listOf("Clipboard", "URLs"),
                blocks = listOf(
                    HelpBlock.Heading("Selecting text"),
                    HelpBlock.Paragraph("Copy and paste text."),
                    HelpBlock.Bullets(listOf("Share output", "Scroll back")),
                    HelpBlock.Note("Long press opens the menu"),
                ),
            ),
        )

        for (query in listOf("clipboard", "SELECTING", "COPY", "share", "menu")) {
            assertEquals("query: $query", 1, HelpSearch.search(query, topics, emptyList()).guides.size)
        }
        assertTrue(HelpSearch.search("missing", topics, emptyList()).guides.isEmpty())
    }

    @Test
    fun `guide search matches action labels and summaries`() {
        val topics = listOf(
            topic(
                id = HelpTopicId.TROUBLESHOOTING_STARTUP,
                title = "Troubleshooting startup",
                blocks = listOf(
                    HelpBlock.Action(
                        label = "Copy diagnostics",
                        summary = "Copies local facts to the clipboard",
                        action = HelpAction.CopyDiagnostics,
                    ),
                ),
            ),
        )
        for (query in listOf("diagnostics", "local facts", "clipboard")) {
            assertEquals("query: $query", 1, HelpSearch.search(query, topics, emptyList()).guides.size)
        }
        val match = HelpSearch.search("diagnostics", topics, emptyList()).guides.single()
        assertEquals(HelpSearchMatch.Action("Copy diagnostics"), match.match)
        assertTrue(HelpSearch.search("unrelated", topics, emptyList()).guides.isEmpty())
    }

    @Test
    fun `body matches return matched section code or text context`() {
        val topics = listOf(
            topic(
                id = HelpTopicId.TROUBLESHOOTING_MANPAGES,
                title = "Troubleshooting Help and man pages",
                keywords = listOf("mandoc"),
                blocks = listOf(
                    HelpBlock.Heading("Missing pages and tools"),
                    HelpBlock.Paragraph(
                        "Help scans the local manual directories shown below and reports missing pages locally.",
                    ),
                    HelpBlock.Code("pkg install mandoc"),
                ),
            ),
        )

        assertEquals(
            HelpSearchMatch.Code("pkg install mandoc"),
            HelpSearch.search("mandoc", topics, emptyList()).guides.single().match,
        )
        assertEquals(
            HelpSearchMatch.Section("Missing pages and tools"),
            HelpSearch.search("Missing pages", topics, emptyList()).guides.single().match,
        )
        val paragraphMatch = HelpSearch.search("directories", topics, emptyList()).guides.single().match
        assertTrue(paragraphMatch is HelpSearchMatch.Text)
        assertTrue((paragraphMatch as HelpSearchMatch.Text).snippet.contains("directories"))
        assertEquals(
            HelpSearchMatch.Code("pkg install mandoc"),
            HelpSearch.search("pkg install", topics, emptyList()).guides.single().match,
        )
    }

    @Test
    fun `related topic links alone do not create guide matches`() {
        val topics = listOf(
            topic(
                id = HelpTopicId.APPEARANCE,
                title = "Appearance",
                blocks = listOf(HelpBlock.RelatedTopics(listOf(HelpTopicId.KEYBOARD))),
            ),
            topic(
                id = HelpTopicId.KEYBOARD,
                title = "Keyboard and extra keys",
            ),
        )

        val results = HelpSearch.search("keyboard", topics, emptyList())

        assertEquals(listOf("Keyboard and extra keys"), names(results.guides))
    }

    @Test
    fun `blank query returns no results and equal ranks sort alphabetically`() {
        val topics = listOf(
            topic(HelpTopicId.KEYBOARD, "Beta", blocks = listOf(HelpBlock.Paragraph("common text"))),
            topic(HelpTopicId.APPEARANCE, "Alpha", blocks = listOf(HelpBlock.Paragraph("common text"))),
        )

        val blank = HelpSearch.search("   ", topics, emptyList())
        assertTrue(blank.guides.isEmpty())
        assertTrue(blank.manPages.isEmpty())

        val equal = HelpSearch.search("COMMON", topics, emptyList())
        assertEquals(listOf("Alpha", "Beta"), names(equal.guides))
        assertEquals(
            listOf(
                HelpSearchMatch.Text("common text"),
                HelpSearchMatch.Text("common text"),
            ),
            equal.guides.map { it.match },
        )
    }

    private val pages = listOf(
        ManPageEntry(ManPageKey("git", 3), "/man/man3/git.3", "perl interface"),
        ManPageEntry(ManPageKey("git", 1), "/man/man1/git.1", "distributed version control"),
        ManPageEntry(ManPageKey("git-commit", 1), "/man/man1/git-commit.1", "record changes"),
        ManPageEntry(ManPageKey("helper", 1), "/man/man1/helper.1", "a git companion"),
        ManPageEntry(ManPageKey("alpha", 1), "/man/man1/alpha.1", null),
    )

    @Test
    fun `manpage search ranks name matches before description matches`() {
        val results = HelpSearch.searchManPages("git", null, pages)

        assertEquals(
            listOf(ManPageKey("git", 1), ManPageKey("git", 3), ManPageKey("git-commit", 1), ManPageKey("helper", 1)),
            results.map { it.key },
        )
    }

    @Test
    fun `manpage section filter applies with blank and non-blank queries`() {
        val all = HelpSearch.searchManPages("", null, pages)
        assertEquals(
            listOf(
                ManPageKey("alpha", 1),
                ManPageKey("git", 1),
                ManPageKey("git", 3),
                ManPageKey("git-commit", 1),
                ManPageKey("helper", 1),
            ),
            all.map { it.key },
        )

        assertEquals(
            listOf(ManPageKey("git", 3)),
            HelpSearch.searchManPages("git", 3, pages).map { it.key },
        )
        assertEquals(
            listOf(ManPageKey("git", 1), ManPageKey("git-commit", 1), ManPageKey("helper", 1)),
            HelpSearch.searchManPages("git", 1, pages).map { it.key },
        )
    }

    @Test
    fun `combined search returns matching guides and manpages`() {
        val topics = listOf(
            topic(
                id = HelpTopicId.TERMINAL_CONTROLS,
                title = "Git basics",
                keywords = listOf("git"),
            ),
        )

        val result = HelpSearch.search("git", topics, pages)

        assertEquals("git", result.query)
        assertEquals(listOf("Git basics"), names(result.guides))
        assertEquals(
            listOf(ManPageKey("git", 1), ManPageKey("git", 3), ManPageKey("git-commit", 1), ManPageKey("helper", 1)),
            result.manPages.map { it.key },
        )
    }
}
