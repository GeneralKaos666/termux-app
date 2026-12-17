package com.termux.app.ui.studio

import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.data.customization.ComponentStore
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.defaultSessionBarControls
import com.termux.app.domain.customization.component.legacySessionBarControls
import com.termux.app.domain.keys.ExtraKeysPage2Presets
import com.termux.app.domain.keys.KeySetPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioStateTest {

    @Test
    fun `edits stay in draft until save`() {
        val store = FakeComponentStore()
        val repo = ComponentCustomizationRepository(store)
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(sessionBar = it.sessionBar.copy(controls = defaultSessionBarControls()))
        }
        assertTrue(state.isDirty)
        assertNull(store.saved)
        assertTrue(state.save(repo))
        assertEquals(state.draft, repo.state.value)
        assertFalse(state.isDirty)
    }

    @Test
    fun `discard restores saved and reset restores defaults`() {
        val saved = ComponentCustomization(
            sessionBar = SessionBarCustomization(controls = emptyList()),
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
            ),
        )
        val state = StudioState(saved)
        state.resetSessionBar()
        assertEquals(defaultSessionBarControls(), state.draft.sessionBar.controls)
        assertEquals(SessionBarStyle(), state.draft.sessionBar.style)
        state.discard()
        assertEquals(emptyList<SessionBarControl>(), state.draft.sessionBar.controls)
        state.resetExtraKeys()
        assertNull(state.draft.extraKeys.page1)
        assertNull(state.draft.extraKeys.page2)
        state.discard()
        assertEquals(saved.extraKeys.page1, state.draft.extraKeys.page1)
    }

    @Test
    fun `style only save materializes legacy session bar controls`() {
        val store = FakeComponentStore()
        val repo = ComponentCustomizationRepository(store)
        val layout = LayoutSettings(visibleSessionActions = listOf(SessionAction.FLOAT))
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    style = SessionBarStyle(bar = PartStyle(fill = 0xFF112233.toInt())),
                ),
            )
        }
        assertNull(state.draft.sessionBar.controls)
        assertTrue(state.save(repo, layout = layout))
        assertEquals(legacySessionBarControls(layout), store.saved?.sessionBar?.controls)
        assertNotNull(store.saved?.sessionBar?.controls)
        assertEquals(0xFF112233.toInt(), store.saved?.sessionBar?.style?.bar?.fill)
    }

    @Test
    fun `extra keys save materializes both pages but keeps an explicitly cleared page null`() {
        val store = FakeComponentStore()
        val repo = ComponentCustomizationRepository(store)
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = false,
            presetPage2Selected = true,
            presetPage2Id = "function",
        )
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
            ),
        )
        val state = StudioState(saved)
        state.clearExtraKeysPage(1)
        state.update {
            it.copy(
                extraKeys = it.extraKeys.copy(
                    style = it.extraKeys.style.copy(bar = PartStyle(fill = 0xFF445566.toInt())),
                ),
            )
        }
        assertTrue(state.save(repo, sourceSnapshot = snapshot))
        assertNull(store.saved?.extraKeys?.page1)
        assertEquals(seedExtraKeysPage(snapshot.presetPage2Id, 2), store.saved?.extraKeys?.page2)
        assertEquals(0xFF445566.toInt(), store.saved?.extraKeys?.style?.bar?.fill)
    }

    @Test
    fun `reset extra keys persists cleared pages on save`() {
        val store = FakeComponentStore()
        val repo = ComponentCustomizationRepository(store)
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("B")))),
            ),
        )
        val state = StudioState(saved)
        state.resetExtraKeys()
        assertTrue(state.save(repo))
        assertNull(store.saved?.extraKeys?.page1)
        assertNull(store.saved?.extraKeys?.page2)
    }

    @Test
    fun `seeded pages prefer app then valid property then preset`() {
        val propertyPage = ExtraKeysPage(
            listOf(listOf(ExtraKeySpec("PROP", label = "P", isMacro = true))),
        )
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = false,
            presetPage1Selected = true,
            presetPage2Selected = false,
            presetPage1Id = KeySetPresets.PRESET_VIM,
            propertyPage1 = propertyPage,
        )
        assertEquals(propertyPage, ExtraKeysCustomization().seededPage(1, snapshot))
        assertEquals(
            seedExtraKeysPage(KeySetPresets.PRESET_VIM, 1),
            ExtraKeysCustomization().seededPage(1, snapshot.copy(propertyPage1 = null)),
        )
        assertEquals(
            seedExtraKeysPage(KeySetPresets.PRESET_VIM, 1),
            ExtraKeysCustomization().seededPage(
                1,
                snapshot.copy(propertyPage1 = null, propertyPage1Error = true),
            ),
        )
        val appPage = ExtraKeysPage(listOf(listOf(ExtraKeySpec("APP"))))
        assertEquals(
            appPage,
            ExtraKeysCustomization(page1 = appPage).seededPage(1, snapshot),
        )
    }

    @Test
    fun `save materializes untouched pages from a valid imported property page`() {
        val store = FakeComponentStore()
        val repo = ComponentCustomizationRepository(store)
        val propertyPage1 = ExtraKeysPage(
            listOf(listOf(ExtraKeySpec("PROP1", label = "P", isMacro = true))),
        )
        val propertyPage2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("PROP2"))))
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = true,
            propertyPage2Present = true,
            presetPage1Selected = false,
            presetPage2Selected = false,
            propertyPage1 = propertyPage1,
            propertyPage2 = propertyPage2,
        )
        val state = StudioState(ComponentCustomization())
        state.clearExtraKeysPage(1)
        assertTrue(state.save(repo, sourceSnapshot = snapshot))
        assertNull(store.saved?.extraKeys?.page1)
        assertEquals(propertyPage2, store.saved?.extraKeys?.page2)

        val untouchedStore = FakeComponentStore()
        val untouchedState = StudioState(ComponentCustomization())
        assertTrue(
            untouchedState.save(
                ComponentCustomizationRepository(untouchedStore),
                sourceSnapshot = snapshot,
            ),
        )
        assertEquals(propertyPage1, untouchedStore.saved?.extraKeys?.page1)
        assertEquals(propertyPage2, untouchedStore.saved?.extraKeys?.page2)
    }

    @Test
    fun `reset with valid property shows property page in editor and saves cleared pages`() {
        val store = FakeComponentStore()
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
                    page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("APP2")))),
                ),
            ),
        )
        state.resetExtraKeys()
        assertNull(state.draft.extraKeys.page1)
        assertNull(state.draft.extraKeys.page2)
        assertEquals(propertyPage, state.draft.extraKeys.seededPage(1, snapshot))
        assertTrue(state.save(repo, sourceSnapshot = snapshot))
        assertNull(store.saved?.extraKeys?.page1)
        assertNull(store.saved?.extraKeys?.page2)
    }

    @Test
    fun `failed save keeps draft`() {
        val repo = ComponentCustomizationRepository(FakeComponentStore(saveOk = false))
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                ),
            )
        }
        assertFalse(state.save(repo))
        assertTrue(state.isDirty)
    }

    @Test
    fun `invalid draft is not saved and stays in draft`() {
        val store = FakeComponentStore()
        val repo = ComponentCustomizationRepository(store)
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    controls = listOf(
                        SessionBarControl(
                            "custom",
                            SessionBarAction.RunCommand("  "),
                            SessionBarSlot.TRAILING,
                        ),
                    ),
                ),
            )
        }
        assertFalse(state.save(repo))
        assertNull(store.saved)
        assertEquals("custom", state.draft.sessionBar.controls?.single()?.id)
        assertTrue(state.isDirty)
    }

    @Test
    fun `save outcome exposes validation issues once and repository rejection separately`() {
        val repo = ComponentCustomizationRepository(FakeComponentStore())
        val state = StudioState(ComponentCustomization())
        state.update {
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
        val invalid = state.saveWithOutcome(repo)
        assertTrue(invalid is StudioSaveOutcome.Invalid)
        assertEquals(
            listOf("sessionBar.control.custom"),
            (invalid as StudioSaveOutcome.Invalid).issues.map { it.path },
        )

        val rejectingState = StudioState(ComponentCustomization())
        assertEquals(
            StudioSaveOutcome.Rejected,
            rejectingState.saveWithOutcome(ComponentCustomizationRepository(FakeComponentStore(saveOk = false))),
        )
        assertEquals(StudioSaveOutcome.Saved, StudioState(ComponentCustomization()).saveWithOutcome(repo))
    }

    @Test
    fun `save trims and bounds control and key labels while seeding pages`() {
        val store = FakeComponentStore()
        val repo = ComponentCustomizationRepository(store)
        val snapshot = ExtraKeysSourceSnapshot(
            propertyPage1Present = false,
            propertyPage2Present = false,
            presetPage1Selected = true,
            presetPage2Selected = true,
            presetPage1Id = KeySetPresets.PRESET_VIM,
            presetPage2Id = ExtraKeysPage2Presets.PRESET_FUNCTION,
        )
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    controls = listOf(
                        SessionBarControl(
                            "long",
                            SessionBarAction.SendText("hi", false),
                            SessionBarSlot.TRAILING,
                            label = "  " + "C".repeat(40) + "  ",
                        ),
                        SessionBarControl(
                            "blank",
                            SessionBarAction.NewFloat,
                            SessionBarSlot.LEADING,
                            label = "   ",
                        ),
                    ),
                ),
                extraKeys = it.extraKeys.copy(
                    page1 = ExtraKeysPage(
                        listOf(
                            listOf(
                                ExtraKeySpec(
                                    value = "  KEY  ",
                                    label = " " + "K".repeat(12) + " ",
                                    popup = ExtraKeySpec(
                                        value = " P ",
                                        label = "        ",
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
        assertTrue(state.save(repo, sourceSnapshot = snapshot))

        val saved = requireNotNull(store.saved)
        val controls = saved.sessionBar.controls.orEmpty()
        assertEquals("C".repeat(32), controls.first { it.id == "long" }.label)
        assertNull(controls.first { it.id == "blank" }.label)
        val key = saved.extraKeys.page1!!.rows.single().single()
        assertEquals("KEY", key.value)
        assertEquals("K".repeat(8), key.label)
        assertEquals(ExtraKeySpec("P", null), key.popup)
        assertEquals(
            seedExtraKeysPage(ExtraKeysPage2Presets.PRESET_FUNCTION, 2),
            saved.extraKeys.page2,
        )
    }

    @Test
    fun `unknown preset ids fall back to the explicit default preset`() {
        assertEquals(
            seedExtraKeysPage(KeySetPresets.PRESET_DEFAULT, 1),
            seedExtraKeysPage("missing-preset", 1),
        )
        assertEquals(
            seedExtraKeysPage(ExtraKeysPage2Presets.PRESET_DEFAULT, 2),
            seedExtraKeysPage("missing-page2-preset", 2),
        )
        assertEquals(KeySetPresets.PRESET_DEFAULT, KeySetPresets.ALL.first().id)
        assertEquals(ExtraKeysPage2Presets.PRESET_DEFAULT, ExtraKeysPage2Presets.ALL.first().id)
    }
}

private class FakeComponentStore(
    private val saveOk: Boolean = true,
) : ComponentStore {
    var saved: ComponentCustomization? = null

    override fun load(): ComponentCustomization = ComponentCustomization()

    override fun save(customization: ComponentCustomization): Boolean {
        if (!saveOk) return false
        saved = customization
        return true
    }
}
