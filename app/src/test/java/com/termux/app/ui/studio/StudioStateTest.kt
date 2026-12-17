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
