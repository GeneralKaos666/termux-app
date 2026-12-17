package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysLayoutCodecTest {

    @Test
    fun `serialized page parses through ExtraKeysInfo with labels and popups`() {
        val page = ExtraKeysPage(listOf(listOf(
            ExtraKeySpec("ESC"), ExtraKeySpec("CTRL"),
            ExtraKeySpec("-", label = "MINUS", popup = ExtraKeySpec("|", "PIPE")),
        )))
        val info = ExtraKeysInfo(page.toExtraKeysJson(), "none", ExtraKeysConstants.CONTROL_CHARS_ALIASES)
        val row = info.matrix[0]
        assertEquals("ESC", row[0].key)
        assertEquals("MINUS", row[2].display)
        assertEquals("|", row[2].popup!!.key)
        assertEquals("PIPE", row[2].popup!!.display)
    }

    @Test
    fun `quotes backslashes and control characters round trip through ExtraKeysInfo`() {
        val key = "A\"B\\C\nD\tE\u0001F"
        val label = "L\"B\\C\nD\tE\u0001F"
        val popupKey = "P\"Q\\R\nS"
        val popupLabel = "PL\"Q\\R\nS"
        val page = ExtraKeysPage(listOf(listOf(
            ExtraKeySpec(key, label = label, popup = ExtraKeySpec(popupKey, label = popupLabel)),
        )))
        val json = page.toExtraKeysJson()
        val info = ExtraKeysInfo(json, "none", ExtraKeysConstants.CONTROL_CHARS_ALIASES)
        val entry = info.matrix[0][0]
        assertEquals(key, entry.key)
        assertEquals(label, entry.display)
        assertEquals(popupKey, entry.popup!!.key)
        assertEquals(popupLabel, entry.popup!!.display)
    }

    @Test
    fun `serializer ignores a nested popup beyond one level`() {
        val page = ExtraKeysPage(listOf(listOf(
            ExtraKeySpec(
                "A",
                popup = ExtraKeySpec("B", label = "P", popup = ExtraKeySpec("NESTED", label = "N")),
            ),
        )))
        val json = page.toExtraKeysJson()
        assertEquals("""[[{"key":"A","popup":{"key":"B","display":"P"}}]]""", json)
        assertFalse(json.contains("NESTED"))
        val info = ExtraKeysInfo(json, "none", ExtraKeysConstants.CONTROL_CHARS_ALIASES)
        val popup = info.matrix[0][0].popup!!
        assertEquals("B", popup.key)
        assertEquals("P", popup.display)
        assertNull(popup.popup)
    }

    @Test
    fun `macros serialize as macro objects and round trip main and popup macros`() {
        val page = ExtraKeysPage(
            listOf(
                listOf(
                    ExtraKeySpec("CTRL c", label = "Copy", isMacro = true),
                    ExtraKeySpec("HOME RIGHT", isMacro = true),
                    ExtraKeySpec(
                        "A",
                        popup = ExtraKeySpec("ALT g", label = "G", isMacro = true),
                    ),
                    ExtraKeySpec("B", popup = ExtraKeySpec("HOME RIGHT", isMacro = true)),
                ),
            ),
        )
        val json = page.toExtraKeysJson()
        assertEquals(
            """[[{"macro":"CTRL c","display":"Copy"},{"macro":"HOME RIGHT"},{"key":"A","popup":{"macro":"ALT g","display":"G"}},{"key":"B","popup":{"macro":"HOME RIGHT"}}]]""",
            json,
        )
        val info = ExtraKeysInfo(json, "none", ExtraKeysConstants.CONTROL_CHARS_ALIASES)
        val row = info.matrix[0]
        assertEquals("CTRL c", row[0].key)
        assertEquals("Copy", row[0].display)
        assertTrue(row[0].isMacro)
        assertEquals("HOME RIGHT", row[1].key)
        assertTrue(row[1].isMacro)
        assertEquals("A", row[2].key)
        assertEquals("ALT g", row[2].popup!!.key)
        assertEquals("G", row[2].popup!!.display)
        assertTrue(row[2].popup!!.isMacro)
        assertEquals("HOME RIGHT", row[3].popup!!.key)
        assertTrue(row[3].popup!!.isMacro)
    }

    @Test
    fun `plain keys serialize as strings and labeled keys keep their display`() {
        val page = ExtraKeysPage(listOf(listOf(
            ExtraKeySpec("ESC"),
            ExtraKeySpec("-", label = "MINUS"),
            ExtraKeySpec("/", popup = ExtraKeySpec("?")),
        )))
        val info = ExtraKeysInfo(page.toExtraKeysJson(), "none", ExtraKeysConstants.CONTROL_CHARS_ALIASES)
        val row = info.matrix[0]
        assertEquals("ESC", row[0].key)
        assertEquals("-", row[1].key)
        assertEquals("MINUS", row[1].display)
        assertEquals("/", row[2].key)
        assertEquals("?", row[2].popup!!.key)
    }
}
