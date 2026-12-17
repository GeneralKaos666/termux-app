package com.termux.app.ui.studio

import android.app.Activity
import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.R
import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.data.customization.ComponentStore
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.defaultSessionBarControls
import com.termux.app.domain.customization.component.legacySessionBarControls
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class StudioActivityTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var store: TestComponentStore

    @Before
    fun setUp() {
        store = TestComponentStore()
        CustomizationProvider.componentRepository = ComponentCustomizationRepository(store)
    }

    @Test
    fun `activity opens and renders Studio with requested tab`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = StudioActivity.intent(context, StudioTab.EXTRA_KEYS)
        val activity = Robolectric.buildActivity(StudioActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse("activity should not be finishing after setup", activity.isFinishing)
        assertEquals(StudioTab.EXTRA_KEYS, activity.currentTab)
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        assertNotNull("activity has no content view", content)
        assertTrue("activity rendered no child view", content.childCount >= 1)
        assertTrue(
            "the studio Compose host was not installed",
            content.getChildAt(0) is ComposeView,
        )
    }

    @Test
    fun `save persists repository and finishes`() {
        val context = RuntimeEnvironment.getApplication()
        val activity = Robolectric.buildActivity(
            StudioActivity::class.java,
            StudioActivity.intent(context, StudioTab.SESSION_BAR),
        ).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        activity.studioState.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    style = it.sessionBar.style.copy(bar = PartStyle(fill = 0xFF112233.toInt())),
                ),
            )
        }
        activity.saveDraft()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("a successful save closes the studio", activity.isFinishing)
        assertEquals(Activity.RESULT_OK, shadowOf(activity).resultCode)
        assertNotNull(store.saved)
        assertEquals(0xFF112233.toInt(), store.saved?.sessionBar?.style?.bar?.fill)
        assertNotNull("style-only save must materialize session bar controls", store.saved?.sessionBar?.controls)
        assertEquals(
            legacySessionBarControls(LayoutSettings()),
            store.saved?.sessionBar?.controls,
        )
        assertEquals(activity.studioState.saved, CustomizationProvider.componentRepository?.state?.value)
    }

    @Test
    fun `save with invalid draft stays open and shows error`() {
        val context = RuntimeEnvironment.getApplication()
        val activity = Robolectric.buildActivity(
            StudioActivity::class.java,
            StudioActivity.intent(context, StudioTab.SESSION_BAR),
        ).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        activity.studioState.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    controls = listOf(
                        SessionBarControl(
                            "custom",
                            SessionBarAction.RunCommand(" "),
                            SessionBarSlot.TRAILING,
                        ),
                    ),
                ),
            )
        }
        activity.saveDraft()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse("an invalid draft must keep the studio open", activity.isFinishing)
        assertFalse(
            "an invalid draft must not report a successful result",
            shadowOf(activity).resultCode == Activity.RESULT_OK,
        )
        assertNull("an invalid draft must not be persisted", store.saved)
        assertNotNull("a failed save must report an error", activity.studioState.message)
        assertEquals("custom", activity.studioState.draft.sessionBar.controls?.single()?.id)
    }

    @Test
    fun `rotation retains draft values and selected tab`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = StudioActivity.intent(context, StudioTab.SESSION_BAR)
        val controller = Robolectric.buildActivity(StudioActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        activity.currentTab = StudioTab.EXTRA_KEYS
        activity.studioState.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    style = it.sessionBar.style.copy(bar = PartStyle(fill = 0xFF123456.toInt())),
                ),
                extraKeys = it.extraKeys.copy(
                    style = it.extraKeys.style.copy(
                        keyNormal = PartStyle(fill = 0xFF654321.toInt()),
                    ),
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            )
        }

        val state = Bundle()
        controller.saveInstanceState(state)
        val restoredController = Robolectric.buildActivity(StudioActivity::class.java, intent)
            .setup(state)
        shadowOf(Looper.getMainLooper()).idle()
        val restored = restoredController.get()

        assertEquals(StudioTab.EXTRA_KEYS, restored.currentTab)
        assertEquals(0xFF123456.toInt(), restored.studioState.draft.sessionBar.style.bar.fill)
        assertEquals(0xFF654321.toInt(), restored.studioState.draft.extraKeys.style.keyNormal.fill)
        assertEquals(
            ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
            restored.studioState.draft.extraKeys.page1,
        )
        assertTrue(restored.studioState.isDirty)
    }

    @Test
    fun `rotation preserves invalid draft values without sanitizing them`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = StudioActivity.intent(context, StudioTab.EXTRA_KEYS)
        val controller = Robolectric.buildActivity(StudioActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val invalidDraft = ComponentCustomization(
            sessionBar = SessionBarCustomization(
                controls = listOf(
                    SessionBarControl(
                        id = "blank",
                        action = SessionBarAction.SendText("   ", false),
                        slot = SessionBarSlot.TRAILING,
                        label = "  ",
                    ),
                    SessionBarControl(
                        id = "long",
                        action = SessionBarAction.RunCommand("x".repeat(100)),
                        slot = SessionBarSlot.LEADING,
                        label = "L".repeat(40),
                    ),
                ),
            ),
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(
                    listOf(
                        emptyList(),
                        listOf(
                            ExtraKeySpec(
                                value = "",
                                label = "toolonglabel",
                                popup = ExtraKeySpec(
                                    value = "",
                                    popup = ExtraKeySpec("nested"),
                                ),
                            ),
                        ),
                    ),
                ),
                page2 = ExtraKeysPage(emptyList()),
            ),
        )
        activity.studioState.draft = invalidDraft
        assertEquals(StudioTab.EXTRA_KEYS, activity.currentTab)

        val state = Bundle()
        controller.saveInstanceState(state)
        val restoredController = Robolectric.buildActivity(StudioActivity::class.java, intent)
            .setup(state)
        shadowOf(Looper.getMainLooper()).idle()
        val restored = restoredController.get()

        assertEquals(invalidDraft, restored.studioState.draft)
        assertTrue(restored.studioState.isDirty)
        assertFalse("invalid draft must keep Save disabled", restored.studioState.save(
            ComponentCustomizationRepository(store),
        ))
        assertNull(store.saved)
    }

    @Test
    fun `component reset asks for confirmation before staging defaults`() {
        val saved = ComponentCustomization(
            sessionBar = SessionBarCustomization(controls = emptyList()),
        )
        val state = StudioState(saved)
        state.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    controls = listOf(
                        SessionBarControl("x", SessionBarAction.Collapse, SessionBarSlot.LEADING),
                    ),
                ),
            )
        }
        compose.setContent {
            TermuxShellTheme {
                StudioScreen(
                    state = state,
                    tab = StudioTab.SESSION_BAR,
                    onTabChange = {},
                    onSave = {},
                    onDiscard = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(StudioTags.RESET).performClick()
        compose.onNodeWithTag(StudioTags.RESET_CANCEL).performClick()
        compose.waitForIdle()
        assertEquals(listOf("x"), state.draft.sessionBar.controls?.map { it.id })

        compose.onNodeWithTag(StudioTags.RESET).performClick()
        compose.onNodeWithTag(StudioTags.RESET_CONFIRM).performClick()
        compose.waitForIdle()
        assertEquals(defaultSessionBarControls(), state.draft.sessionBar.controls)
    }

    @Test
    fun `invalid draft renders its validation path`() {
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    controls = listOf(
                        SessionBarControl(
                            "custom",
                            SessionBarAction.SendText(" ", false),
                            SessionBarSlot.TRAILING,
                        ),
                    ),
                ),
            )
        }
        compose.setContent {
            TermuxShellTheme {
                StudioScreen(
                    state = state,
                    tab = StudioTab.SESSION_BAR,
                    onTabChange = {},
                    onSave = {},
                    onDiscard = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()
        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithTag(StudioTags.validationIssue("sessionBar.control.custom"))
            .assertExists()
            .assertTextContains(
                context.getString(
                    R.string.studio_validation_location_control,
                    context.getString(R.string.session_bar_action_send_text),
                ),
                substring = true,
            )
        compose.onNodeWithText("sessionBar.control.custom", substring = true)
            .assertDoesNotExist()
    }

    @Test
    fun `snackbar renders above save row and tabs switch tabs`() {
        val state = StudioState(ComponentCustomization())
        state.reportMessage("Could not save changes. Try again.")
        var selected: StudioTab? = null
        compose.setContent {
            TermuxShellTheme {
                StudioScreen(
                    state = state,
                    tab = StudioTab.SESSION_BAR,
                    onTabChange = { selected = it },
                    onSave = {},
                    onDiscard = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(StudioTags.TAB_EXTRA_KEYS).performClick()
        compose.waitForIdle()
        assertEquals(StudioTab.EXTRA_KEYS, selected)

        compose.onNodeWithText("Could not save changes. Try again.").assertExists()
        val snackbar = compose.onNodeWithText("Could not save changes. Try again.")
            .getUnclippedBoundsInRoot()
        val save = compose.onNodeWithTag(StudioTags.SAVE).getUnclippedBoundsInRoot()
        val discard = compose.onNodeWithTag(StudioTags.DISCARD).getUnclippedBoundsInRoot()
        assertTrue(
            "snackbar bottom $snackbar must stay above save/discard $save / $discard",
            snackbar.bottom <= save.top && snackbar.bottom <= discard.top,
        )
    }

    @Test
    fun `extra keys reset asks for confirmation and stages empty pages`() {
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
            ),
        )
        val state = StudioState(saved)
        compose.setContent {
            TermuxShellTheme {
                StudioScreen(
                    state = state,
                    tab = StudioTab.EXTRA_KEYS,
                    onTabChange = {},
                    onSave = {},
                    onDiscard = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(StudioTags.RESET).performClick()
        compose.onNodeWithTag(StudioTags.RESET_CANCEL).performClick()
        compose.waitForIdle()
        assertEquals(saved.extraKeys.page1, state.draft.extraKeys.page1)

        compose.onNodeWithTag(StudioTags.RESET).performClick()
        compose.onNodeWithTag(StudioTags.RESET_CONFIRM).performClick()
        compose.waitForIdle()
        assertNull(state.draft.extraKeys.page1)
    }

    @Test
    fun `discard with dirty draft asks for confirmation`() {
        val saved = ComponentCustomization()
        val state = StudioState(saved)
        state.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    controls = listOf(
                        SessionBarControl("x", SessionBarAction.Collapse, SessionBarSlot.LEADING),
                    ),
                ),
            )
        }
        var discarded = false
        compose.setContent {
            TermuxShellTheme {
                StudioScreen(
                    state = state,
                    tab = StudioTab.SESSION_BAR,
                    onTabChange = {},
                    onSave = {},
                    onDiscard = { discarded = true },
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(StudioTags.DISCARD).performClick()
        compose.onNodeWithTag(StudioTags.DISCARD_CANCEL).performClick()
        compose.waitForIdle()
        assertFalse(discarded)
        assertEquals(listOf("x"), state.draft.sessionBar.controls?.map { it.id })

        compose.onNodeWithTag(StudioTags.DISCARD).performClick()
        compose.onNodeWithTag(StudioTags.DISCARD_CONFIRM).performClick()
        compose.waitForIdle()
        assertTrue(discarded)
        assertEquals(saved, state.draft)
    }
}

private class TestComponentStore : ComponentStore {
    var saved: ComponentCustomization? = null
    var saveOk: Boolean = true

    override fun load(): ComponentCustomization = ComponentCustomization()

    override fun save(customization: ComponentCustomization): Boolean {
        if (!saveOk) return false
        saved = customization
        return true
    }
}
