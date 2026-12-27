package com.termux.app.ui.help

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.domain.help.ManPageKey
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpManPagesScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val pages = listOf(
        ManPageEntry(
            key = ManPageKey("git", 1),
            path = "/man/man1/git.1",
            description = "distributed version control",
        ),
        ManPageEntry(
            key = ManPageKey("git", 3),
            path = "/man/man3/git.3",
            description = null,
        ),
        ManPageEntry(
            key = ManPageKey("ls", 1),
            path = "/man/man1/ls.1",
            description = "list directory contents",
        ),
    )

    @Test
    fun `man pages list shows rows and descriptions, count and routes clicks`() {
        var clicked: ManPageEntry? = null
        var back = false

        compose.setContent {
            TermuxShellTheme {
                HelpManPagesScreen(
                    pages = pages,
                    query = "",
                    section = null,
                    loading = false,
                    scanFailed = false,
                    serviceAvailable = true,
                    onQueryChange = {},
                    onSectionChange = {},
                    onPageClick = { clicked = it },
                    onRetryScan = {},
                    onBack = { back = true },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.MANPAGES).assertExists()
        compose.onNodeWithText("Commands & man pages").assertExists()
        compose.onNodeWithTag(HelpTags.MANPAGES_CONTENT).assert(hasScrollAction())
        compose.onNodeWithTag(HelpTags.MANPAGES_COUNT)
            .assertTextContains("3 installed", substring = true)
        pages.forEach { entry ->
            compose.onNodeWithTag(HelpTags.manPage(entry.key)).assertExists()
        }
        compose.onNodeWithText("git(1)").assertExists()
        compose.onNodeWithText("distributed version control").assertExists()
        compose.onNodeWithText("git(3)").assertExists()
        compose.onNodeWithText("ls(1)").assertExists()
        compose.onNodeWithText("list directory contents").assertExists()

        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("git", 1))).performClick()
        assertEquals(ManPageKey("git", 1), clicked?.key)

        compose.onNodeWithTag(HelpTags.MANPAGES_BACK).performClick()
        assertTrue(back)
    }

    @Test
    fun `section filter and local search update selection and results`() {
        var query by mutableStateOf("")
        var section by mutableStateOf<Int?>(null)

        compose.setContent {
            TermuxShellTheme {
                HelpManPagesScreen(
                    pages = pages,
                    query = query,
                    section = section,
                    loading = false,
                    scanFailed = false,
                    serviceAvailable = true,
                    onQueryChange = { query = it },
                    onSectionChange = { section = it },
                    onPageClick = {},
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.sectionFilter(1)).performClick()
        compose.waitForIdle()
        assertEquals(1, section)
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("git", 1))).assertExists()
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("ls", 1))).assertExists()
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("git", 3))).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.MANPAGES_COUNT)
            .assertTextContains("3 installed", substring = true)

        compose.onNodeWithTag(HelpTags.MANPAGES_SECTION_ALL).performClick()
        compose.waitForIdle()
        assertNull(section)
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("git", 3))).assertExists()

        compose.onNodeWithTag(HelpTags.MANPAGES_SEARCH).performTextInput("list")
        compose.waitForIdle()
        assertEquals("list", query)
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("ls", 1))).assertExists()
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("git", 1))).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("git", 3))).assertDoesNotExist()

        compose.onNodeWithTag(HelpTags.MANPAGES_SEARCH_CLEAR).performClick()
        compose.waitForIdle()
        assertEquals("", query)
        pages.forEach { entry ->
            compose.onNodeWithTag(HelpTags.manPage(entry.key)).assertExists()
        }
    }

    @Test
    fun `empty finished index shows polite empty message without retry`() {
        compose.setContent {
            TermuxShellTheme {
                HelpManPagesScreen(
                    pages = emptyList(),
                    query = "",
                    section = null,
                    loading = false,
                    scanFailed = false,
                    serviceAvailable = true,
                    onQueryChange = {},
                    onSectionChange = {},
                    onPageClick = {},
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.MANPAGES_EMPTY).assertExists()
            .assertTextContains("No local man pages were found.")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithTag(HelpTags.MANPAGES_RETRY).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.MANPAGES_COUNT)
            .assertTextContains("0 installed", substring = true)
    }

    @Test
    fun `loading state, scan failure and retry are announced and actionable`() {
        var loading by mutableStateOf(true)
        var failed by mutableStateOf(false)
        var retries = 0

        compose.setContent {
            TermuxShellTheme {
                HelpManPagesScreen(
                    pages = emptyList(),
                    query = "",
                    section = null,
                    loading = loading,
                    scanFailed = failed,
                    serviceAvailable = true,
                    onQueryChange = {},
                    onSectionChange = {},
                    onPageClick = {},
                    onRetryScan = { retries += 1 },
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.MANPAGES_LOADING).assertExists()
            .assertTextContains("Scanning installed man pages…")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithTag(HelpTags.MANPAGES_EMPTY).assertDoesNotExist()

        loading = false
        failed = true
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.MANPAGES_SCAN_FAILED).assertExists()
            .assertTextContains("Could not scan installed man pages.")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithTag(HelpTags.MANPAGES_EMPTY).assertDoesNotExist()
        compose.onNodeWithTag(HelpTags.MANPAGES_RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `unavailable service keeps names searchable and shows a note`() {
        var clicked: ManPageKey? = null

        compose.setContent {
            TermuxShellTheme {
                HelpManPagesScreen(
                    pages = pages,
                    query = "",
                    section = null,
                    loading = false,
                    scanFailed = false,
                    serviceAvailable = false,
                    onQueryChange = {},
                    onSectionChange = {},
                    onPageClick = { clicked = it.key },
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.MANPAGES_SERVICE_UNAVAILABLE).assertExists()
        compose.onNodeWithTag(HelpTags.manPage(ManPageKey("git", 1))).assertExists().performClick()
        assertEquals(ManPageKey("git", 1), clicked)
    }

    @Test
    fun `filtered out list shows no-match message`() {
        compose.setContent {
            TermuxShellTheme {
                HelpManPagesScreen(
                    pages = pages,
                    query = "zzzz",
                    section = null,
                    loading = false,
                    scanFailed = false,
                    serviceAvailable = true,
                    onQueryChange = {},
                    onSectionChange = {},
                    onPageClick = {},
                    onRetryScan = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.MANPAGES_NO_MATCH).assertExists()
            .assertTextContains("No man pages match this search and section.")
        compose.onNodeWithTag(HelpTags.MANPAGES_EMPTY).assertDoesNotExist()
    }
}
