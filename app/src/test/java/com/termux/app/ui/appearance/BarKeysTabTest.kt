package com.termux.app.ui.appearance

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.ui.studio.StudioTab
import com.termux.app.ui.studio.StudioTags
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BarKeysTabTest {

    @get:Rule
    val compose = createComposeRule()

    private fun appearanceState(
        components: ComponentCustomization = ComponentCustomization(),
    ): AppearanceState = AppearanceState(
        AppearanceSnapshot(
            terminal = TerminalAppearance(
                colors = ColorSchemes.TERMUX_DEFAULT.colors,
                fontPath = null,
                fontSize = 14,
                cursorStyle = null,
                cursorBlinkRate = null,
                ligatures = true,
            ),
            display = DisplaySettings(
                mode = "solid",
                imagePresent = false,
                dim = 60,
                blur = 0,
                opacity = 100,
                marginEnabled = false,
                linkActionSheet = true,
                interfaceTransparency = 30,
            ),
            chrome = ChromeThemeSettings(),
            layout = LayoutSettings(),
            components = components,
        ),
    )

    private fun setTab(
        state: AppearanceState,
        tab: StudioTab = StudioTab.SESSION_BAR,
        onTabChange: (StudioTab) -> Unit = {},
    ) {
        compose.setContent {
            TermuxShellTheme {
                BarKeysTab(state = state, tab = tab, onTabChange = onTabChange)
            }
        }
    }

    @Test
    fun `bar and keys tab shows sub-tabs, reset and no save or discard bar`() {
        setTab(appearanceState())

        compose.onNodeWithText("Session bar").assertIsDisplayed()
        compose.onNodeWithText("Extra keys").assertIsDisplayed()
        compose.onNodeWithTag(StudioTags.RESET).assertExists()
        compose.onNodeWithText("Save").assertDoesNotExist()
        compose.onNodeWithText("Discard").assertDoesNotExist()
    }

    @Test
    fun `bar and keys preview scrolls with its controls`() {
        setTab(appearanceState())

        compose.onNodeWithTag(StudioTags.PREVIEW)
            .assert(hasAnyAncestor(hasScrollAction()))
    }

    @Test
    fun `sub-tab selection calls onTabChange`() {
        var picked: StudioTab? = null
        setTab(appearanceState(), onTabChange = { picked = it })

        compose.onNodeWithTag(StudioTags.TAB_EXTRA_KEYS).performClick()

        assertEquals(StudioTab.EXTRA_KEYS, picked)
    }

    @Test
    fun `component edits stage into the appearance draft and dirty state`() {
        val state = appearanceState()
        state.studio.update {
            it.copy(sessionBar = it.sessionBar.copy(controls = emptyList()))
        }
        assertTrue(state.isDirty)
        state.discard()
        assertFalse(state.isDirty)
    }

    @Test
    fun `reset session bar requires confirmation and stages defaults`() {
        val saved = ComponentCustomization(
            sessionBar = com.termux.app.domain.customization.component.SessionBarCustomization(
                controls = emptyList(),
            ),
        )
        val state = appearanceState(saved)
        setTab(state)

        compose.onNodeWithTag(StudioTags.RESET).performScrollTo().performClick()
        compose.onNodeWithText("Restore session bar defaults?").assertExists()
        compose.onNodeWithTag(StudioTags.RESET_CANCEL).performClick()
        assertEquals(emptyList<SessionBarControl>(), state.studio.draft.sessionBar.controls)

        compose.onNodeWithTag(StudioTags.RESET).performScrollTo().performClick()
        compose.onNodeWithTag(StudioTags.RESET_CONFIRM).performClick()
        assertNotNull(state.studio.draft.sessionBar.controls)
        assertTrue(state.studio.isDirty)
        assertTrue(state.isDirty)
    }

    @Test
    fun `reset extra keys stages unset pages and tracks cleared pages`() {
        val state = appearanceState()
        setTab(state, tab = StudioTab.EXTRA_KEYS)

        compose.onNodeWithTag(StudioTags.RESET).performScrollTo().performClick()
        compose.onNodeWithText("Restore extra keys defaults?").assertExists()
        compose.onNodeWithTag(StudioTags.RESET_CONFIRM).performClick()

        assertEquals(setOf(1, 2), state.studio.explicitlyClearedExtraKeysPages)
        assertTrue(state.studio.isDirty)
    }

    @Test
    fun `empty extra keys page shows validation issues and blocks materialized apply`() {
        val state = appearanceState(
            ComponentCustomization(
                extraKeys = com.termux.app.domain.customization.component.ExtraKeysCustomization(
                    page1 = com.termux.app.domain.customization.component.ExtraKeysPage(
                        listOf(emptyList()),
                    ),
                ),
            ),
        )
        setTab(state, tab = StudioTab.EXTRA_KEYS)

        compose.onNodeWithText("Fix before saving").performScrollTo().assertExists()
        compose.onNodeWithTag(StudioTags.validationIssue("extraKeys.page1")).assertExists()
        assertTrue(
            validateComponentCustomization(state.studio.materialize(state.layout)).isNotEmpty(),
        )
    }

    @Test
    fun `validation issues show in the tab and block materialized apply`() {
        val invalid = ComponentCustomization(
            sessionBar = com.termux.app.domain.customization.component.SessionBarCustomization(
                controls = listOf(
                    SessionBarControl(
                        id = "custom",
                        action = SessionBarAction.RunCommand("  "),
                        slot = SessionBarSlot.TRAILING,
                    ),
                ),
            ),
        )
        val state = appearanceState(invalid)
        setTab(state)

        compose.onNodeWithText("Fix before saving").performScrollTo().assertExists()
        compose.onNodeWithTag(StudioTags.validationIssue("sessionBar.control.custom")).assertExists()
        assertTrue(
            validateComponentCustomization(state.studio.materialize(state.layout)).isNotEmpty(),
        )
    }
}
