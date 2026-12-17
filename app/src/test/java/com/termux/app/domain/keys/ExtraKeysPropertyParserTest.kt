package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysPropertyParserTest {

    @Test
    fun `absent property reports absent`() {
        assertEquals(ExtraKeysPropertyParseResult.Absent, parseExtraKeysProperty(null))
    }

    @Test
    fun `plain keys objects labels and string popups parse into a page`() {
        val raw = """[['ESC','A',{key:'-',popup:'|'},{key:'/',display:'Slash',popup:{key:'?',display:'Q'}}]]"""
        val result = parseExtraKeysProperty(raw)
        assertEquals(
            ExtraKeysPropertyParseResult.Parsed(
                ExtraKeysPage(
                    listOf(
                        listOf(
                            ExtraKeySpec("ESC"),
                            ExtraKeySpec("A"),
                            ExtraKeySpec("-", popup = ExtraKeySpec("|")),
                            ExtraKeySpec(
                                "/",
                                label = "Slash",
                                popup = ExtraKeySpec("?", label = "Q"),
                            ),
                        ),
                    ),
                ),
            ),
            result,
        )
    }

    @Test
    fun `macro entries and macro popups preserve macro flag labels and trim values`() {
        val raw = """[[
            {macro: '  HOME RIGHT  ', display: '  End  '},
            {macro: 'CTRL c', display: 'Copy', popup: {macro: 'CTRL d', display: 'Exit'}},
            {key: 'A', popup: {macro: 'ALT g', display: 'G'}},
            {key: 'TAB', display: '   '}
        ]]"""
        val result = parseExtraKeysProperty(raw)
        assertEquals(
            ExtraKeysPropertyParseResult.Parsed(
                ExtraKeysPage(
                    listOf(
                        listOf(
                            ExtraKeySpec("HOME RIGHT", label = "End", isMacro = true),
                            ExtraKeySpec(
                                "CTRL c",
                                label = "Copy",
                                popup = ExtraKeySpec(
                                    "CTRL d",
                                    label = "Exit",
                                    isMacro = true,
                                ),
                                isMacro = true,
                            ),
                            ExtraKeySpec(
                                "A",
                                popup = ExtraKeySpec("ALT g", label = "G", isMacro = true),
                            ),
                            ExtraKeySpec("TAB"),
                        ),
                    ),
                ),
            ),
            result,
        )
    }

    @Test
    fun `nested popup object on a popup is ignored like ExtraKeysInfo`() {
        val raw = """[[{key:'A', popup:{key:'B', popup:{key:'C'}}}]]"""
        assertEquals(
            ExtraKeysPropertyParseResult.Parsed(
                ExtraKeysPage(
                    listOf(listOf(ExtraKeySpec("A", popup = ExtraKeySpec("B")))),
                ),
            ),
            parseExtraKeysProperty(raw),
        )
    }

    @Test
    fun `invalid json and malformed entries report invalid`() {
        val invalidInputs = listOf(
            "{bad",
            "not json",
            "{\"key\":\"A\"}",
            "[1,2]",
            "[['A'],[1]]",
            "[[]]",
            "[]",
            "[[{}]]",
            "[[{key:'A', macro:'B'}]]",
            "[[{key:'   '}]]",
            "[[{macro:'   '}]]",
            "[[{key:12}]]",
            "[[{macro:true}]]",
            "[[{key:'A', display:2}]]",
            "[[{key:'${"K".repeat(65)}'}]]",
            "[[{macro:'${"M".repeat(65)}'}]]",
            "[[{key:'A', display:'${"L".repeat(9)}'}]]",
            "[[{key:'A', popup:{key:'B', macro:'C'}}]]",
            "[[{key:'A', popup:{}}]]",
            "[[{key:'A', popup: 4}]]",
            "[[{key:'A', popup:'   '}]]",
            "[[{key:'A', popup:{key:'${"P".repeat(65)}'}}]]",
            "[[{key:'A', popup:{macro:'   '}}]]",
        )
        invalidInputs.forEach { raw ->
            assertTrue(
                "Expected invalid for $raw, got ${parseExtraKeysProperty(raw)}",
                parseExtraKeysProperty(raw) is ExtraKeysPropertyParseResult.Invalid,
            )
        }
    }

    @Test
    fun `too many rows reports oversized`() {
        val rows = List(5) { "['A']" }.joinToString(",", "[", "]")
        assertTrue(
            parseExtraKeysProperty(rows) is ExtraKeysPropertyParseResult.Oversized,
        )
    }

    @Test
    fun `too many keys in one row reports oversized`() {
        val row = List(9) { "'A'" }.joinToString(",", "[[", "]]")
        assertTrue(
            parseExtraKeysProperty(row) is ExtraKeysPropertyParseResult.Oversized,
        )
    }

    @Test
    fun `editor limits are accepted at their exact bounds`() {
        val maxRow = List(8) { "'A'" }.joinToString(",", "[", "]")
        val rows = List(4) { maxRow }.joinToString(",", "[", "]")
        val result = parseExtraKeysProperty(rows)
        assertTrue(result is ExtraKeysPropertyParseResult.Parsed)
        assertEquals(4, (result as ExtraKeysPropertyParseResult.Parsed).page.rows.size)
        assertTrue(result.page.rows.all { it.size == 8 })
    }
}
