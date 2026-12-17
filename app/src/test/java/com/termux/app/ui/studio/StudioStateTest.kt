package com.termux.app.ui.studio

import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.data.customization.ComponentStore
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.defaultSessionBarControls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
