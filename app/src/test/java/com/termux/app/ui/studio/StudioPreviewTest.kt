package com.termux.app.ui.studio

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.ui.keys.ExtraKeysState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class StudioPreviewTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `preview row count reads draft pages and falls back to default rows`() {
        val oneRow = ExtraKeysCustomization(page1 = pageOfRows(1))
        val threeRows = ExtraKeysCustomization(page1 = pageOfRows(3))
        val fourRows = ExtraKeysCustomization(page1 = pageOfRows(4))
        assertEquals(1, extraKeysJsonRowCount(extraKeysPreviewPageJson(oneRow, ExtraKeysState.PAGE_KEYS)))
        assertEquals(3, extraKeysJsonRowCount(extraKeysPreviewPageJson(threeRows, ExtraKeysState.PAGE_KEYS)))
        assertEquals(4, extraKeysJsonRowCount(extraKeysPreviewPageJson(fourRows, ExtraKeysState.PAGE_KEYS)))
        assertEquals(
            "unset pages keep the default two-row layout",
            2,
            extraKeysJsonRowCount(
                extraKeysPreviewPageJson(ExtraKeysCustomization(), ExtraKeysState.PAGE_KEYS),
            ),
        )
        assertEquals(
            2,
            extraKeysJsonRowCount(
                extraKeysPreviewPageJson(ExtraKeysCustomization(), ExtraKeysState.PAGE_KEYS_2),
            ),
        )
    }

    @Test
    fun `preview grid heights follow draft one three and four row pages`() {
        val rowHeightPx = 40
        var extraKeys by mutableStateOf(
            ExtraKeysCustomization(page1 = pageOfRows(1), page2 = pageOfRows(2)),
        )
        var previewState: ExtraKeysState? = null
        compose.setContent {
            val state = rememberExtraKeysPreviewState(extraKeys, rowHeightPx)
            SideEffect { previewState = state }
        }
        compose.waitForIdle()
        val state = requireNotNull(previewState)
        assertNotNull(state)
        assertEquals(rowHeightPx * 1, state.gridHeightPx)
        assertEquals(rowHeightPx * 2, state.grid2HeightPx)

        extraKeys = extraKeys.copy(page1 = pageOfRows(3), page2 = pageOfRows(4))
        compose.waitForIdle()
        assertEquals(rowHeightPx * 3, state.gridHeightPx)
        assertEquals(rowHeightPx * 4, state.grid2HeightPx)

        extraKeys = extraKeys.copy(page1 = pageOfRows(4))
        compose.waitForIdle()
        assertEquals(rowHeightPx * 4, state.gridHeightPx)
        assertEquals(rowHeightPx * 4, state.grid2HeightPx)

        extraKeys = ExtraKeysCustomization()
        compose.waitForIdle()
        assertEquals(rowHeightPx * 2, state.gridHeightPx)
        assertEquals(rowHeightPx * 2, state.grid2HeightPx)
    }
}

private fun pageOfRows(rows: Int): ExtraKeysPage =
    ExtraKeysPage(List(rows) { listOf(ExtraKeySpec("A")) })
