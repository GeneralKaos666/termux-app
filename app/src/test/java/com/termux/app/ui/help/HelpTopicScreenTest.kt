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
import androidx.compose.ui.test.performScrollTo
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpCompanion
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpTopicScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val topic = HelpTopic(
        id = HelpTopicId.KEYBOARD,
        title = "Keyboard and extra keys",
        summary = "Keyboard summary",
        keywords = emptyList(),
        blocks = listOf(
            HelpBlock.Heading("First heading"),
            HelpBlock.Paragraph("Body paragraph"),
            HelpBlock.Bullets(listOf("Bullet one", "Bullet two")),
            HelpBlock.Code("echo hello"),
            HelpBlock.Note("Remember this"),
            HelpBlock.RelatedTopics(listOf(HelpTopicId.APPEARANCE, HelpTopicId.TERMINAL_CONTROLS)),
            HelpBlock.ExternalLink("Project site", "https://example.com/docs"),
        ),
    )

    @Test
    fun `topic renders every block, handles links, back and browse all only for direct entries`() {
        var directEntry by mutableStateOf(false)
        var related: HelpTopicId? = null
        val external = ArrayList<String>()
        var browseAll = false
        var back = false

        compose.setContent {
            TermuxShellTheme {
                HelpTopicScreen(
                    topic = topic,
                    directEntry = directEntry,
                    companionStatuses = emptyList(),
                    onRelatedTopic = { related = it },
                    onExternalLink = { external.add(it) },
                    onBrowseAllHelp = { browseAll = true },
                    onBack = { back = true },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.TOPIC).assertExists()
        compose.onNodeWithText("Keyboard and extra keys").assertExists()
        compose.onNodeWithText("Keyboard summary").assertExists()
        compose.onNodeWithTag(HelpTags.TOPIC_CONTENT).assert(hasScrollAction())

        topic.blocks.indices.forEach { index ->
            compose.onNodeWithTag(HelpTags.block(index)).assertExists()
        }
        compose.onNodeWithText("First heading").assertExists()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Body paragraph").assertExists()
        compose.onNodeWithText("Bullet one").assertExists()
        compose.onNodeWithText("Bullet two").assertExists()
        compose.onNodeWithText("echo hello").assertExists()
        compose.onNodeWithText("Remember this").assertExists()
        compose.onNodeWithText("Project site").assertExists()
        compose.onNodeWithText("Appearance").assertExists()
        compose.onNodeWithText("Terminal controls").assertExists()

        compose.onNodeWithTag(HelpTags.TOPIC_BROWSE_ALL).assertDoesNotExist()
        directEntry = true
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.TOPIC_BROWSE_ALL).performScrollTo().performClick()
        assertTrue(browseAll)

        compose.onNodeWithTag(HelpTags.related(HelpTopicId.APPEARANCE)).performScrollTo().performClick()
        assertEquals(HelpTopicId.APPEARANCE, related)
        compose.onNodeWithTag(HelpTags.related(HelpTopicId.TERMINAL_CONTROLS)).performScrollTo().performClick()
        assertEquals(HelpTopicId.TERMINAL_CONTROLS, related)

        assertTrue(external.isEmpty())
        compose.onNodeWithTag(HelpTags.externalLink(6)).performScrollTo().performClick()
        assertEquals(listOf("https://example.com/docs"), external)

        compose.onNodeWithTag(HelpTags.TOPIC_BACK).performClick()
        assertTrue(back)
    }

    @Test
    fun `companion topic renders installed and missing statuses from supplied local state`() {
        val companionTopic = HelpTopic(
            id = HelpTopicId.COMPANION_APPS,
            title = "Companion apps",
            summary = "Local companion status",
            keywords = emptyList(),
            blocks = listOf(HelpBlock.Paragraph("Companion details")),
        )

        compose.setContent {
            TermuxShellTheme {
                HelpTopicScreen(
                    topic = companionTopic,
                    directEntry = false,
                    companionStatuses = listOf(
                        HelpCompanionStatus(HelpCompanion.API, installed = true),
                        HelpCompanionStatus(HelpCompanion.X11, installed = false),
                    ),
                    onRelatedTopic = {},
                    onExternalLink = {},
                    onBrowseAllHelp = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.companion(HelpCompanion.API))
            .assertTextContains("Termux:API", substring = true)
            .assertTextContains("Installed", substring = true)
        compose.onNodeWithTag(HelpTags.companion(HelpCompanion.X11))
            .assertTextContains("Termux:X11", substring = true)
            .assertTextContains("Not installed", substring = true)
        compose.onNodeWithTag(HelpTags.companion(HelpCompanion.WIDGET)).assertDoesNotExist()
    }
}
