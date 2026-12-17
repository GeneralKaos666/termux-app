package com.termux.app.domain.customization.component

import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.PaletteTrigger
import com.termux.app.domain.customization.SessionAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionBarComposerTest {
    @Test fun `null controls preserve legacy action order`() {
        val layout = LayoutSettings(visibleSessionActions = listOf(SessionAction.PALETTE, SessionAction.FLOAT))
        val plan = composeSessionBarControls(SessionBarCustomization(), layout)
        assertEquals(listOf("builtin.collapse"), plan.leading.map { it.id })
        assertEquals(
            listOf("builtin.new-session", "builtin.palette", "builtin.float"),
            plan.trailing.map { it.id },
        )
    }

    @Test fun `hardware-only palette trigger hides palette actions`() {
        val custom = SessionBarCustomization(controls = listOf(
            SessionBarControl("p", SessionBarAction.OpenPalette, SessionBarSlot.LEADING),
            SessionBarControl("n", SessionBarAction.NewSession, SessionBarSlot.TRAILING),
        ))
        val plan = composeSessionBarControls(custom, LayoutSettings(paletteTrigger = PaletteTrigger.HARDWARE_SHORTCUT))
        assertTrue(plan.leading.isEmpty())
        assertEquals(listOf("n"), plan.trailing.map { it.id })
    }

    @Test fun `explicit controls keep order and hide disabled entries`() {
        val controls = listOf(
            SessionBarControl("b", SessionBarAction.SendText("hi", false), SessionBarSlot.TRAILING),
            SessionBarControl("a", SessionBarAction.NewSession, SessionBarSlot.TRAILING, enabled = false),
            SessionBarControl("c", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
        )
        val plan = composeSessionBarControls(SessionBarCustomization(controls = controls), LayoutSettings())
        assertEquals(listOf("c"), plan.leading.map { it.id })
        assertEquals(listOf("b"), plan.trailing.map { it.id })
    }

    @Test fun `legacy seed drops palette action when palette trigger is hardware only`() {
        val layout = LayoutSettings(
            visibleSessionActions = listOf(SessionAction.FLOAT, SessionAction.PALETTE),
            paletteTrigger = PaletteTrigger.HARDWARE_SHORTCUT,
        )
        val plan = composeSessionBarControls(SessionBarCustomization(), layout)
        assertEquals(listOf("builtin.new-session", "builtin.float"), plan.trailing.map { it.id })
    }

    @Test fun `explicit controls preserve sanitizer enabled caps`() {
        val controls = listOf(
            SessionBarControl("a", SessionBarAction.Collapse, SessionBarSlot.LEADING),
            SessionBarControl("b", SessionBarAction.NewSession, SessionBarSlot.LEADING),
            SessionBarControl("c", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
            SessionBarControl("d", SessionBarAction.OpenPalette, SessionBarSlot.LEADING),
            SessionBarControl("e", SessionBarAction.SendText("x", false), SessionBarSlot.TRAILING),
            SessionBarControl("f", SessionBarAction.RunCommand("ls"), SessionBarSlot.TRAILING),
            SessionBarControl("g", SessionBarAction.InsertSnippet("snippet-1", true), SessionBarSlot.TRAILING),
            SessionBarControl("h", SessionBarAction.NewSession, SessionBarSlot.TRAILING),
        )
        val plan = composeSessionBarControls(SessionBarCustomization(controls = controls), LayoutSettings())
        assertEquals(3, plan.leading.size)
        assertEquals(3, plan.trailing.size)
        assertEquals(listOf("a", "b", "c"), plan.leading.map { it.id })
        assertEquals(listOf("e", "f", "g"), plan.trailing.map { it.id })
    }
}
