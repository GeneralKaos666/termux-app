package com.termux.app.ui.studio

import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.google.android.material.button.MaterialButton
import com.termux.R
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysGlyphSet
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.shared.termux.extrakeys.ExtraKeysView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
    fun `empty or unparseable preview page has zero rows`() {
        val emptyPage = ExtraKeysCustomization(page1 = ExtraKeysPage(emptyList()))
        assertEquals(
            "an explicitly empty page must not reserve a phantom row",
            0,
            extraKeysJsonRowCount(
                extraKeysPreviewPageJson(emptyPage, ExtraKeysState.PAGE_KEYS),
            ),
        )
        assertEquals(0, extraKeysJsonRowCount(""))
        assertEquals(0, extraKeysJsonRowCount("not-json"))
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

        extraKeys = ExtraKeysCustomization(page1 = ExtraKeysPage(emptyList()))
        compose.waitForIdle()
        assertEquals(0, state.gridHeightPx)
        assertEquals(rowHeightPx * 2, state.grid2HeightPx)
    }

    @Test
    fun `preview reload renders macro page with display label`() {
        val baseContext = RuntimeEnvironment.getApplication()
        val context = ContextThemeWrapper(
            baseContext,
            R.style.Theme_TermuxApp_DayNight_NoActionBar,
        )
        val palette = ThemePalette.build(
            ChromeThemeSettings(),
            ColorSchemes.TERMUX_DEFAULT.colors,
            true,
        )
        val layout = LayoutSettings()
        val resolved = resolveComponentStyles(palette, layout, ComponentCustomization())
        val extraKeys = ExtraKeysCustomization(
            page1 = ExtraKeysPage(
                listOf(
                    listOf(
                        ExtraKeySpec(
                            "HOME RIGHT",
                            label = "Home",
                            popup = ExtraKeySpec("CTRL d", label = "Exit", isMacro = true),
                            isMacro = true,
                        ),
                    ),
                ),
            ),
        )
        val pageJson = extraKeysPreviewPageJson(extraKeys, ExtraKeysState.PAGE_KEYS)
        assertTrue(pageJson.contains("\"macro\":\"HOME RIGHT\""))
        val view = ExtraKeysView(context, null)
        FrameLayout(context).addView(view)

        reloadPreviewExtraKeys(
            page = ExtraKeysState.PAGE_KEYS,
            view = view,
            extraKeys = extraKeys,
            resolved = resolved,
            layout = layout,
            rowHeightPx = 48f,
            sourceSnapshot = ExtraKeysSourceSnapshot(
                propertyPage1Present = false,
                propertyPage2Present = false,
                presetPage1Selected = false,
                presetPage2Selected = false,
                textAllCaps = false,
                extraKeysDisplayStyle = "none",
            ),
        )
        val button = view.getChildAt(0) as MaterialButton
        assertEquals("Home", button.text.toString())
    }

    @Test
    fun `preview applies app glyph set over property display style`() {
        val baseContext = RuntimeEnvironment.getApplication()
        val context = ContextThemeWrapper(
            baseContext,
            R.style.Theme_TermuxApp_DayNight_NoActionBar,
        )
        val palette = ThemePalette.build(
            ChromeThemeSettings(),
            ColorSchemes.TERMUX_DEFAULT.colors,
            true,
        )
        val layout = LayoutSettings()
        val resolved = resolveComponentStyles(palette, layout, ComponentCustomization())
        val extraKeys = ExtraKeysCustomization(
            glyphSet = ExtraKeysGlyphSet.SYMBOLS,
            page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("UP")))),
        )
        val view = ExtraKeysView(context, null)
        FrameLayout(context).addView(view)

        reloadPreviewExtraKeys(
            page = ExtraKeysState.PAGE_KEYS,
            view = view,
            extraKeys = extraKeys,
            resolved = resolved,
            layout = layout,
            rowHeightPx = 48f,
            sourceSnapshot = ExtraKeysSourceSnapshot(
                propertyPage1Present = false,
                propertyPage2Present = false,
                presetPage1Selected = false,
                presetPage2Selected = false,
                textAllCaps = false,
                extraKeysDisplayStyle = "none",
            ),
        )

        val button = view.getChildAt(0) as MaterialButton
        assertEquals("\u2191", button.text.toString())
    }

    @Test
    fun `preview replays shell all caps and display style properties`() {
        val baseContext = RuntimeEnvironment.getApplication()
        val context = ContextThemeWrapper(
            baseContext,
            R.style.Theme_TermuxApp_DayNight_NoActionBar,
        )
        val palette = ThemePalette.build(
            ChromeThemeSettings(),
            ColorSchemes.TERMUX_DEFAULT.colors,
            true,
        )
        val layout = LayoutSettings()
        val resolved = resolveComponentStyles(palette, layout, ComponentCustomization())
        val extraKeys = ExtraKeysCustomization(
            page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("UP")))),
        )
        val view = ExtraKeysView(context, null)
        FrameLayout(context).addView(view)

        reloadPreviewExtraKeys(
            page = ExtraKeysState.PAGE_KEYS,
            view = view,
            extraKeys = extraKeys,
            resolved = resolved,
            layout = layout,
            rowHeightPx = 48f,
            sourceSnapshot = ExtraKeysSourceSnapshot(
                propertyPage1Present = false,
                propertyPage2Present = false,
                presetPage1Selected = false,
                presetPage2Selected = false,
                textAllCaps = false,
                extraKeysDisplayStyle = "none",
            ),
        )
        val plainButton = view.getChildAt(0) as MaterialButton
        assertFalse(plainButton.isAllCaps)
        assertEquals("UP", plainButton.text.toString())

        reloadPreviewExtraKeys(
            page = ExtraKeysState.PAGE_KEYS,
            view = view,
            extraKeys = extraKeys,
            resolved = resolved,
            layout = layout,
            rowHeightPx = 48f,
            sourceSnapshot = ExtraKeysSourceSnapshot(
                propertyPage1Present = false,
                propertyPage2Present = false,
                presetPage1Selected = false,
                presetPage2Selected = false,
                textAllCaps = true,
                extraKeysDisplayStyle = "arrows-only",
            ),
        )
        val styledButton = view.getChildAt(0) as MaterialButton
        assertTrue(styledButton.isAllCaps)
        assertEquals("↑", styledButton.text.toString())
    }
}

private fun pageOfRows(rows: Int): ExtraKeysPage =
    ExtraKeysPage(List(rows) { listOf(ExtraKeySpec("A")) })
