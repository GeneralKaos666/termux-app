package com.termux.app.ui.studio

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.termux.R
import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.data.customization.ComponentStore
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.data.keys.extraKeysSourceFor
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.extraKeysPageCount
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysGlyphSet
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.keys.ExtraKeysLayoutSource
import com.termux.app.domain.keys.ExtraKeysPage2Presets
import com.termux.app.domain.keys.KeySetPresets
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.appearance.BarKeysTab
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ExtraKeysEditorTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val defaultSnapshot = ExtraKeysSourceSnapshot(
        propertyPage1Present = false,
        propertyPage2Present = false,
        presetPage1Selected = false,
        presetPage2Selected = false,
    )

    private fun show(
        state: StudioState,
        snapshot: ExtraKeysSourceSnapshot = defaultSnapshot,
        layout: LayoutSettings = LayoutSettings(),
        onSave: () -> Unit = {},
        onDiscard: () -> Unit = {},
    ) {
        compose.setContent {
            TermuxShellTheme {
                CompositionLocalProvider(
                    LocalAppCustomization provides AppCustomization(layout = layout),
                ) {
                    BarKeysTab(
                        state = studioAppearanceState(state, layout),
                        tab = StudioTab.EXTRA_KEYS,
                        onTabChange = {},
                        sourceSnapshot = snapshot,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun clickTag(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun clickDialogTag(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    @Test
    fun `glyph set picker selects app override and returns to property`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        clickTag(ExtraKeysEditorTags.glyphSet(ExtraKeysGlyphSet.SYMBOLS))
        assertEquals(ExtraKeysGlyphSet.SYMBOLS, state.draft.extraKeys.glyphSet)
        assertTrue(state.isDirty)

        clickTag(ExtraKeysEditorTags.glyphSet(null))
        assertNull(state.draft.extraKeys.glyphSet)
    }

    @Test
    fun `source helper resolves all four sources per page`() {
        val empty = ExtraKeysCustomization()
        val property = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = true,
            presetPage1Selected = false,
            presetPage2Selected = false,
        )
        val preset = ExtraKeysSourceSnapshot(
            propertyPage1Present = false,
            propertyPage2Present = false,
            presetPage1Selected = true,
            presetPage2Selected = true,
        )
        val app = ExtraKeysCustomization(
            page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
            page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("B")))),
        )

        assertEquals(
            ExtraKeysLayoutSource.APP_LAYOUT,
            extraKeysSourceFor(app, 1, property),
        )
        assertEquals(
            ExtraKeysLayoutSource.APP_LAYOUT,
            extraKeysSourceFor(app, 2, property),
        )
        assertEquals(
            ExtraKeysLayoutSource.PRESET,
            extraKeysSourceFor(empty, 1, preset),
        )
        assertEquals(
            ExtraKeysLayoutSource.PRESET,
            extraKeysSourceFor(empty, 2, preset),
        )
        assertEquals(
            ExtraKeysLayoutSource.PROPERTY,
            extraKeysSourceFor(empty, 1, property),
        )
        assertEquals(
            ExtraKeysLayoutSource.PROPERTY,
            extraKeysSourceFor(empty, 2, property),
        )
        assertEquals(
            ExtraKeysLayoutSource.DEFAULT,
            extraKeysSourceFor(empty, 1, defaultSnapshot),
        )
        assertEquals(
            ExtraKeysLayoutSource.DEFAULT,
            extraKeysSourceFor(empty, 2, defaultSnapshot),
        )
        assertEquals(
            ExtraKeysLayoutSource.PRESET,
            extraKeysSourceFor(
                ExtraKeysCustomization(page1 = app.page1),
                2,
                property.copy(presetPage2Selected = true, propertyPage2Present = false),
            ),
        )
    }

    @Test
    fun `source banner reports property override and app layout precedence`() {
        val propertySnapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
            propertyPage1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("PROP")))),
        )
        val propertyState = StudioState(ComponentCustomization())
        show(propertyState, propertySnapshot)
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_TEXT)
            .assertTextContains(
                context.getString(
                    R.string.studio_extra_keys_source_label,
                    context.getString(R.string.studio_extra_keys_source_property),
                ),
            )
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_NOTE)
            .assertExists()
            .assertTextContains(context.getString(R.string.studio_extra_keys_property_note))
        compose.onNodeWithTag(ExtraKeysEditorTags.USE_SOURCE).assertDoesNotExist()
    }

    @Test
    fun `invalid property layout shows warning and falls back to preset in editor`() {
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = true,
            presetPage2Selected = false,
            presetPage1Id = KeySetPresets.PRESET_VIM,
            propertyPage1Error = true,
        )
        val state = StudioState(ComponentCustomization())
        show(state, snapshot)
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_NOTE)
            .assertExists()
            .assertTextContains(
                context.getString(R.string.studio_extra_keys_property_invalid_note),
            )
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 6))
            .assertTextContains("END")
        assertFalse(state.isDirty)
        assertNull(state.draft.extraKeys.page1)
    }

    @Test
    fun `valid property layout is shown in editor and editing it creates an app override`() {
        val store = RecordingStore()
        val repo = ComponentCustomizationRepository(store)
        val propertyPage = ExtraKeysPage(
            listOf(
                listOf(
                    ExtraKeySpec("HOME RIGHT", label = "End", isMacro = true),
                    ExtraKeySpec("PKEY"),
                ),
            ),
        )
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
            propertyPage1 = propertyPage,
        )
        val state = StudioState(ComponentCustomization())
        show(state, snapshot)

        assertFalse(state.isDirty)
        assertNull(state.draft.extraKeys.page1)
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 0)).assertTextContains("End")
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 1)).assertTextContains("PKEY")

        clickTag(ExtraKeysEditorTags.key(0, 1))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("EDITED")
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)

        val page = state.draft.extraKeys.page1
        assertNotNull(page)
        assertEquals(
            ExtraKeySpec("HOME RIGHT", label = "End", isMacro = true),
            page!!.rows[0][0],
        )
        assertEquals("EDITED", page.rows[0][1].value)
        assertTrue(state.isDirty)
        assertTrue(state.commitForTest(repo, sourceSnapshot = snapshot))
        assertEquals(page, store.saved?.extraKeys?.page1)
    }

    @Test
    fun `reset extra keys shows imported property layout and save keeps runtime property`() {
        val store = RecordingStore()
        val repo = ComponentCustomizationRepository(store)
        val propertyPage = ExtraKeysPage(listOf(listOf(ExtraKeySpec("PROP"))))
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
            propertyPage1 = propertyPage,
        )
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("APP")))),
                ),
            ),
        )
        show(state, snapshot)
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 0)).assertTextContains("APP")

        clickTag(StudioTags.RESET)
        clickDialogTag(StudioTags.RESET_CONFIRM)

        assertNull(state.draft.extraKeys.page1)
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 0)).assertTextContains("PROP")
        assertTrue(state.commitForTest(repo, sourceSnapshot = snapshot))
        assertNull(store.saved?.extraKeys?.page1)
    }

    @Test
    fun `use property instead shows valid property layout after clear`() {
        val store = RecordingStore()
        val repo = ComponentCustomizationRepository(store)
        val propertyPage = ExtraKeysPage(listOf(listOf(ExtraKeySpec("PROP"))))
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
            propertyPage1 = propertyPage,
        )
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state, snapshot)
        clickTag(ExtraKeysEditorTags.USE_SOURCE)
        clickDialogTag(ExtraKeysEditorTags.USE_SOURCE_CONFIRM)

        assertNull(state.draft.extraKeys.page1)
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 0)).assertTextContains("PROP")
        assertTrue(state.commitForTest(repo, sourceSnapshot = snapshot))
        assertNull(store.saved?.extraKeys?.page1)
    }

    @Test
    fun `app layout banner reports precedence over property`() {
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
        )
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state, snapshot)
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_TEXT)
            .assertTextContains(
                context.getString(
                    R.string.studio_extra_keys_source_label,
                    context.getString(R.string.studio_extra_keys_source_app),
                ),
            )
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_NOTE)
            .assertTextContains(context.getString(R.string.studio_extra_keys_property_precedence_note))
    }

    @Test
    fun `app layout banner reports precedence over selected preset`() {
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = false,
            propertyPage2Present = false,
            presetPage1Selected = true,
            presetPage2Selected = false,
            presetPage1Id = KeySetPresets.PRESET_VIM,
        )
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state, snapshot)
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_NOTE)
            .assertTextContains(context.getString(R.string.studio_extra_keys_preset_precedence_note))
    }

    @Test
    fun `app layout banner notes both property and preset precedence`() {
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = true,
            presetPage2Selected = false,
            presetPage1Id = KeySetPresets.PRESET_VIM,
        )
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state, snapshot)
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_NOTE)
            .assertTextContains(context.getString(R.string.studio_extra_keys_precedence_note))
    }

    @Test
    fun `seeded preset is not written to draft until first edit`() {
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = false,
            propertyPage2Present = false,
            presetPage1Selected = true,
            presetPage2Selected = false,
            presetPage1Id = KeySetPresets.PRESET_VIM,
        )
        val state = StudioState(ComponentCustomization())
        show(state, snapshot)

        assertFalse(state.isDirty)
        assertNull(state.draft.extraKeys.page1)
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 0)).assertExists()

        clickTag(ExtraKeysEditorTags.ADD_ROW)
        assertTrue(state.isDirty)
        val page1 = state.draft.extraKeys.page1
        assertNotNull(page1)
        // Vim preset has two rows; the added empty row is the third.
        assertEquals(3, page1!!.rows.size)
        assertEquals(ExtraKeySpec(":", popup = ExtraKeySpec("!")), page1.rows[0][2])
        assertEquals(ExtraKeysPage2Presets.ALL.first().rows.size, seedExtraKeysPage(null, 2).rows.size)
    }

    @Test
    fun `add edit reorder key and rows update draft`() {
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(
                    listOf(listOf(ExtraKeySpec("A"), ExtraKeySpec("B"))),
                ),
            ),
        )
        val state = StudioState(saved)
        show(state)

        clickTag(ExtraKeysEditorTags.key(0, 0))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("ESC")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_LABEL)
            .performTextInput("Esc")
        clickTag(ExtraKeysEditorTags.KEY_POPUP_TOGGLE)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE)
            .performTextInput("!")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_LABEL)
            .performTextInput("Bang")
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)

        assertEquals(
            ExtraKeySpec("ESC", "Esc", ExtraKeySpec("!", "Bang")),
            state.draft.extraKeys.page1!!.rows[0][0],
        )

        // B was at index 1; move it left of the edited ESC key.
        clickTag(ExtraKeysEditorTags.key(0, 1))
        clickDialogTag(ExtraKeysEditorTags.KEY_MOVE_LEFT)
        assertEquals(
            listOf("B", "ESC"),
            state.draft.extraKeys.page1!!.rows[0].map { it.value },
        )

        // Delete B (now index 0).
        clickTag(ExtraKeysEditorTags.key(0, 0))
        clickDialogTag(ExtraKeysEditorTags.KEY_DELETE)
        assertEquals(listOf("ESC"), state.draft.extraKeys.page1!!.rows[0].map { it.value })

        // Add a row and a key, then move the row up.
        clickTag(ExtraKeysEditorTags.ADD_ROW)
        assertEquals(2, state.draft.extraKeys.page1!!.rows.size)
        assertTrue(state.draft.extraKeys.page1!!.rows[1].isEmpty())
        clickTag(ExtraKeysEditorTags.addKey(1))
        clickTag(ExtraKeysEditorTags.key(1, 0))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE)
            .performTextInput("X")
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)
        assertEquals(
            ExtraKeySpec("X"),
            state.draft.extraKeys.page1!!.rows[1][0],
        )

        clickTag(ExtraKeysEditorTags.rowUp(1))
        assertEquals(
            listOf(ExtraKeySpec("X"), ExtraKeySpec("ESC", "Esc", ExtraKeySpec("!", "Bang"))),
            state.draft.extraKeys.page1!!.rows.map { it.single() },
        )
        clickTag(ExtraKeysEditorTags.rowDelete(0))
        assertEquals(
            listOf(ExtraKeySpec("ESC", "Esc", ExtraKeySpec("!", "Bang"))),
            state.draft.extraKeys.page1!!.rows.map { it.single() },
        )
        val previewJson = extraKeysPreviewPageJson(state.draft.extraKeys, ExtraKeysState.PAGE_KEYS)
        assertEquals(1, extraKeysJsonRowCount(previewJson))
        assertTrue(previewJson.contains("ESC"))
        assertEquals(
            2,
            extraKeysJsonRowCount(
                extraKeysPreviewPageJson(state.draft.extraKeys, ExtraKeysState.PAGE_KEYS_2),
            ),
        )
    }

    @Test
    fun `row and key limits disable add actions`() {
        val threeRows = List(3) { r ->
            List(7) { c -> ExtraKeySpec("K$r$c") }
        }
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(page1 = ExtraKeysPage(threeRows)),
            ),
        )
        show(state)

        clickTag(ExtraKeysEditorTags.ADD_ROW)
        compose.onNodeWithTag(ExtraKeysEditorTags.ADD_ROW).assertIsNotEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.ROW_LIMIT).assertExists()

        clickTag(ExtraKeysEditorTags.addKey(0))
        compose.onNodeWithTag(ExtraKeysEditorTags.addKey(0)).assertIsNotEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_LIMIT).assertExists()
        assertEquals(8, state.draft.extraKeys.page1!!.rows[0].size)
        assertEquals(4, state.draft.extraKeys.page1!!.rows.size)
    }

    @Test
    fun `empty row blocks save with inline message`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state)
        assertTrue(validateComponentCustomization(state.draft).isEmpty())

        clickTag(ExtraKeysEditorTags.key(0, 0))
        clickDialogTag(ExtraKeysEditorTags.KEY_DELETE)

        assertTrue(state.draft.extraKeys.page1!!.rows[0].isEmpty())
        assertTrue(validateComponentCustomization(state.draft).isNotEmpty())
        compose.onNodeWithTag(ExtraKeysEditorTags.error("extraKeys.page1"))
            .assertExists()
            .assertTextContains(context.getString(R.string.studio_validation_empty_row))
        compose.onNodeWithTag(StudioTags.validationIssue("extraKeys.page1"))
            .assertExists()
            .assertTextContains(
                context.getString(R.string.studio_validation_location_extra_keys_page, 1) +
                    ": " +
                    context.getString(R.string.studio_validation_empty_row),
            )
        compose.onNodeWithText("extraKeys.page1", substring = true).assertDoesNotExist()
    }

    @Test
    fun `empty page blocks save with localized page error`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(page1 = ExtraKeysPage(emptyList())),
            ),
        )
        show(state)
        assertTrue(validateComponentCustomization(state.draft).isNotEmpty())
        compose.onNodeWithTag(StudioTags.validationIssue("extraKeys.page1"))
            .assertExists()
            .assertTextContains(
                context.getString(R.string.studio_validation_location_extra_keys_page, 1) +
                    ": " +
                    context.getString(R.string.studio_validation_empty_page),
            )
        assertEquals(
            0,
            extraKeysJsonRowCount(
                extraKeysPreviewPageJson(state.draft.extraKeys, ExtraKeysState.PAGE_KEYS),
            ),
        )
    }

    @Test
    fun `key dialog caps value and label lengths`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state)
        clickTag(ExtraKeysEditorTags.key(0, 0))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("v".repeat(70))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_LABEL).performTextInput("l".repeat(12))
        clickTag(ExtraKeysEditorTags.KEY_POPUP_TOGGLE)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE).performTextInput("p".repeat(70))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_LABEL)
            .performTextInput("q".repeat(12))
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)

        val key = state.draft.extraKeys.page1!!.rows[0][0]
        assertEquals("v".repeat(64), key.value)
        assertEquals("l".repeat(8), key.label)
        assertEquals("p".repeat(64), key.popup?.value)
        assertEquals("q".repeat(8), key.popup?.label)
    }

    @Test
    fun `key dialog trims values and blank labels become null`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state)
        clickTag(ExtraKeysEditorTags.key(0, 0))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("  ESC  ")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_LABEL).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_LABEL).performTextInput("   ")
        clickTag(ExtraKeysEditorTags.KEY_POPUP_TOGGLE)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE)
            .performTextInput("  !  ")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_LABEL)
            .performTextInput("   ")
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)

        assertEquals(
            ExtraKeySpec("ESC", null, ExtraKeySpec("!", null)),
            state.draft.extraKeys.page1!!.rows[0][0],
        )
    }

    @Test
    fun `key dialog requires a popup value when popup is enabled`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state)
        clickTag(ExtraKeysEditorTags.key(0, 0))
        clickTag(ExtraKeysEditorTags.KEY_POPUP_TOGGLE)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_ERROR).assertExists()

        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE).performTextInput("   ")
        compose.waitForIdle()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_ERROR).assertExists()

        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE).performTextInput("!")
        compose.waitForIdle()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_SAVE).assertIsEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_ERROR).assertDoesNotExist()
    }

    @Test
    fun `macro dialog edits key and popup macros and preserves macro flag`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state)
        clickTag(ExtraKeysEditorTags.key(0, 0))
        clickDialogTag(ExtraKeysEditorTags.KEY_MODE_MACRO)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("HOME RIGHT")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_LABEL).performTextInput("End")
        clickTag(ExtraKeysEditorTags.KEY_POPUP_TOGGLE)
        clickDialogTag(ExtraKeysEditorTags.KEY_POPUP_MODE_MACRO)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE)
            .performTextInput("CTRL d")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_LABEL)
            .performTextInput("Exit")
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)

        assertEquals(
            ExtraKeySpec(
                "HOME RIGHT",
                label = "End",
                popup = ExtraKeySpec("CTRL d", label = "Exit", isMacro = true),
                isMacro = true,
            ),
            state.draft.extraKeys.page1!!.rows[0][0],
        )
    }

    @Test
    fun `macro dialog requires non-empty key and popup sequences`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            ),
        )
        show(state)
        clickTag(ExtraKeysEditorTags.key(0, 0))
        clickDialogTag(ExtraKeysEditorTags.KEY_MODE_MACRO)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.waitForIdle()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE_ERROR)
            .assertExists()
            .assertTextContains(context.getString(R.string.studio_extra_keys_macro_value_error))

        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("HOME RIGHT")
        compose.waitForIdle()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_SAVE).assertIsEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE_ERROR).assertDoesNotExist()

        clickTag(ExtraKeysEditorTags.KEY_POPUP_TOGGLE)
        clickDialogTag(ExtraKeysEditorTags.KEY_POPUP_MODE_MACRO)
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE).performTextInput("   ")
        compose.waitForIdle()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_ERROR)
            .assertExists()
            .assertTextContains(
                context.getString(R.string.studio_extra_keys_popup_macro_value_error),
            )
    }

    @Test
    fun `imported macro opens in macro mode with label and popup intact`() {
        val macro = ExtraKeySpec(
            "HOME RIGHT",
            label = "End",
            popup = ExtraKeySpec("CTRL d", label = "Exit", isMacro = true),
            isMacro = true,
        )
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(macro))),
                ),
            ),
        )
        show(state)
        clickTag(ExtraKeysEditorTags.key(0, 0))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_MODE_MACRO).assertIsSelected()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).assertTextContains("HOME RIGHT")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_LABEL).assertTextContains("End")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_MODE_MACRO).assertIsSelected()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_VALUE)
            .assertTextContains("CTRL d")
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_POPUP_LABEL).assertTextContains("Exit")
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)

        assertEquals(macro, state.draft.extraKeys.page1!!.rows[0][0])
    }

    @Test
    fun `row reorder content descriptions use normalized copy`() {
        val state = StudioState(
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(
                        listOf(
                            listOf(ExtraKeySpec("A")),
                            listOf(ExtraKeySpec("B")),
                        ),
                    ),
                ),
            ),
        )
        show(state)
        compose.onNodeWithTag(ExtraKeysEditorTags.rowUp(1))
            .assertContentDescriptionContains(
                context.getString(R.string.studio_extra_keys_row_up, 2),
            )
        compose.onNodeWithTag(ExtraKeysEditorTags.rowDown(0))
            .assertContentDescriptionContains(
                context.getString(R.string.studio_extra_keys_row_down, 1),
            )
    }

    @Test
    fun `expanded extra keys style part survives state restoration`() {
        val state = StudioState(ComponentCustomization())
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            TermuxShellTheme {
                BarKeysTab(
                    state = studioAppearanceState(state),
                    tab = StudioTab.EXTRA_KEYS,
                    onTabChange = {},
                )
            }
        }
        compose.waitForIdle()
        clickTag(ExtraKeysEditorTags.stylePart(ExtraKeysStylePart.KEY_NORMAL))
        compose.onNodeWithTag(ExtraKeysEditorTags.stylePartReset(ExtraKeysStylePart.KEY_NORMAL))
            .assertExists()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithTag(ExtraKeysEditorTags.stylePartReset(ExtraKeysStylePart.KEY_NORMAL))
            .assertExists()
    }

    @Test
    fun `open key editor draft survives state restoration`() {
        val state = StudioState(ComponentCustomization())
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            TermuxShellTheme {
                BarKeysTab(
                    state = studioAppearanceState(state),
                    tab = StudioTab.EXTRA_KEYS,
                    onTabChange = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 0)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("DRAFT")
        compose.waitForIdle()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_DIALOG).assertExists()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).assertTextContains("DRAFT")
    }

    @Test
    fun `use property or preset clears app page only after confirmation and save`() {
        val store = RecordingStore()
        val repo = ComponentCustomizationRepository(store)
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
            ),
        )
        val state = StudioState(saved)
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = false,
        )
        show(state, snapshot)

        clickTag(ExtraKeysEditorTags.USE_SOURCE)
        clickDialogTag(ExtraKeysEditorTags.USE_SOURCE_CANCEL)
        assertEquals(saved.extraKeys.page1, state.draft.extraKeys.page1)

        clickTag(ExtraKeysEditorTags.USE_SOURCE)
        clickDialogTag(ExtraKeysEditorTags.USE_SOURCE_CONFIRM)
        assertNull(state.draft.extraKeys.page1)
        assertNull(store.saved)
        assertTrue(state.isDirty)
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_TEXT)
            .assertTextContains(
                context.getString(
                    R.string.studio_extra_keys_source_label,
                    context.getString(R.string.studio_extra_keys_source_property),
                ),
            )
        compose.onNodeWithTag(ExtraKeysEditorTags.SOURCE_NOTE)
            .assertTextContains(context.getString(R.string.studio_extra_keys_property_note))

        assertTrue(state.commitForTest(repo, sourceSnapshot = snapshot))
        assertNotNull(store.saved)
        assertNull(store.saved!!.extraKeys.page1)
        // Untouched Page 2 is still materialized from its seeded default.
        assertEquals(seedExtraKeysPage(null, 2), store.saved!!.extraKeys.page2)
    }

    @Test
    fun `saving after editing page 1 materializes both pages`() {
        val store = RecordingStore()
        val repo = ComponentCustomizationRepository(store)
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = false,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = true,
            presetPage2Id = ExtraKeysPage2Presets.PRESET_FUNCTION,
        )
        val state = StudioState(ComponentCustomization())
        show(state, snapshot)

        assertFalse(state.isDirty)
        clickTag(ExtraKeysEditorTags.key(0, 0))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("APP")
        clickDialogTag(ExtraKeysEditorTags.KEY_SAVE)
        assertNotNull(state.draft.extraKeys.page1)
        assertNull(state.draft.extraKeys.page2)
        assertTrue(state.commitForTest(repo, sourceSnapshot = snapshot))

        val saved = requireNotNull(store.saved)
        assertNotNull(saved.extraKeys.page1)
        assertEquals("APP", saved.extraKeys.page1!!.rows[0][0].value)
        assertEquals(
            seedExtraKeysPage(ExtraKeysPage2Presets.PRESET_FUNCTION, 2),
            saved.extraKeys.page2,
        )
    }

    @Test
    fun `page 2 stays editable with a note when one page configured`() {
        val state = StudioState(ComponentCustomization())
        show(state, layout = LayoutSettings(extraKeysPages = 1))

        compose.onNodeWithTag(ExtraKeysEditorTags.PAGE2_INACTIVE).assertDoesNotExist()
        clickTag(ExtraKeysEditorTags.PAGE_2)
        compose.onNodeWithTag(ExtraKeysEditorTags.PAGE_2).assertIsSelected()
        compose.onNodeWithTag(ExtraKeysEditorTags.PAGE2_INACTIVE)
            .assertExists()
            .assertTextContains(context.getString(R.string.studio_extra_keys_page2_inactive))
        compose.onNodeWithTag(ExtraKeysEditorTags.ADD_ROW).assertExists()
        compose.onNodeWithTag(ExtraKeysEditorTags.key(0, 0)).assertExists()
    }

    @Test
    fun `color style part override and reset update draft`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        clickTag(ExtraKeysEditorTags.stylePart(ExtraKeysStylePart.KEY_NORMAL))
        compose.onNodeWithText("14 sp", substring = true).assertExists()
        clickTag(ExtraKeysEditorTags.styleColor(ExtraKeysStylePart.KEY_NORMAL, "fill"))
        compose.onNodeWithText(context.getString(R.string.appearance_action_confirm)).performClick()
        compose.waitForIdle()
        assertNotNull(state.draft.extraKeys.style.keyNormal.fill)

        clickTag(ExtraKeysEditorTags.stylePartReset(ExtraKeysStylePart.KEY_NORMAL))
        assertEquals(PartStyle(), state.draft.extraKeys.style.keyNormal)
    }

    @Test
    fun `page dots style part exposes dot-specific controls and updates draft`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        clickTag(ExtraKeysEditorTags.stylePart(ExtraKeysStylePart.PAGE_DOTS))
        compose.onNodeWithText(context.getString(R.string.studio_extra_keys_style_part_page_dots))
            .assertExists()
        compose.onNodeWithText("Pill background").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.studio_style_fill)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.studio_style_transparency))
            .assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.studio_style_corner_style), substring = true)
            .assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.studio_style_corner_radius))
            .assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.studio_extra_keys_page_dots_content)).assertExists()
        compose.onNodeWithText(context.getString(R.string.studio_extra_keys_page_dots_outline)).assertExists()
        compose.onNodeWithText(context.getString(R.string.studio_extra_keys_page_dots_size)).assertExists()
        compose.onNodeWithText(context.getString(R.string.studio_style_outline_width), substring = true)
            .assertDoesNotExist()

        clickTag(ExtraKeysEditorTags.styleColor(ExtraKeysStylePart.PAGE_DOTS, "content"))
        compose.onNodeWithText(context.getString(R.string.appearance_action_confirm)).performClick()
        compose.waitForIdle()
        assertNotNull(state.draft.extraKeys.style.pageDots.content)
        assertNull(state.draft.extraKeys.style.pageDots.fill)

        clickTag(ExtraKeysEditorTags.stylePartReset(ExtraKeysStylePart.PAGE_DOTS))
        assertEquals(PartStyle(), state.draft.extraKeys.style.pageDots)
    }

    @Test
    fun `style edit preserves selected preview page and does not write a page`() {
        val state = StudioState(ComponentCustomization())
        show(state)

        clickTag(ExtraKeysEditorTags.PAGE_2)
        compose.onNodeWithTag(ExtraKeysEditorTags.PAGE_2).assertIsSelected()
        clickTag(ExtraKeysEditorTags.stylePart(ExtraKeysStylePart.KEY_NORMAL))
        clickTag(ExtraKeysEditorTags.styleColor(ExtraKeysStylePart.KEY_NORMAL, "content"))
        compose.onNodeWithText(context.getString(R.string.appearance_action_confirm)).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(ExtraKeysEditorTags.PAGE_2).assertIsSelected()
        assertNull(state.draft.extraKeys.page2)
        assertNotNull(state.draft.extraKeys.style.keyNormal.content)
        assertEquals(ExtraKeysState.PAGE_KEYS_2, extraKeysPreviewPageIndex(2, 2))
        assertEquals(ExtraKeysState.PAGE_KEYS, extraKeysPreviewPageIndex(1, 2))
        assertEquals(ExtraKeysState.PAGE_KEYS_2, extraKeysPreviewPageIndex(2, 1))
        assertEquals(ExtraKeysState.PAGE_KEYS, extraKeysPreviewPageIndex(1, 1))
        assertEquals(
            2,
            extraKeysPageCount(extraKeysPreviewLayout(LayoutSettings(extraKeysPages = 1))),
        )
    }

    @Test
    fun `preview json keeps page one and page two separate`() {
        val customization = ExtraKeysCustomization(
            page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("ONE")))),
            page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("TWO")))),
        )
        assertTrue(extraKeysPreviewPageJson(customization, ExtraKeysState.PAGE_KEYS).contains("ONE"))
        assertTrue(extraKeysPreviewPageJson(customization, ExtraKeysState.PAGE_KEYS_2).contains("TWO"))
        assertFalse(extraKeysPreviewPageJson(customization, ExtraKeysState.PAGE_KEYS).contains("TWO"))
        assertFalse(extraKeysPreviewPageJson(customization, ExtraKeysState.PAGE_KEYS_2).contains("ONE"))
    }

    @Test
    fun `moving a key keeps the editor's unsaved field edits`() {
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(
                    listOf(listOf(ExtraKeySpec("A"), ExtraKeySpec("B"))),
                ),
            ),
        )
        val state = StudioState(saved)
        show(state)

        clickTag(ExtraKeysEditorTags.key(0, 0))
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextClearance()
        compose.onNodeWithTag(ExtraKeysEditorTags.KEY_VALUE).performTextInput("C")
        clickDialogTag(ExtraKeysEditorTags.KEY_MOVE_RIGHT)

        assertEquals(
            listOf("B", "C"),
            state.draft.extraKeys.page1!!.rows[0].map { it.value },
        )
    }
}

private class RecordingStore : ComponentStore {
    var saved: ComponentCustomization? = null

    override fun load(): ComponentCustomization = ComponentCustomization()

    override fun save(customization: ComponentCustomization): Boolean {
        saved = customization
        return true
    }
}
