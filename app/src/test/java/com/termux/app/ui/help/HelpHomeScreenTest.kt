package com.termux.app.ui.help

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpSearch
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.domain.help.ManPageKey
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpHomeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val topics = listOf(
        HelpTopic(
            id = HelpTopicId.GETTING_STARTED,
            title = "Getting started",
            summary = "First steps",
            keywords = listOf("install"),
            blocks = emptyList(),
        ),
        HelpTopic(
            id = HelpTopicId.KEYBOARD,
            title = "Keyboard and extra keys",
            summary = "Keys",
            keywords = listOf("git"),
            blocks = emptyList(),
        ),
        HelpTopic(
            id = HelpTopicId.APPEARANCE,
            title = "Appearance",
            summary = "Theme",
            keywords = listOf("colors"),
            blocks = emptyList(),
        ),
    )

    private val pages = listOf(
        ManPageEntry(
            key = ManPageKey("git", 1),
            path = "/man/man1/git.1",
            description = "distributed version control",
        ),
    )

    @Test
    fun `blank query shows guides, manpage entry, scrolls and routes clicks`() {
        var openedTopic: HelpTopicId? = null
        var openedManPages = false
        var back = false
        var section by mutableStateOf(HomeSection.GUIDES)

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = "",
                    searchResults = HelpSearch.search("", topics, pages),
                    installedManPageCount = 3,
                    manPageScanLoading = false,
                    onQueryChange = {},
                    onTopicClick = { openedTopic = it },
                    onPageClick = {},
                    onOpenManPages = { openedManPages = true },
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = { back = true },
                    selectedSection = section,
                    onSectionChange = { section = it },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME).assertExists()
        compose.onNodeWithText("Help").assertExists()
        compose.onNodeWithTag(HelpTags.HOME_SECTIONS_ROW).assertExists()
        compose.onNodeWithTag(HelpTags.HOME_CONTENT).assert(hasScrollAction())
        topics.forEach { topic ->
            compose.onNodeWithText(topic.title).assertExists()
            compose.onNodeWithTag(HelpTags.guideCard(topic.id)).assertExists()
        }
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_ENTRY).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW_WIKI).assertDoesNotExist()

        compose.onNodeWithTag(HelpTags.guideCard(HelpTopicId.KEYBOARD)).performClick()
        assertEquals(HelpTopicId.KEYBOARD, openedTopic)

        compose.onNodeWithTag(HelpTags.HOME_SECTION_MANPAGES).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Installed man pages").assertExists()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_COUNT)
            .assertTextContains("3 installed", substring = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_ENTRY).performClick()
        assertTrue(openedManPages)

        compose.onNodeWithTag(HelpTags.HOME_BACK).performClick()
        assertTrue(back)
    }

    @Test
    fun `search input updates query and nonblank results are grouped and clickable`() {
        var query by mutableStateOf("")
        var openedTopic: HelpTopicId? = null
        var openedPage: ManPageKey? = null

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = query,
                    searchResults = HelpSearch.search(query, topics, pages),
                    installedManPageCount = 1,
                    manPageScanLoading = false,
                    onQueryChange = { query = it },
                    onTopicClick = { openedTopic = it },
                    onPageClick = { openedPage = it.key },
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_SEARCH).performTextInput("git")
        compose.waitForIdle()

        assertEquals("git", query)
        compose.onNodeWithText("Guides (1)").assertExists()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithText("Man pages (1)").assertExists()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithTag(HelpTags.HOME_GUIDES_GROUP).assertExists()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_GROUP).assertExists()
        compose.onNodeWithText("Keyboard and extra keys").assertExists()
        compose.onNodeWithText("git(1)").assertExists()

        compose.onNodeWithTag(HelpTags.guideResult(HelpTopicId.KEYBOARD)).performClick()
        assertEquals(HelpTopicId.KEYBOARD, openedTopic)

        compose.onNodeWithTag(HelpTags.manPageResult(ManPageKey("git", 1))).performClick()
        assertEquals(ManPageKey("git", 1), openedPage)
    }

    @Test
    fun `nonblank search without matches shows a polite no-match message`() {
        var query by mutableStateOf("")

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = query,
                    searchResults = HelpSearch.search(query, topics, pages),
                    installedManPageCount = 1,
                    manPageScanLoading = false,
                    onQueryChange = { query = it },
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_SEARCH).performTextInput("zzzz")
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_NO_RESULTS).assertExists()
            .assertTextContains("No guides or man pages match your search.")
        compose.onNodeWithTag(HelpTags.HOME_GUIDES_GROUP).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_GROUP).assertDoesNotExist()
    }

    @Test
    fun `wiki action is hidden until overflow is tapped and blank screen never launches it`() {
        var wikiCalls = 0

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = "",
                    searchResults = HelpSearch.search("", topics, pages),
                    installedManPageCount = 0,
                    manPageScanLoading = false,
                    onQueryChange = {},
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = { wikiCalls += 1 },
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        assertEquals(0, wikiCalls)
        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW_WIKI).assertDoesNotExist()
        compose.onNodeWithText("Open Termux wiki in browser").assertDoesNotExist()

        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW).performClick()
        compose.waitForIdle()
        assertEquals(0, wikiCalls)
        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW_WIKI).assertExists()
        compose.onNodeWithText("Open Termux wiki in browser").assertExists()

        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW_WIKI).performClick()
        compose.waitForIdle()

        assertEquals(1, wikiCalls)
    }

    @Test
    fun `loading scan shows scanning note and retry appears for an empty finished scan`() {
        var loading by mutableStateOf(true)
        var retryCalls = 0
        var section by mutableStateOf(HomeSection.GUIDES)

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = "",
                    searchResults = HelpSearch.search("", topics, pages),
                    installedManPageCount = 0,
                    manPageScanLoading = loading,
                    onQueryChange = {},
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = { retryCalls += 1 },
                    onBack = {},
                    selectedSection = section,
                    onSectionChange = { section = it },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_SECTION_MANPAGES).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_LOADING).assertExists()
        compose.onNodeWithText("Scanning installed man pages…").assertExists()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_COUNT).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_RETRY).assertDoesNotExist()
        assertFalse(retryCalls != 0)

        loading = false
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_LOADING).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_COUNT)
            .assertTextContains("Install packages to add manual pages", substring = true)
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_RETRY).performScrollTo().performClick()
        assertEquals(1, retryCalls)
    }

    @Test
    fun `failed scan is distinct from an empty index and retries`() {
        var failed by mutableStateOf(true)
        var retries = 0
        var section by mutableStateOf(HomeSection.GUIDES)

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = "",
                    searchResults = HelpSearch.search("", topics, pages),
                    installedManPageCount = 0,
                    manPageScanLoading = false,
                    scanFailed = failed,
                    onQueryChange = {},
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = { retries += 1 },
                    onBack = {},
                    selectedSection = section,
                    onSectionChange = { section = it },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_SECTION_MANPAGES).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_SCAN_FAILED).assertExists()
            .assertTextContains("Could not scan installed man pages.")
        compose.onNodeWithText("0 installed").assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_RETRY).performScrollTo().performClick()
        assertEquals(1, retries)

        failed = false
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_SCAN_FAILED).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_COUNT)
            .assertTextContains("Install packages to add manual pages", substring = true)
    }

    @Test
    fun `search keeps accessible name and clear actions reset the query`() {
        var query by mutableStateOf("")

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = query,
                    searchResults = HelpSearch.search(query, topics, pages),
                    installedManPageCount = 1,
                    manPageScanLoading = false,
                    onQueryChange = { query = it },
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        val labelled = SemanticsMatcher.expectValue(
            SemanticsProperties.ContentDescription,
            listOf("Search guides and man pages"),
        )
        compose.onNodeWithTag(HelpTags.HOME_SEARCH).assert(labelled)

        compose.onNodeWithTag(HelpTags.HOME_SEARCH).performTextInput("zzzz")
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.HOME_SEARCH).assert(labelled)
        compose.onNodeWithText("Search guides and man pages", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(HelpTags.HOME_NO_RESULTS_CLEAR).performClick()
        compose.waitForIdle()
        assertEquals("", query)

        compose.onNodeWithTag(HelpTags.HOME_SEARCH).performTextInput("git")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.waitForIdle()
        assertEquals("", query)
        compose.onNodeWithTag(HelpTags.HOME_SEARCH_CLEAR).assertDoesNotExist()
    }

    @Test
    fun `many manpage matches are capped and linked to the full installed list`() {
        val manyPages = (1..40).map { index ->
            ManPageEntry(
                key = ManPageKey("man%02d".format(index), 1),
                path = "/man/man1/man%02d.1".format(index),
                description = null,
            )
        }
        var openedManPages = false
        var openedQuery: String? = null

        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = "man",
                    searchResults = HelpSearch.search("man", topics, manyPages),
                    installedManPageCount = manyPages.size,
                    manPageScanLoading = false,
                    onQueryChange = {},
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = { openedManPages = true },
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = {},
                    onOpenManPagesFromSearch = { openedQuery = it },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_GROUP).assertExists()
        compose.onNodeWithTag(HelpTags.manPageResult(ManPageKey("man01", 1))).assertExists()
        compose.onNodeWithTag(HelpTags.manPageResult(ManPageKey("man40", 1)))
            .assertDoesNotExist()
        compose.onNodeWithText("Showing first 20 of 40 matches.").assertExists()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_MORE).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("man", openedQuery)
        assertFalse(openedManPages)
    }

    @Test
    fun `blank home section tabs put troubleshooting and man pages one tap from search`() {
        val allTopics = topics + HelpTopic(
            id = HelpTopicId.TROUBLESHOOTING_STARTUP,
            title = "Troubleshooting startup",
            summary = "Startup recovery",
            keywords = listOf("bootstrap"),
            blocks = emptyList(),
        )
        var section by mutableStateOf(HomeSection.GUIDES)
        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = allTopics,
                    query = "",
                    searchResults = HelpSearch.search("", allTopics, pages),
                    installedManPageCount = 1,
                    manPageScanLoading = false,
                    onQueryChange = {},
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = {},
                    selectedSection = section,
                    onSectionChange = { section = it },
                )
            }
        }
        compose.waitForIdle()

        val selectorTop = compose.onNodeWithTag(HelpTags.HOME_SECTIONS_ROW)
            .getUnclippedBoundsInRoot().top
        val contentTop = compose.onNodeWithTag(HelpTags.HOME_CONTENT)
            .getUnclippedBoundsInRoot().top
        assertTrue("section tabs should sit above the scrolling content", selectorTop < contentTop)
        compose.onNodeWithTag(HelpTags.HOME_BLANK_GUIDES_GROUP).assertExists()
        compose.onNodeWithTag(HelpTags.HOME_BLANK_TROUBLESHOOTING_GROUP).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_BLANK_MANPAGES_GROUP).assertDoesNotExist()
        compose.onNode(
            hasText("Guides") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        ).assertExists()

        compose.onNodeWithTag(HelpTags.HOME_SECTION_TROUBLESHOOTING).performClick()
        compose.waitForIdle()
        assertEquals(HomeSection.TROUBLESHOOTING, section)
        compose.onNodeWithTag(HelpTags.HOME_BLANK_TROUBLESHOOTING_GROUP).assertExists()
        compose.onNodeWithTag(HelpTags.HOME_BLANK_GUIDES_GROUP).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_BLANK_MANPAGES_GROUP).assertDoesNotExist()
        compose.onNode(
            hasText("Troubleshooting") and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        ).assertExists()
        compose.onNodeWithTag(HelpTags.guideCard(HelpTopicId.TROUBLESHOOTING_STARTUP)).assertExists()

        compose.onNodeWithTag(HelpTags.HOME_SECTION_MANPAGES).performClick()
        compose.waitForIdle()
        assertEquals(HomeSection.MANPAGES, section)
        compose.onNodeWithTag(HelpTags.HOME_BLANK_MANPAGES_GROUP).assertExists()
        compose.onNodeWithTag(HelpTags.HOME_BLANK_GUIDES_GROUP).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_BLANK_TROUBLESHOOTING_GROUP).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_COUNT)
            .assertTextContains("1 installed", substring = true)
    }

    @Test
    fun `single manpage search result still opens man pages with the query`() {
        var openedQuery: String? = null
        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = topics,
                    query = "git",
                    searchResults = HelpSearch.search("git", topics, pages),
                    installedManPageCount = pages.size,
                    manPageScanLoading = false,
                    onQueryChange = {},
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = {},
                    onOpenManPagesFromSearch = { openedQuery = it },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Showing first 20 of 1 matches.").assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.HOME_MANPAGES_MORE).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("git", openedQuery)
    }

    @Test
    fun `action body search results show match context`() {
        val actionTopics = listOf(
            HelpTopic(
                id = HelpTopicId.TROUBLESHOOTING_STARTUP,
                title = "Troubleshooting startup",
                summary = "Startup recovery",
                keywords = emptyList(),
                blocks = listOf(
                    HelpBlock.Action(
                        label = "Copy diagnostics",
                        summary = "Copies local diagnostics safely.",
                        action = HelpAction.CopyDiagnostics,
                    ),
                ),
            ),
        )
        compose.setContent {
            TermuxShellTheme {
                HelpHomeScreen(
                    topics = actionTopics,
                    query = "diagnostics",
                    searchResults = HelpSearch.search("diagnostics", actionTopics, emptyList()),
                    installedManPageCount = 0,
                    manPageScanLoading = false,
                    onQueryChange = {},
                    onTopicClick = {},
                    onPageClick = {},
                    onOpenManPages = {},
                    onOpenWiki = {},
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.guideResult(HelpTopicId.TROUBLESHOOTING_STARTUP))
            .assertExists()
            .assertTextContains("Action: Copy diagnostics", substring = true)
    }
}
