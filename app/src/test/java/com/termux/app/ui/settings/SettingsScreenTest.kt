package com.termux.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.termux.R
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsEntry
import com.termux.app.domain.settings.SettingsTarget
import com.termux.app.settings.leafSettings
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
class SettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun state(
        plugins: Set<PluginKind> = setOf(PluginKind.API),
        showDonate: Boolean = true,
    ): SettingsState {
        val context = RuntimeEnvironment.getApplication()
        val entries = settingsCatalog(plugins).flatMap { section ->
            section.rows.map {
                SettingsEntry(
                    key = it.key,
                    title = context.getString(it.titleRes),
                    summary = context.getString(it.summaryRes),
                    target = it.target,
                )
            }
        } + leafSettings { context.getString(it) }.filter {
            it.key == "leaf.display.font_size" || it.key == "leaf.display.links"
        }
        return SettingsState(plugins = plugins, showDonate = showDonate, searchEntries = entries)
    }

    private fun screen(
        state: SettingsState,
        onNavigate: (SettingsTarget, String) -> Unit = { _, _ -> },
    ) {
        compose.setContent {
            SettingsScreen(
                state = state,
                sections = settingsCatalog(state.plugins),
                onNavigate = onNavigate,
                onBack = {},
            )
        }
    }

    @Test
    fun `main list renders every section and row`() {
        screen(state())

        listOf(
            "display", "keyboard", "snippets", "termux_float", "advanced", "backup",
            "termux_api", "help", "about", "donate",
        ).forEach { compose.onNodeWithTag(SettingsTags.row(it)).assertExists() }
        listOf("Display & theme", "Input", "System", "Data", "Companion apps", "Help & about")
            .forEach { compose.onNodeWithText(it).assertExists() }
        assertEquals(1, compose.onAllNodesWithText("Appearance").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("About").fetchSemanticsNodes().size)
    }

    @Test
    fun `every visible section keeps its header above its card`() {
        screen(state())

        val headers = listOf(
            "Display & theme",
            "Input",
            "System",
            "Data",
            "Companion apps",
            "Help & about",
        )
        headers.forEachIndexed { index, header ->
            val headerBounds = compose.onNodeWithText(header).getUnclippedBoundsInRoot()
            val groupBounds = compose.onNodeWithTag(SettingsTags.group(index)).getUnclippedBoundsInRoot()
            assertTrue("$header must sit above group $index", headerBounds.bottom <= groupBounds.top)
        }
    }

    @Test
    fun `adjacent companion and about groups keep a header gap`() {
        screen(state())

        val companionBottom = compose.onNodeWithTag(SettingsTags.group(4))
            .getUnclippedBoundsInRoot().bottom
        val aboutHeader = compose.onNodeWithText("Help & about").getUnclippedBoundsInRoot()
        val aboutTop = compose.onNodeWithTag(SettingsTags.group(5))
            .getUnclippedBoundsInRoot().top
        assertTrue("about header must follow companion card", aboutHeader.top >= companionBottom)
        assertTrue("about header must precede about card", aboutHeader.bottom <= aboutTop)
        assertTrue(
            "gap=${aboutHeader.top - companionBottom}",
            aboutHeader.top - companionBottom >= 20.dp,
        )
    }

    @Test
    fun `search stays pinned above the scrolling list`() {
        screen(state())
        val searchBottom = compose.onNodeWithTag(SettingsTags.SEARCH).getUnclippedBoundsInRoot().bottom
        val firstRowTop = compose.onNodeWithTag(SettingsTags.row("display")).getUnclippedBoundsInRoot().top
        assertTrue(searchBottom <= firstRowTop)
        compose.onNodeWithTag(SettingsTags.row("donate")).performScrollTo()
        compose.onNodeWithTag(SettingsTags.SEARCH).assertIsDisplayed()
    }

    @Test
    fun `search finds the moved appearance links control`() {
        screen(state())
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("Ask before opening")

        compose.onNodeWithText("Ask before opening links").assertIsDisplayed()
    }

    @Test
    fun `search finds retained backup and snippets rows`() {
        screen(state())

        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("backup")
        compose.onNodeWithTag(SettingsTags.row("backup")).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextClearance()
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("snippets")
        compose.onNodeWithTag(SettingsTags.row("snippets")).assertIsDisplayed()
    }

    @Test
    fun `typing a query resets the scrolled list to the top`() {
        screen(state())
        compose.onNodeWithTag(SettingsTags.row("donate")).performScrollTo()
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("e")

        compose.onNodeWithTag(SettingsTags.row("display")).assertIsDisplayed()
    }

    @Test
    fun `an absent plugin contributes no row`() {
        screen(state(plugins = emptySet()))

        val api = RuntimeEnvironment.getApplication().getString(R.string.termux_api_preferences_title)
        compose.onNodeWithText(api).assertDoesNotExist()
    }

    @Test
    fun `search narrows to matching rows and blank restores every row`() {
        screen(state())

        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("font")

        compose.onNodeWithTag(SettingsTags.SEARCH_RESULTS_GROUP).assertExists()
        compose.onNodeWithText("Font size").assertIsDisplayed()
        compose.onNodeWithText("Snippets").assertDoesNotExist()

        compose.onNodeWithTag(SettingsTags.SEARCH).performTextClearance()

        compose.onNodeWithText("Snippets").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `an empty section does not render a dangling header`() {
        screen(state(plugins = emptySet()))

        compose.onNodeWithText("Companion apps").assertDoesNotExist()
    }

    @Test
    fun `a search with no matches says so`() {
        screen(state())

        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("zzzzz")

        compose.onNodeWithText("No settings match").assertExists()
    }

    @Test
    fun `the search query survives state restoration`() {
        val restorer = StateRestorationTester(compose)
        val state = state()
        restorer.setContent {
            SettingsScreen(
                state = state,
                sections = settingsCatalog(state.plugins),
                onNavigate = { _, _ -> },
                onBack = {},
            )
        }

        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("font")
        restorer.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Font size").assertExists()
    }

    @Test
    fun `returning from a companion keeps the search query`() {
        var pluginScreen by mutableStateOf<PluginKind?>(null)
        val state = state()
        compose.setContent {
            TermuxShellTheme {
                SettingsScreenHost(
                    state = state,
                    sections = settingsCatalog(state.plugins),
                    pluginScreen = pluginScreen,
                    onNavigate = { target, _ ->
                        if (target is SettingsTarget.Plugin) pluginScreen = target.kind
                    },
                    onBack = {},
                    pluginContent = { kind ->
                        androidx.compose.material3.Text("Plugin ${kind.name}")
                    },
                )
            }
        }

        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("Termux:API")
        compose.onNodeWithTag(SettingsTags.row("termux_api")).performClick()
        compose.onNodeWithText("Plugin API").assertExists()

        compose.runOnUiThread { pluginScreen = null }
        compose.waitForIdle()

        compose.onNodeWithTag(SettingsTags.SEARCH_RESULTS_GROUP).assertExists()
        compose.onNodeWithTag(SettingsTags.row("termux_api")).assertExists()
    }

    @Test
    fun `returning from a companion keeps the scroll position`() {
        var pluginScreen by mutableStateOf<PluginKind?>(null)
        val state = state()
        compose.setContent {
            TermuxShellTheme {
                SettingsScreenHost(
                    state = state,
                    sections = settingsCatalog(state.plugins),
                    pluginScreen = pluginScreen,
                    onNavigate = { target, _ ->
                        if (target is SettingsTarget.Plugin) pluginScreen = target.kind
                    },
                    onBack = {},
                    pluginContent = { kind ->
                        androidx.compose.material3.Text("Plugin ${kind.name}")
                    },
                )
            }
        }

        compose.onNodeWithTag(SettingsTags.row("termux_api")).performScrollTo().performClick()
        compose.onNodeWithText("Plugin API").assertExists()

        compose.runOnUiThread { pluginScreen = null }
        compose.waitForIdle()

        compose.onNodeWithTag(SettingsTags.row("termux_api")).assertIsDisplayed()
    }

    @Test
    fun `clicking a row carries its target`() {
        var navigated: SettingsTarget? = null
        screen(state(), onNavigate = { target, _ -> navigated = target })

        compose.onNodeWithTag(SettingsTags.row("display")).performClick()

        assertEquals(SettingsTarget.Destination(SettingsDestination.APPEARANCE), navigated)
    }

    @Test
    fun `a plugin row carries the plugin target`() {
        var navigated: SettingsTarget? = null
        screen(state(), onNavigate = { target, _ -> navigated = target })

        compose.onNodeWithTag(SettingsTags.row("termux_api")).performScrollTo().performClick()

        assertEquals(SettingsTarget.Plugin(PluginKind.API), navigated)
    }

    @Test
    fun `sections render as tagged groups`() {
        screen(state())

        compose.onNodeWithTag(SettingsTags.group(0)).assertExists()
        compose.onNodeWithTag(SettingsTags.group(1)).assertExists()
    }

    @Test
    fun `grouped rows keep their compact height`() {
        compose.setContent {
            TermuxShellTheme {
                val state = state()
                SettingsScreen(
                    state = state,
                    sections = settingsCatalog(state.plugins),
                    onNavigate = { _, _ -> },
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        val height = compose.onNodeWithTag(SettingsTags.row("display"))
            .getUnclippedBoundsInRoot().let { it.bottom - it.top }
        assertTrue("height=$height", height < 100.dp)
        compose.onNodeWithTag(SettingsTags.row("display")).assertIsDisplayed()
        compose.onNodeWithTag(SettingsTags.row("keyboard")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `donate row is hidden when showDonate is false`() {
        screen(state(showDonate = false))

        compose.onNodeWithText("Donate").assertDoesNotExist()
    }

    @Test
    fun `clear button empties search and restores the grouped list`() {
        screen(state())
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("font")
        compose.onNodeWithTag(SettingsTags.SEARCH_CLEAR).performClick()

        compose.onNodeWithTag(SettingsTags.SEARCH_CLEAR).assertDoesNotExist()
        compose.onNodeWithTag(SettingsTags.SEARCH).assertIsFocused()
        compose.onNodeWithTag(SettingsTags.row("display")).assertExists()
        compose.onNodeWithText("Input").assertExists()
    }

    @Test
    fun `result count and no results hint update`() {
        screen(state())
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("font")
        compose.onNodeWithTag(SettingsTags.SEARCH_RESULT_COUNT)
            .assertIsDisplayed()
            .assertTextEquals("2 results")

        compose.onNodeWithTag(SettingsTags.SEARCH).performTextClearance()
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("zzzzz")
        compose.onNodeWithTag(SettingsTags.SEARCH_RESULT_COUNT).assertTextEquals("0 results")
        compose.onNodeWithText("No settings match").assertExists()
        compose.onNodeWithText("Try a setting, screen or feature name.").assertExists()
    }

    @Test
    fun `whitespace query keeps the grouped list and clear button`() {
        screen(state())
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("   ")

        compose.onNodeWithTag(SettingsTags.SEARCH_CLEAR).assertExists()
        compose.onNodeWithTag(SettingsTags.row("display")).assertExists()
        compose.onNodeWithTag(SettingsTags.SEARCH_RESULT_COUNT).assertDoesNotExist()
    }

    @Test
    fun `live summaries override hub and search rows`() {
        val state = state()
        state.updateSummaries(SettingsSummaries("On-screen keyboard off", "Log level: Debug"))
        screen(state)

        compose.onNodeWithText("On-screen keyboard off").assertExists()
        compose.onNodeWithText("Log level: Debug").assertExists()
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("keyboard")
        compose.onNodeWithText("On-screen keyboard off").assertIsDisplayed()
    }

    @Test
    fun `floating terminal row is a toggle action`() {
        var navigated: SettingsTarget? = null
        screen(state(), onNavigate = { target, _ -> navigated = target })

        compose.onNodeWithTag(SettingsTags.row("termux_float")).performScrollTo()
        compose.onNodeWithTag("settings_row_termux_float_action", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("settings_row_termux_float_chevron", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(SettingsTags.row("termux_float")).performClick()
        assertEquals(SettingsTarget.Destination(SettingsDestination.FLOAT), navigated)
    }

    @Test
    fun `floating terminal keeps its toggle cue in search results`() {
        var navigated: SettingsTarget? = null
        screen(state(), onNavigate = { target, _ -> navigated = target })
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("floating")

        compose.onNodeWithTag("settings_row_termux_float_action", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("settings_row_termux_float_chevron", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(SettingsTags.row("termux_float")).performClick()
        assertEquals(SettingsTarget.Destination(SettingsDestination.FLOAT), navigated)
    }

    @Test
    fun `floating terminal row shows its live state and action`() {
        val state = state()
        state.updateSummaries(
            SettingsSummaries(
                keyboard = null,
                advanced = null,
                floatSummary = "Floating window is open.",
                floatAction = "Hide",
            ),
        )
        screen(state)

        compose.onNodeWithTag(SettingsTags.row("termux_float")).performScrollTo()
        compose.onNodeWithText("Floating window is open.").assertExists()
        compose.onNodeWithTag("settings_row_termux_float_action", useUnmergedTree = true)
            .assertTextEquals("Hide")
    }

    @Test
    fun `search field keeps its label once a query is typed`() {
        screen(state())
        compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("font")

        compose.onNodeWithText("Search settings", useUnmergedTree = true).assertExists()
    }
}
