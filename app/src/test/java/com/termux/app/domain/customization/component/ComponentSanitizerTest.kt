package com.termux.app.domain.customization.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.termux.app.domain.customization.CornerStyle

class ComponentSanitizerTest {
    @Test fun `part style clamps fields and forces opaque colours`() {
        val s = PartStyle(fill = 0x00123456, outlineWidthDp = 9, transparencyPercent = 90,
            cornerRadiusDp = 99, size = 99f).sanitized(ComponentPart.SESSION_CONTROL)
        assertEquals(0xFF123456.toInt(), s.fill)
        assertEquals(4, s.outlineWidthDp)
        assertEquals(90, s.transparencyPercent)
        assertEquals(24, s.cornerRadiusDp)
        assertEquals(32f, s.size)
    }

    @Test fun `part style transparency clamps at full transparency`() {
        val s = PartStyle(transparencyPercent = 150).sanitized(ComponentPart.SESSION_CONTROL)
        assertEquals(100, s.transparencyPercent)
    }
    @Test fun `size is clamped per part and dropped where unsupported`() {
        assertEquals(6f, PartStyle(size = 99f).sanitized(ComponentPart.SESSION_INDICATOR).size)
        assertEquals(null, PartStyle(size = 4f).sanitized(ComponentPart.EXTRA_KEY_POPUP).size)
        assertEquals(8f, PartStyle(size = 99f).sanitized(ComponentPart.EXTRA_PAGE_DOTS).size)
        assertEquals(2f, PartStyle(size = 0f).sanitized(ComponentPart.EXTRA_PAGE_DOTS).size)
    }
    @Test fun `page dots ignore background tokens and keep dot colors and size`() {
        val dots = PartStyle(
            fill = 0xFF112233.toInt(),
            content = 0xFF445566.toInt(),
            outline = 0xFF778899.toInt(),
            outlineWidthDp = 2,
            transparencyPercent = 40,
            cornerStyle = CornerStyle.CUT,
            cornerRadiusDp = 12,
            size = 6f,
        ).sanitized(ComponentPart.EXTRA_PAGE_DOTS)
        assertNull(dots.fill)
        assertNull(dots.outlineWidthDp)
        assertNull(dots.transparencyPercent)
        assertNull(dots.cornerStyle)
        assertNull(dots.cornerRadiusDp)
        assertEquals(0xFF445566.toInt(), dots.content)
        assertEquals(0xFF778899.toInt(), dots.outline)
        assertEquals(6f, dots.size)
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
    @Test fun `enabled controls are capped at six total across both slots`() {
        val controls = (1..4).map { SessionBarControl("lead$it", SessionBarAction.Collapse, SessionBarSlot.LEADING) } +
            (1..4).map { SessionBarControl("trail$it", SessionBarAction.NewSession, SessionBarSlot.TRAILING) }
        val out = SessionBarCustomization(controls = controls).sanitized().controls!!
        assertEquals(
            listOf("lead1", "lead2", "lead3", "trail1", "trail2", "trail3"),
            out.filter { it.enabled }.map(SessionBarControl::id),
        )
        assertEquals(8, out.size)
        assertEquals(listOf("lead4", "trail4"), out.filterNot { it.enabled }.map(SessionBarControl::id))
    }
    @Test fun `extra keys truncate values to 64 chars and drop blank labels and popups`() {
        val page = ExtraKeysCustomization(page1 = ExtraKeysPage(listOf(listOf(
            ExtraKeySpec("v".repeat(100), label = "   "),
            ExtraKeySpec("A", label = "  Label  ", popup = ExtraKeySpec("   ", label = "x")),
        )))).sanitized().page1!!
        assertEquals(64, page.rows[0][0].value.length)
        assertNull(page.rows[0][0].label)
        assertEquals("Label", page.rows[0][1].label)
        assertNull(page.rows[0][1].popup)
    }
    @Test fun `extra keys sanitizer preserves macro flags and trims macro values`() {
        val page = ExtraKeysCustomization(page1 = ExtraKeysPage(listOf(listOf(
            ExtraKeySpec(
                "  CTRL c  ",
                label = " Cc ",
                isMacro = true,
                popup = ExtraKeySpec(" CTRL d ", label = " Dd ", isMacro = true),
            ),
        )))).sanitized().page1!!
        val key = page.rows[0][0]
        assertEquals("CTRL c", key.value)
        assertEquals("Cc", key.label)
        assertTrue(key.isMacro)
        val popup = requireNotNull(key.popup)
        assertEquals("CTRL d", popup.value)
        assertEquals("Dd", popup.label)
        assertTrue(popup.isMacro)
    }
    @Test fun `blank control labels become null`() {
        val out = SessionBarCustomization(controls = listOf(
            SessionBarControl("id", SessionBarAction.Collapse, SessionBarSlot.LEADING, label = "   "),
        )).sanitized().controls!!.single()
        assertNull(out.label)
    }
    @Test fun `blank run command and insert snippet actions are dropped`() {
        val controls = listOf(
            SessionBarControl("run", SessionBarAction.RunCommand("   "), SessionBarSlot.LEADING),
            SessionBarControl("snippet", SessionBarAction.InsertSnippet("  ", false), SessionBarSlot.TRAILING),
            SessionBarControl("keep", SessionBarAction.RunCommand("ls"), SessionBarSlot.TRAILING),
        )
        val out = SessionBarCustomization(controls = controls).sanitized().controls!!
        assertEquals(listOf("keep"), out.map(SessionBarControl::id))
    }
    @Test fun `payloads are truncated to 4096 for every bounded custom action`() {
        val huge = "x".repeat(5000)
        val out = SessionBarCustomization(controls = listOf(
            SessionBarControl("send", SessionBarAction.SendText(huge, true), SessionBarSlot.LEADING),
            SessionBarControl("run", SessionBarAction.RunCommand(huge), SessionBarSlot.TRAILING),
        )).sanitized().controls!!
        assertEquals(4096, (out[0].action as SessionBarAction.SendText).text.length)
        assertEquals(4096, (out[1].action as SessionBarAction.RunCommand).command.length)
    }
    @Test fun `insert snippet requires existing snippet id format`() {
        val valid = SessionBarControl("valid", SessionBarAction.InsertSnippet(" snippet-1 ", true), SessionBarSlot.TRAILING)
        val invalid = listOf("snippet-0", "snippet-21", "snippet-01", "s1", "snippet-" + "1".repeat(5000))
            .mapIndexed { index, id ->
                SessionBarControl("bad$index", SessionBarAction.InsertSnippet(id, false), SessionBarSlot.TRAILING)
            }
        val out = SessionBarCustomization(controls = listOf(valid) + invalid).sanitized().controls!!
        assertEquals(listOf("valid"), out.map(SessionBarControl::id))
        assertEquals(SessionBarAction.InsertSnippet("snippet-1", true), out.single().action)
    }
    @Test fun `session status colours are forced opaque and glyphs survive`() {
        val out = SessionBarCustomization(
            status = SessionStatusCustomization(
                busy = SessionStatusAppearance(SessionStatusGlyph.PLAY, 0x00123456),
            ),
        ).sanitized()
        assertEquals(SessionStatusGlyph.PLAY, out.status.busy.glyph)
        assertEquals(0xFF123456.toInt(), out.status.busy.color)
        assertEquals(SessionStatusAppearance(), out.status.idle)
    }
    @Test fun `default controls keep the built-in layout`() {
        assertEquals(listOf("builtin.collapse", "builtin.new-session", "builtin.float", "builtin.palette"),
            defaultSessionBarControls().map { it.id })
        assertEquals(SessionBarSlot.LEADING, defaultSessionBarControls().first().slot)
    }
}
