package com.termux.app.ui.help

import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpCompanion
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
        compose.onNodeWithTag(HelpTags.codeCopy(3))
            .performScrollTo()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Copy echo hello"),
                ),
            )
            .performClick()
        compose.waitForIdle()
        val clipboard = RuntimeEnvironment.getApplication()
            .getSystemService(ClipboardManager::class.java)
        assertEquals("echo hello", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        compose.onNodeWithTag(HelpTags.codeCopy(3))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Copied"),
                ),
            )
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithText("Remember this").assertExists()
        compose.onNodeWithText("Project site").assertExists()
        compose.onNodeWithText("https://example.com/docs").assertDoesNotExist()
        compose.onNodeWithText("example.com/docs").assertExists()
        compose.onNodeWithContentDescription("Opens in browser").assertExists()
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
    fun `topic renders action rows with labels summaries and callbacks`() {
        val actionTopic = HelpTopic(
            id = HelpTopicId.TROUBLESHOOTING_STARTUP,
            title = "Troubleshooting startup",
            summary = "Startup help",
            keywords = emptyList(),
            blocks = listOf(
                HelpBlock.Action(
                    label = "Copy diagnostics",
                    summary = "Local summary only",
                    action = HelpAction.CopyDiagnostics,
                ),
                HelpBlock.Action(
                    label = "Open keyboard settings",
                    summary = "",
                    action = HelpAction.OpenSettings(HelpSettingsTarget.KEYBOARD),
                ),
            ),
        )
        val clicked = mutableListOf<HelpAction>()
        compose.setContent {
            TermuxShellTheme {
                HelpTopicScreen(
                    topic = actionTopic,
                    directEntry = false,
                    companionStatuses = emptyList(),
                    onRelatedTopic = {},
                    onExternalLink = {},
                    onBrowseAllHelp = {},
                    onBack = {},
                    onAction = { clicked += it },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.ACTIONS_GROUP).assertExists()
        compose.onNodeWithText("Next steps").assertExists()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithTag(HelpTags.block(0)).assertExists()
        compose.onNodeWithTag(HelpTags.action(0)).assertExists()
            .assertTextContains("Copy diagnostics", substring = true)
            .assertTextContains("Local summary only", substring = true)
            .performScrollTo().performClick()
        compose.onNodeWithTag(HelpTags.action(1)).performScrollTo().performClick()
        assertEquals(
            listOf(
                HelpAction.CopyDiagnostics,
                HelpAction.OpenSettings(HelpSettingsTarget.KEYBOARD),
            ),
            clicked,
        )
        assertTrue(
            compose.onNodeWithTag(HelpTags.action(0)).getUnclippedBoundsInRoot().height >= 48.dp,
        )
    }

    @Test
    fun `code copy reports failure when the clipboard is unavailable`() {
        val codeTopic = HelpTopic(
            id = HelpTopicId.KEYBOARD,
            title = "Code topic",
            summary = "Code summary",
            keywords = emptyList(),
            blocks = listOf(HelpBlock.Code("pkg update")),
        )
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides NoClipboardContext(RuntimeEnvironment.getApplication()),
            ) {
                TermuxShellTheme {
                    HelpTopicScreen(
                        topic = codeTopic,
                        directEntry = false,
                        companionStatuses = emptyList(),
                        onRelatedTopic = {},
                        onExternalLink = {},
                        onBrowseAllHelp = {},
                        onBack = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.codeCopy(0)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.codeCopy(0))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Could not copy"),
                ),
            )
    }

    @Test
    fun `long topic title stays usable at large font scales`() {
        val longTitle = "Troubleshooting companion apps and service binding problems"
        val longTopic = topic.copy(title = longTitle)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 2f)) {
                TermuxShellTheme {
                    HelpTopicScreen(
                        topic = longTopic,
                        directEntry = false,
                        companionStatuses = emptyList(),
                        onRelatedTopic = {},
                        onExternalLink = {},
                        onBrowseAllHelp = {},
                        onBack = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.TOPIC).assertExists()
        compose.onNodeWithText(longTitle).assertExists()
        val backHeight = compose.onNodeWithTag(HelpTags.TOPIC_BACK)
            .getUnclippedBoundsInRoot().height
        assertTrue("back control height was $backHeight", backHeight >= 48.dp)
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
                        HelpCompanionStatus(HelpCompanion.FLOAT, installed = false),
                        HelpCompanionStatus(HelpCompanion.STYLING, installed = false),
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
        compose.onNodeWithTag(HelpTags.companion(HelpCompanion.FLOAT))
            .assertTextContains("Termux:Float", substring = true)
            .assertTextContains("Built in", substring = true)
        compose.onNodeWithTag(HelpTags.companion(HelpCompanion.STYLING))
            .assertTextContains("Termux:Styling", substring = true)
            .assertTextContains("Replaced by Appearance", substring = true)
        compose.onNodeWithTag(HelpTags.companion(HelpCompanion.WIDGET)).assertDoesNotExist()
    }

    @Test
    fun `troubleshooting companion topic shows local companion statuses`() {
        val topic = HelpTopic(
            id = HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE,
            title = "Troubleshooting companion apps and service",
            summary = "Companion recovery",
            keywords = emptyList(),
            blocks = listOf(
                HelpBlock.Paragraph("Companion details"),
                HelpBlock.RelatedTopics(listOf(HelpTopicId.COMPANION_APPS)),
            ),
        )
        compose.setContent {
            TermuxShellTheme {
                HelpTopicScreen(
                    topic = topic,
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
    }

    @Test
    fun `companion status appears after intro paragraph and before related topics`() {
        val companionTopic = HelpTopic(
            id = HelpTopicId.COMPANION_APPS,
            title = "Companion apps",
            summary = "Local companion status",
            keywords = emptyList(),
            blocks = listOf(
                HelpBlock.Paragraph("Companion details"),
                HelpBlock.Heading("Later section"),
                HelpBlock.Paragraph("More details"),
                HelpBlock.RelatedTopics(listOf(HelpTopicId.APPEARANCE)),
            ),
        )

        compose.setContent {
            TermuxShellTheme {
                HelpTopicScreen(
                    topic = companionTopic,
                    directEntry = false,
                    companionStatuses = listOf(
                        HelpCompanionStatus(HelpCompanion.API, installed = true),
                    ),
                    onRelatedTopic = {},
                    onExternalLink = {},
                    onBrowseAllHelp = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        val statusTop = compose.onNodeWithTag(HelpTags.companion(HelpCompanion.API))
            .getUnclippedBoundsInRoot().top
        val laterHeadingTop = compose.onNodeWithText("Later section")
            .getUnclippedBoundsInRoot().top
        val relatedTop = compose.onNodeWithTag(HelpTags.related(HelpTopicId.APPEARANCE))
            .getUnclippedBoundsInRoot().top
        assertTrue("status should follow its intro paragraph", statusTop < laterHeadingTop)
        assertTrue("status should render before related topics", statusTop < relatedTop)
    }

    @Test
    fun `multi block topic copy buttons name their commands`() {
        val codeTopic = HelpTopic(
            id = HelpTopicId.TROUBLESHOOTING_STARTUP,
            title = "Troubleshooting startup",
            summary = "Startup help",
            keywords = emptyList(),
            blocks = listOf(
                HelpBlock.Code("pkg update\npkg install python"),
                HelpBlock.Code("pkg install python"),
            ),
        )
        compose.setContent {
            TermuxShellTheme {
                HelpTopicScreen(
                    topic = codeTopic,
                    directEntry = false,
                    companionStatuses = emptyList(),
                    onRelatedTopic = {},
                    onExternalLink = {},
                    onBrowseAllHelp = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.codeCopy(0))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Copy pkg update"),
                ),
            )
        compose.onNodeWithTag(HelpTags.codeCopy(1))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Copy pkg install python"),
                ),
            )
    }

    @Test
    fun `full topic title wraps as article heading at large font scales`() {
        val longTitle = "Troubleshooting companion apps and service binding problems"
        val longTopic = topic.copy(title = longTitle)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 2f)) {
                TermuxShellTheme {
                    HelpTopicScreen(
                        topic = longTopic,
                        directEntry = false,
                        companionStatuses = emptyList(),
                        onRelatedTopic = {},
                        onExternalLink = {},
                        onBrowseAllHelp = {},
                        onBack = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.TOPIC_TITLE)
            .assertExists()
            .assertTextContains(longTitle)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    private class NoClipboardContext(base: Context) : ContextWrapper(base) {
        override fun getSystemService(name: String): Any? =
            if (name == Context.CLIPBOARD_SERVICE) null else super.getSystemService(name)
    }
}
