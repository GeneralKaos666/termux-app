package com.termux.app.ui.keys

import androidx.compose.ui.unit.dp
import com.termux.app.domain.keys.ExtraKeysPage2Presets
import com.termux.app.domain.keys.KeySet
import com.termux.app.domain.keys.KeySetPresets
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bar is a three-page pager (two key grids with independent layouts, plus the writing page) and
 * [ExtraKeysState.textInputVisible] is derived from [ExtraKeysState.page], so the Java-facing
 * contract in com.termux.app.TermuxActivity (get/setTextInputVisible, toolbar hide resetting to the
 * first keys page) keeps working unchanged.
 */
class ExtraKeysStateTest {

    @Test
    fun `defaults to the keys page with no text input`() {
        val state = ExtraKeysState()
        assertEquals(ExtraKeysState.PAGE_KEYS, state.page)
        assertFalse(state.textInputVisible)
        assertTrue(state.handleVisible)
    }

    @Test
    fun `enabling text input selects the writing page`() {
        val state = ExtraKeysState()
        state.textInputVisible = true
        assertEquals(ExtraKeysState.PAGE_WRITING, state.page)
        assertTrue(state.textInputVisible)
    }

    @Test
    fun `second grid keeps its own height alongside the first`() {
        val state = ExtraKeysState()
        state.gridHeightPx = 120
        state.grid2HeightPx = 80
        assertEquals(120, state.gridHeightPx)
        assertEquals(80, state.grid2HeightPx)
    }

    @Test
    fun `disabling text input returns to the keys page`() {
        val state = ExtraKeysState()
        state.textInputVisible = true
        state.textInputVisible = false
        assertEquals(ExtraKeysState.PAGE_KEYS, state.page)
        assertFalse(state.textInputVisible)
    }

    @Test
    fun `the second keys page reports no text input`() {
        val state = ExtraKeysState()
        state.page = ExtraKeysState.PAGE_KEYS_2
        assertFalse(state.textInputVisible)
    }

    @Test
    fun `out-of-range pages are clamped to the valid range`() {
        val state = ExtraKeysState()
        state.page = 99
        assertEquals(ExtraKeysState.PAGE_WRITING, state.page)
        state.page = -1
        assertEquals(ExtraKeysState.PAGE_KEYS, state.page)
    }

    @Test
    fun `collapsing hides the pager regardless of the current page`() {
        for (page in ExtraKeysState.PAGE_KEYS..ExtraKeysState.PAGE_WRITING) {
            assertEquals(
                0.dp,
                extraKeysPageHeight(page, keysVisible = false, gridHeight = 120.dp, grid2Height = 80.dp),
            )
        }
    }

    @Test
    fun `the first keys page uses the first grid height`() {
        assertEquals(
            120.dp,
            extraKeysPageHeight(ExtraKeysState.PAGE_KEYS, keysVisible = true, gridHeight = 120.dp, grid2Height = 80.dp),
        )
    }

    @Test
    fun `the second keys page uses the second grid height`() {
        assertEquals(
            80.dp,
            extraKeysPageHeight(ExtraKeysState.PAGE_KEYS_2, keysVisible = true, gridHeight = 120.dp, grid2Height = 80.dp),
        )
    }

    @Test
    fun `without a second grid height the second keys page follows the first`() {
        assertEquals(
            120.dp,
            extraKeysPageHeight(ExtraKeysState.PAGE_KEYS_2, keysVisible = true, gridHeight = 120.dp),
        )
    }

    @Test
    fun `the writing page uses its own natural height`() {
        assertEquals(
            WritingPageHeight,
            extraKeysPageHeight(ExtraKeysState.PAGE_WRITING, keysVisible = true, gridHeight = 120.dp, grid2Height = 80.dp),
        )
    }

    @Test
    fun `the writing page uses an overridden writing height`() {
        assertEquals(
            72.dp,
            extraKeysPageHeight(
                ExtraKeysState.PAGE_WRITING,
                keysVisible = true,
                gridHeight = 120.dp,
                grid2Height = 80.dp,
                writingPageHeight = 72.dp,
            ),
        )
    }

    @Test
    fun `the writing page stays reachable without a key grid`() {
        assertNotEquals(
            0.dp,
            extraKeysPageHeight(ExtraKeysState.PAGE_WRITING, keysVisible = true, gridHeight = 0.dp),
        )
    }

    @Test
    fun `all presets have unique ids`() {
        val ids = ExtraKeysPage2Presets.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `default preset is the termux default second page layout`() {
        assertEquals(
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2,
            ExtraKeysPage2Presets.jsonFor(ExtraKeysPage2Presets.PRESET_DEFAULT),
        )
        assertEquals(
            KeySetPresets.serializeExtraKeys(KeySet.DEFAULT_PAGE2),
            ExtraKeysPage2Presets.jsonFor(ExtraKeysPage2Presets.PRESET_DEFAULT),
        )
    }

    @Test
    fun `unknown preset ids and null fall back to the default layout`() {
        assertEquals(
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2,
            ExtraKeysPage2Presets.jsonFor("does-not-exist"),
        )
        assertEquals(
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2,
            ExtraKeysPage2Presets.jsonFor(null),
        )
    }

    @Test
    fun `function preset is the F-key layout`() {
        assertEquals(
            "[['F1','F2','F3','F4','F5','F6','F7','F8'], " +
                "['F9','F10','F11','F12','PGUP','PGDN','HOME','END'], " +
                "['ESC','TAB','CTRL','ALT','LEFT','DOWN','UP','RIGHT']]",
            ExtraKeysPage2Presets.jsonFor(ExtraKeysPage2Presets.PRESET_FUNCTION),
        )
    }

    @Test
    fun `every preset stays a populated rectangular grid`() {
        for (preset in ExtraKeysPage2Presets.ALL) {
            assertTrue("preset ${preset.id} has no rows", preset.rows.isNotEmpty())
            val columns = preset.rows.first().size
            assertTrue("preset ${preset.id} has an empty row", columns > 0)
            for (row in preset.rows) {
                assertEquals("preset ${preset.id} is not rectangular", columns, row.size)
            }
        }
    }
}
