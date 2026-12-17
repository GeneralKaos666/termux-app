package com.termux.app.domain.customization.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentSanitizerTest {
    @Test fun `part style clamps fields and forces opaque colours`() {
        val s = PartStyle(fill = 0x00123456, outlineWidthDp = 9, transparencyPercent = 90,
            cornerRadiusDp = 99, size = 99f).sanitized(ComponentPart.SESSION_CONTROL)
        assertEquals(0xFF123456.toInt(), s.fill)
        assertEquals(4, s.outlineWidthDp)
        assertEquals(70, s.transparencyPercent)
        assertEquals(24, s.cornerRadiusDp)
        assertEquals(32f, s.size)
    }
    @Test fun `size is clamped per part and dropped where unsupported`() {
        assertEquals(6f, PartStyle(size = 99f).sanitized(ComponentPart.SESSION_INDICATOR).size)
        assertEquals(null, PartStyle(size = 4f).sanitized(ComponentPart.EXTRA_KEY_POPUP).size)
    }
    @Test fun `invalid controls are dropped and enabled slots are capped`() {
        val controls = listOf(
            SessionBarControl("", SessionBarAction.Collapse, SessionBarSlot.LEADING),
            SessionBarControl("a", SessionBarAction.SendText("  ", false), SessionBarSlot.LEADING),
            SessionBarControl("b", SessionBarAction.Collapse, SessionBarSlot.LEADING),
            SessionBarControl("c", SessionBarAction.NewSession, SessionBarSlot.LEADING),
            SessionBarControl("d", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
            SessionBarControl("e", SessionBarAction.OpenPalette, SessionBarSlot.LEADING),
        )
        val out = SessionBarCustomization(controls = controls).sanitized().controls!!
        assertEquals(listOf("b", "c", "d"), out.filter { it.enabled }.map(SessionBarControl::id))
        assertEquals(4, out.size)
    }
    @Test fun `labels and payloads trim and truncate`() {
        val huge = "x".repeat(5000)
        val out = SessionBarCustomization(controls = listOf(
            SessionBarControl("id", SessionBarAction.SendText(huge, true), SessionBarSlot.TRAILING,
                label = "  ${"l".repeat(40)}  "),
        )).sanitized().controls!!.single()
        assertEquals(32, out.label!!.length)
        assertEquals(4096, (out.action as SessionBarAction.SendText).text.length)
    }
    @Test fun `extra keys drop blank keys, strip nested popups and cap matrix`() {
        val rows = List(6) { List(10) { i ->
            if (i == 0) ExtraKeySpec(" ") else ExtraKeySpec(
                "K$i", label = "toolonglabel",
                popup = if (i == 1) ExtraKeySpec("P", popup = ExtraKeySpec("N")) else null,
            )
        } }
        val page = ExtraKeysCustomization(page1 = ExtraKeysPage(rows)).sanitized().page1!!
        assertEquals(4, page.rows.size)
        assertTrue(page.rows.all { it.size == 8 })
        assertEquals("K1", page.rows[0][0].value)
        assertNull(page.rows[0][0].popup!!.popup)
        assertNull(page.rows[0][1].popup)
        assertEquals("toolongl", page.rows[0][1].label)
        assertNull(ExtraKeysCustomization(page1 = ExtraKeysPage(emptyList())).sanitized().page1)
    }
    @Test fun `default controls keep the built-in layout`() {
        assertEquals(listOf("builtin.collapse", "builtin.new-session", "builtin.float", "builtin.palette"),
            defaultSessionBarControls().map { it.id })
        assertEquals(SessionBarSlot.LEADING, defaultSessionBarControls().first().slot)
    }
}
