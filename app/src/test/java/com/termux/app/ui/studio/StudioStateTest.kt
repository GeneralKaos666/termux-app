package com.termux.app.ui.studio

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
import com.termux.app.domain.customization.component.validateComponentCustomization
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
    fun `edits stay in draft until markApplied`() {
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(sessionBar = it.sessionBar.copy(controls = defaultSessionBarControls()))
        }
        assertTrue(state.isDirty)
        state.markApplied(state.draft)
        assertFalse(state.isDirty)
        assertEquals(state.draft, state.saved)
    }

    @Test
    fun `markApplied with keepDraft preserves a later edit as dirty`() {
        val state = StudioState(ComponentCustomization())
        state.update {
            it.copy(extraKeys = it.extraKeys.copy(page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A"))))))
        }
        val committed = state.materialize(LayoutSettings())
        state.update {
            it.copy(extraKeys = it.extraKeys.copy(page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("B"))))))
        }
        state.markApplied(committed, keepDraft = true)
        assertTrue(state.isDirty)
        assertEquals(committed.extraKeys.page1, state.saved.extraKeys.page1)
        assertNotNull(state.draft.extraKeys.page2)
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
    fun `materialize fills legacy session bar controls from layout`() {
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
        val resolved = state.materialize(layout)
        assertEquals(legacySessionBarControls(layout), resolved.sessionBar.controls)
        assertNotNull(resolved.sessionBar.controls)
        assertEquals(0xFF112233.toInt(), resolved.sessionBar.style.bar?.fill)
    }

    @Test
    fun `materialize seeds both pages but keeps an explicitly cleared page null`() {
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
        val resolved = state.materialize(LayoutSettings(), snapshot)
        assertNull(resolved.extraKeys.page1)
        assertEquals(seedExtraKeysPage(snapshot.presetPage2Id, 2), resolved.extraKeys.page2)
        assertEquals(0xFF445566.toInt(), resolved.extraKeys.style.bar?.fill)
    }

    @Test
    fun `reset extra keys materializes cleared pages as null`() {
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("B")))),
            ),
        )
        val state = StudioState(saved)
        state.resetExtraKeys()
        val resolved = state.materialize(LayoutSettings())
        assertNull(resolved.extraKeys.page1)
        assertNull(resolved.extraKeys.page2)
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
        assertEquals(appPage, ExtraKeysCustomization(page1 = appPage).seededPage(1, snapshot))
    }

    @Test
    fun `materialize leaves validation to the apply caller`() {
        val invalid = ComponentCustomization(
            sessionBar = SessionBarCustomization(
                controls = listOf(
                    SessionBarControl(
                        "custom",
                        SessionBarAction.RunCommand("  "),
                        SessionBarSlot.TRAILING,
                    ),
                ),
            ),
        )
        val state = StudioState(invalid)
        val resolved = state.materialize(LayoutSettings())
        assertEquals(
            listOf("sessionBar.control.custom"),
            validateComponentCustomization(resolved).map { it.path },
        )
    }

    @Test
    fun `materialize uses a valid imported property page and trims labels only when sanitized`() {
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
        val resolved = state.materialize(LayoutSettings(), snapshot)
        assertNull(resolved.extraKeys.page1)
        assertEquals(propertyPage2, resolved.extraKeys.page2)

        val untouched = StudioState(ComponentCustomization()).materialize(LayoutSettings(), snapshot)
        assertEquals(propertyPage1, untouched.extraKeys.page1)
        assertEquals(propertyPage2, untouched.extraKeys.page2)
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
