package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import org.junit.Assert.assertEquals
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
