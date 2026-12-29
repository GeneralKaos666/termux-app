package com.termux.app.ui.studio

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.termux.app.domain.customization.ColorMath
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.SessionStatusCustomization
import com.termux.app.domain.customization.component.SessionStatusGlyph
import com.termux.app.domain.sessions.SessionStatus
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.domain.snippets.Snippet
import com.termux.R
import com.termux.app.ui.appearance.BarKeysTab
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionBarEditorTest {

    @get:Rule
    val compose = createComposeRule()

    private val context get() = RuntimeEnvironment.getApplication()

    private fun show(state: StudioState, snippets: List<Snippet> = emptyList()) {
        val appearance = studioAppearanceState(state)
        compose.setContent {
            TermuxShellTheme {
                BarKeysTab(
                    state = appearance,
                    tab = StudioTab.SESSION_BAR,
                    onTabChange = {},
                    snippets = snippets,
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `controls lead the editor before status icons and style`() {
        val state = StudioState(ComponentCustomization())
        show(state)
        compose.waitForIdle()

        val controlsTop = compose.onNodeWithTag(StudioEditorTags.ADD_CONTROL)
            .getUnclippedBoundsInRoot().top
        val statusTop = compose.onNodeWithTag(StudioEditorTags.statusRow(SessionStatus.BUSY))
            .getUnclippedBoundsInRoot().top
        val styleTop = compose.onNodeWithTag(StudioEditorTags.part(SessionBarStylePart.BAR))
            .getUnclippedBoundsInRoot().top
        assertTrue("controls top $controlsTop must precede status top $statusTop", controlsTop < statusTop)
        assertTrue("status top $statusTop must precede style top $styleTop", statusTop < styleTop)
    }

    @Test
    fun `preview is inert and exposes one controls preview description`() {
        val state = StudioState(ComponentCustomization())
        show(state)
        compose.waitForIdle()

        compose.onNodeWithTag(StudioTags.PREVIEW).assertExists()
        compose.onNodeWithContentDescription("Controls preview").assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.action_new_session))
            .assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.action_new_float_session))
            .assertDoesNotExist()
    }

    @Test
    fun `status icon picker updates glyph colour and resets the row`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        compose.onNodeWithTag(StudioEditorTags.statusRow(SessionStatus.BUSY))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, SessionStatusGlyph.TERMINAL))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(SessionStatusGlyph.TERMINAL, state.draft.sessionBar.status.busy.glyph)

        compose.onNodeWithTag(StudioEditorTags.statusColor(SessionStatus.BUSY))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        assertNotNull(state.draft.sessionBar.status.busy.color)

        compose.onNodeWithTag(StudioEditorTags.statusReset(SessionStatus.BUSY))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(SessionStatusCustomization(), state.draft.sessionBar.status)
    }

    @Test
    fun `status icon reset all clears every state`() {
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(
                    status = SessionStatusCustomization(
                        idle = SessionStatusCustomization().idle.copy(
                            glyph = SessionStatusGlyph.PAUSE,
                        ),
                    ),
                ),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.STATUS_RESET_ALL)
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(SessionStatusCustomization(), state.draft.sessionBar.status)
    }

    @Test
    fun `expanded status and style sections survive state restoration`() {
        val state = StudioState(ComponentCustomization())
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            TermuxShellTheme {
                BarKeysTab(
                    state = studioAppearanceState(state),
                    tab = StudioTab.SESSION_BAR,
                    onTabChange = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(StudioEditorTags.statusRow(SessionStatus.BUSY))
            .performScrollTo()
            .performClick()
        compose.onNodeWithTag(StudioEditorTags.part(SessionBarStylePart.BAR))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, null))
            .performScrollTo()
            .assertExists()
        compose.onNodeWithTag(StudioEditorTags.partReset(SessionBarStylePart.BAR))
            .performScrollTo()
            .assertExists()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        compose.onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, null))
            .performScrollTo()
            .assertExists()
        compose.onNodeWithTag(StudioEditorTags.partReset(SessionBarStylePart.BAR))
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `style part override exposes controls and reset clears override`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        compose.onNodeWithTag(StudioEditorTags.part(SessionBarStylePart.BAR))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("48 dp", substring = true).assertExists()
        compose.onNodeWithTag(StudioEditorTags.partColor(SessionBarStylePart.BAR, "fill"))
            .performScrollTo()
            .assertExists()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        assertNotNull(state.draft.sessionBar.style.bar.fill)

        compose.onNodeWithTag(StudioEditorTags.partReset(SessionBarStylePart.BAR))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(PartStyle(), state.draft.sessionBar.style.bar)
    }

    @Test
    fun `cancelling the colour picker leaves the part inherited`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        compose.onNodeWithTag(StudioEditorTags.part(SessionBarStylePart.BAR))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.partColor(SessionBarStylePart.BAR, "fill"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()

        assertNull(state.draft.sessionBar.style.bar.fill)
        assertEquals(PartStyle(), state.draft.sessionBar.style.bar)
    }

    @Test
    fun `adding and reordering a control changes draft leading and trailing order`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        compose.onNodeWithTag(StudioEditorTags.ADD_CONTROL)
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.addOption("collapse"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        val added = state.draft.sessionBar.controls
            .orEmpty()
            .firstOrNull { it.action == SessionBarAction.Collapse && it.id != "builtin.collapse" }
        assertNotNull(added)
        val id = added!!.id
        assertEquals(SessionBarSlot.LEADING, added.slot)
        assertTrue(added.enabled)

        compose.onNodeWithTag(StudioEditorTags.controlUp(id))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(
            listOf(id, "builtin.collapse"),
            state.draft.sessionBar.controls.orEmpty()
                .filter { it.slot == SessionBarSlot.LEADING }
                .map { it.id },
        )

        compose.onNodeWithTag(StudioEditorTags.controlDelete("builtin.float"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertFalse(state.draft.sessionBar.controls.orEmpty().any { it.id == "builtin.float" })

        compose.onNodeWithTag(StudioEditorTags.controlSlot(id))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        val afterSlot = state.draft.sessionBar.controls.orEmpty()
        assertEquals(SessionBarSlot.TRAILING, afterSlot.first { it.id == id }.slot)
        assertEquals(
            listOf("builtin.new-session", "builtin.palette", id),
            afterSlot.filter { it.slot == SessionBarSlot.TRAILING }.map { it.id },
        )
        assertEquals(
            listOf("builtin.collapse"),
            afterSlot.filter { it.slot == SessionBarSlot.LEADING }.map { it.id },
        )
    }

    @Test
    fun `enabling a fourth control in a slot is blocked with a cap flag`() {
        val controls = listOf(
            SessionBarControl("a", SessionBarAction.Collapse, SessionBarSlot.LEADING),
            SessionBarControl("b", SessionBarAction.NewSession, SessionBarSlot.LEADING),
            SessionBarControl("c", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
            SessionBarControl("d", SessionBarAction.OpenPalette, SessionBarSlot.LEADING, enabled = false),
        )
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(controls = controls),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.controlEnable("d"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertFalse(state.draft.sessionBar.controls.orEmpty().first { it.id == "d" }.enabled)
        compose.onNodeWithTag(StudioEditorTags.CAP_MESSAGE)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `enabling another control when six are enabled is blocked with a cap flag`() {
        val controls = listOf(
            SessionBarControl("l1", SessionBarAction.Collapse, SessionBarSlot.LEADING),
            SessionBarControl("l2", SessionBarAction.NewSession, SessionBarSlot.LEADING),
            SessionBarControl("l3", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
            SessionBarControl("t1", SessionBarAction.NewSession, SessionBarSlot.TRAILING),
            SessionBarControl("t2", SessionBarAction.NewFloat, SessionBarSlot.TRAILING),
            SessionBarControl("t3", SessionBarAction.OpenPalette, SessionBarSlot.TRAILING),
            SessionBarControl("extra", SessionBarAction.SendText("hi", false), SessionBarSlot.TRAILING, enabled = false),
        )
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(controls = controls),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.controlEnable("extra"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertFalse(state.draft.sessionBar.controls.orEmpty().first { it.id == "extra" }.enabled)
        compose.onNodeWithTag(StudioEditorTags.CAP_MESSAGE)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `moving an enabled control into a full slot is blocked with a cap flag`() {
        val controls = listOf(
            SessionBarControl("x", SessionBarAction.Collapse, SessionBarSlot.LEADING),
            SessionBarControl("a", SessionBarAction.NewSession, SessionBarSlot.TRAILING),
            SessionBarControl("b", SessionBarAction.NewFloat, SessionBarSlot.TRAILING),
            SessionBarControl("c", SessionBarAction.OpenPalette, SessionBarSlot.TRAILING),
        )
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(controls = controls),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.controlSlot("x"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertEquals(SessionBarSlot.LEADING, state.draft.sessionBar.controls.orEmpty().first { it.id == "x" }.slot)
        assertTrue(state.draft.sessionBar.controls.orEmpty().first { it.id == "x" }.enabled)
        compose.onNodeWithTag(StudioEditorTags.CAP_MESSAGE)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `empty payload blocks save`() {
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(
                    controls = listOf(
                        SessionBarControl(
                            "custom-1",
                            SessionBarAction.RunCommand("ls"),
                            SessionBarSlot.TRAILING,
                        ),
                    ),
                ),
            ),
        )
        show(state)
        assertTrue(validateComponentCustomization(state.draft).isEmpty())

        compose.onNodeWithTag(StudioEditorTags.controlEdit("custom-1"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.PAYLOAD_FIELD)
            .performScrollTo()
            .performTextClearance()
        compose.waitForIdle()

        assertEquals(
            SessionBarAction.RunCommand(""),
            state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }.action,
        )
        compose.onNodeWithTag(StudioEditorTags.controlError("custom-1")).assertExists()
        compose.onNodeWithTag(StudioTags.validationIssue("sessionBar.control.custom-1"))
            .assertExists()
            .assertTextContains(
                context.getString(
                    R.string.studio_validation_location_control,
                    context.getString(R.string.session_bar_action_run_command),
                ) + ": " + context.getString(R.string.studio_validation_empty_payload),
            )
        assertTrue(validateComponentCustomization(state.draft).isNotEmpty())

        compose.onNodeWithTag(StudioEditorTags.PAYLOAD_FIELD)
            .performScrollTo()
            .performTextInput("echo hi")
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.CONTROL_DONE).performClick()
        compose.waitForIdle()
        assertEquals(
            SessionBarAction.RunCommand("echo hi"),
            state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }.action,
        )
        assertTrue(validateComponentCustomization(state.draft).isEmpty())
    }

    @Test
    fun `icon picker filters the compact grid by label`() {
        val custom = SessionBarControl(
            "custom-1",
            SessionBarAction.RunCommand("echo hi"),
            SessionBarSlot.TRAILING,
        )
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(controls = listOf(custom)),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.controlEdit("custom-1"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("studio_editor_icon_search_field").performTextInput("search")
        compose.waitForIdle()

        compose.onNodeWithTag(StudioEditorTags.icon(SessionBarIcon.SEARCH)).assertExists()
        compose.onNodeWithTag(StudioEditorTags.icon(SessionBarIcon.PLUS)).assertDoesNotExist()
        compose.onNodeWithTag(StudioEditorTags.icon(SessionBarIcon.SEARCH)).performClick()
        compose.waitForIdle()
        assertEquals(
            SessionBarIcon.SEARCH,
            state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }.icon,
        )
    }

    @Test
    fun `icon picker cell borders use outline not outlineVariant and stay distinct when selected`() {
        listOf(lightColorScheme(), darkColorScheme()).forEach { scheme ->
            val unselected = pickerCellBorderColor(selected = false, scheme)
            assertEquals(scheme.outline, unselected)
            assertNotEquals(scheme.outlineVariant, unselected)
            val selected = pickerCellBorderColor(selected = true, scheme)
            assertEquals(scheme.primary, selected)
            assertNotEquals(unselected, selected)
        }
    }

    @Test
    fun `icon picker shows the selected icon label and updates when selection changes`() {
        val custom = SessionBarControl(
            "custom-1",
            SessionBarAction.RunCommand("echo hi"),
            SessionBarSlot.TRAILING,
        )
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(controls = listOf(custom)),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.controlEdit("custom-1"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Icon: Default").assertIsDisplayed()

        compose.onNodeWithTag("studio_editor_icon_search_field").performTextInput("search")
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.icon(SessionBarIcon.SEARCH))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Icon: Search").assertIsDisplayed()
        compose.onNodeWithText("Icon: Default").assertDoesNotExist()

        compose.onNodeWithTag("studio_editor_icon_search_field").performTextClearance()
        compose.waitForIdle()
        compose.onNodeWithTag("studio_editor_icon_search_field").performTextInput("play")
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.icon(SessionBarIcon.PLAY))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Icon: Play").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Icon: Search").assertDoesNotExist()
    }

    @Test
    fun `new glyph picker options select and store an icon`() {
        val builtin = SessionBarControl(
            "builtin.collapse",
            SessionBarAction.Collapse,
            SessionBarSlot.LEADING,
        )
        val custom = SessionBarControl(
            "custom-1",
            SessionBarAction.RunCommand("echo hi"),
            SessionBarSlot.TRAILING,
        )
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(controls = listOf(builtin, custom)),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.controlEdit("custom-1"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("studio_editor_icon_search")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        val updated = state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }
        assertEquals("SEARCH", updated.icon?.name)
    }

    @Test
    fun `control edit persists label icon size behavior snippet and style reset`() {
        val builtin = SessionBarControl(
            "builtin.collapse",
            SessionBarAction.Collapse,
            SessionBarSlot.LEADING,
        )
        val custom = SessionBarControl(
            "custom-1",
            SessionBarAction.RunCommand("ls"),
            SessionBarSlot.TRAILING,
        )
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(controls = listOf(builtin, custom)),
            ),
        )
        val snippets = listOf(Snippet("s1", "List files", "ls -la"))
        show(state, snippets)

        compose.onNodeWithTag(StudioEditorTags.controlEdit("custom-1"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(StudioEditorTags.LABEL_FIELD)
            .performScrollTo()
            .performTextInput("Deploy")
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.icon(SessionBarIcon.PLAY))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.styleSlider("control", "size"))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(20f) }
        compose.waitForIdle()

        var updated = state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }
        assertEquals("Deploy", updated.label)
        assertEquals(SessionBarIcon.PLAY, updated.icon)
        assertEquals(20f, updated.style?.size)

        compose.onNodeWithTag(StudioEditorTags.behavior("insert_snippet"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.snippet("s1"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.SUBMIT_TOGGLE)
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        updated = state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }
        assertEquals(SessionBarAction.InsertSnippet("s1", true), updated.action)

        compose.onNodeWithTag(StudioEditorTags.color("control", "fill"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        updated = state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }
        assertNotNull(updated.style?.fill)

        compose.onNodeWithTag(StudioEditorTags.CONTROL_STYLE_RESET)
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        updated = state.draft.sessionBar.controls.orEmpty().first { it.id == "custom-1" }
        assertNull(updated.style)
        assertEquals(SessionBarAction.InsertSnippet("s1", true), updated.action)
        compose.onNodeWithTag(StudioEditorTags.CONTROL_DONE).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(StudioEditorTags.controlEdit("builtin.collapse"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.behavior("send_text")).assertDoesNotExist()
        compose.onNodeWithTag(StudioEditorTags.behavior("run_command")).assertDoesNotExist()
        compose.onNodeWithTag(StudioEditorTags.behavior("insert_snippet")).assertDoesNotExist()
        assertEquals(
            SessionBarAction.Collapse,
            state.draft.sessionBar.controls.orEmpty().first { it.id == "builtin.collapse" }.action,
        )
    }

    @Test
    fun `contrast warning appears for low contrast override and accessible color fixes it`() {
        val black = 0xFF000000.toInt()
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(
                    style = SessionBarStyle(
                        bar = PartStyle(fill = black, content = black),
                    ),
                ),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.part(SessionBarStylePart.BAR))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.contrastWarning(SessionBarStylePart.BAR))
            .performScrollTo()
            .assertExists()
        assertTrue(validateComponentCustomization(state.draft).isEmpty())

        compose.onNodeWithTag(StudioEditorTags.contrastFix(SessionBarStylePart.BAR))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(StudioEditorTags.contrastWarning(SessionBarStylePart.BAR))
            .assertDoesNotExist()
        val fixedContent = state.draft.sessionBar.style.bar.content
        assertNotNull(fixedContent)
        assertTrue(ColorMath.contrastRatio(fixedContent!!, black) >= 4.5)
        assertTrue(validateComponentCustomization(state.draft).isEmpty())
    }

    @Test
    fun `tab text contrast warning uses text threshold and accessible fix`() {
        val black = 0xFF000000.toInt()
        val state = StudioState(
            ComponentCustomization(
                sessionBar = SessionBarCustomization(
                    style = SessionBarStyle(
                        tabActive = PartStyle(fill = black, content = black),
                    ),
                ),
            ),
        )
        show(state)

        compose.onNodeWithTag(StudioEditorTags.part(SessionBarStylePart.TAB_ACTIVE))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.contrastWarning(SessionBarStylePart.TAB_ACTIVE))
            .performScrollTo()
            .assertExists()
        compose.onNodeWithTag(StudioEditorTags.contrastFix(SessionBarStylePart.TAB_ACTIVE))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(StudioEditorTags.contrastWarning(SessionBarStylePart.TAB_ACTIVE))
            .assertDoesNotExist()
        val fixedContent = state.draft.sessionBar.style.tabActive.content
        assertNotNull(fixedContent)
        assertTrue(ColorMath.contrastRatio(fixedContent!!, black) >= 4.5)
    }
}
