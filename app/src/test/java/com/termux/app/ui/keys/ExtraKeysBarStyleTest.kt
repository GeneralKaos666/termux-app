package com.termux.app.ui.keys

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.backgroundArgb
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.terminal.LinkAction
import com.termux.app.ui.ChamferCornerShape
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.fillColor
import com.termux.app.ui.hasAnyToken
import com.termux.app.ui.hasOverrideToken
import com.termux.app.ui.onlyIfOverridden
import com.termux.app.ui.partOutlineColor
import com.termux.app.ui.partShape
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.extrakeys.ExtraKeysView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysBarStyleTest {

    @get:Rule
    val compose = createComposeRule()

    private val palette = ThemePalette.build(
        ChromeThemeSettings(),
        ColorSchemes.TERMUX_DEFAULT.colors,
        dark = true,
    )

    private fun stylesFor(custom: ComponentCustomization) =
        resolveComponentStyles(palette, LayoutSettings(), custom)

    private fun hostCallbacks(
        onCreated: (Int, ExtraKeysView) -> Unit = { _, _ -> },
    ) = object : ShellHostCallbacks {
        override fun onSessionSelected(id: Int) {}
        override fun onSessionRename(id: Int) {}
        override fun onSessionClose(id: Int) {}
        override fun onSessionMoved(id: Int, toIndex: Int) {}
        override fun onNewSession() {}
        override fun onNewFloatSession() {}
        override fun onStarterCommand(command: String) {}
        override fun onOpenPalette() {}
        override fun onPaletteAction(action: PaletteAction, payload: String?) {}
        override fun onInsertText(text: String) {}
        override fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView) = onCreated(page, view)
        override fun onExtraKeysViewReleased(page: Int) {}
        override fun onExtraKeysTextSend(text: String) {}
        override fun onSnackbarUndo() {}
        override fun onFirstRunInstall() {}
        override fun onFirstRunSkip() {}
        override fun onLinkAction(action: LinkAction, url: String) {}
    }

    private fun findEditText(view: View): EditText? = when (view) {
        is EditText -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findEditText(view.getChildAt(it)) }
        else -> null
    }

    @Test
    fun `styled page dots apply size and colors to the bar indicator`() {
        val custom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(
                    pageDots = PartStyle(
                        fill = 0xFF112233.toInt(),
                        content = 0xFFAABBCC.toInt(),
                        outline = 0xFF445566.toInt(),
                        size = 8f,
                    ),
                ),
            ),
        )
        val styles = stylesFor(custom)
        val dots = requireNotNull(resolveExtraKeysBarStyles(styles.extraKeys, custom.extraKeys.style).pageDots) {
            "styled page dots must resolve their override"
        }
        assertEquals(8f, dots.size)
        assertEquals(0xFFAABBCC.toInt(), dots.content)
        assertEquals(0xFF445566.toInt(), dots.outline)
        assertEquals("page dots background must stay transparent", 0x00000000, dots.fill)
        assertEquals("page dots must not paint a background", 0, dots.backgroundArgb())

        val state = ExtraKeysState().apply { gridHeightPx = 208 }
        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(base, com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar)
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalComponentCustomization provides custom,
                        LocalResolvedComponentStyles provides styles,
                    ) {
                        ExtraKeysBar(
                            state = state,
                            keysVisible = true,
                            initialText = null,
                            animationsEnabled = false,
                            callbacks = hostCallbacks(),
                            onLeaveWritingPage = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val height = compose.onNodeWithTag(ExtraKeysBarTags.PAGE_DOTS, useUnmergedTree = true).getBoundsInRoot().let {
            (it.bottom - it.top).value
        }
        assertEquals("the interactive page pill is 28dp tall", 28f, height, 0.5f)
    }

    @Test
    fun `styled bar background maps transparency`() {
        val custom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(
                    bar = PartStyle(fill = 0xFF010203.toInt(), transparencyPercent = 70),
                ),
            ),
        )
        val styles = stylesFor(custom)
        assertEquals(0x4D010203, styles.extraKeys.bar.backgroundArgb())
        val applied = resolveExtraKeysBarStyles(styles.extraKeys, custom.extraKeys.style)
        val bar = requireNotNull(applied.bar) { "styled bar must resolve its override" }
        assertEquals(androidx.compose.ui.graphics.Color(0x4D010203), bar.fillColor())
    }

    @Test
    fun `styled bar applies outline shape and transparency`() {
        val custom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(
                    bar = PartStyle(
                        fill = 0xFF010203.toInt(),
                        transparencyPercent = 70,
                        outline = 0xFF445566.toInt(),
                        outlineWidthDp = 2,
                        cornerStyle = CornerStyle.CUT,
                        cornerRadiusDp = 6,
                    ),
                ),
            ),
        )
        val styles = stylesFor(custom)
        val bar = requireNotNull(
            resolveExtraKeysBarStyles(styles.extraKeys, custom.extraKeys.style).bar,
        ) { "styled bar must resolve its override" }
        assertEquals(androidx.compose.ui.graphics.Color(0x4D010203), bar.fillColor())
        assertEquals(androidx.compose.ui.graphics.Color(0xFF445566), bar.partOutlineColor())
        assertEquals(2, bar.outlineWidthDp)
        assertEquals(ChamferCornerShape(6), bar.partShape())
    }

    @Test
    fun `inapplicable bar size token does not flip styling`() {
        val custom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(bar = PartStyle(size = 48f)),
            ),
        )
        val styles = stylesFor(custom)
        val applied = resolveExtraKeysBarStyles(styles.extraKeys, custom.extraKeys.style)
        assertNull(applied.bar)
        assertNull(applied.writingField)
    }

    @Test
    fun `compose bar renders with custom style without changing key creation contract`() {
        var createdPage = -1
        val custom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(
                    bar = PartStyle(fill = 0xFF010203.toInt(), transparencyPercent = 70),
                ),
            ),
        )
        val styles = stylesFor(custom)
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(base, com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar)
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                        LocalComponentCustomization provides custom,
                        LocalResolvedComponentStyles provides styles,
                    ) {
                        ExtraKeysBar(
                            state = state,
                            keysVisible = true,
                            initialText = null,
                            animationsEnabled = false,
                            callbacks = hostCallbacks { page, _ -> createdPage = page },
                            onLeaveWritingPage = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        assertEquals(ExtraKeysState.PAGE_KEYS, createdPage)
    }

    @Test
    fun `only explicitly overridden parts produce Compose styles`() {
        val styles = stylesFor(ComponentCustomization())
        assertFalse(PartStyle().hasAnyToken())
        assertTrue(PartStyle(content = 0xFF000000.toInt()).hasAnyToken())
        assertFalse(PartStyle(size = 16f).hasOverrideToken(ComponentPart.EXTRA_BAR))
        assertFalse(PartStyle(size = 16f).hasOverrideToken(ComponentPart.EXTRA_KEY_POPUP))
        assertTrue(PartStyle(size = 16f).hasOverrideToken(ComponentPart.EXTRA_WRITING_FIELD))
        assertNull(
            styles.extraKeys.bar.onlyIfOverridden(PartStyle(), ComponentPart.EXTRA_BAR),
        )
        assertNull(
            styles.extraKeys.pageDots.onlyIfOverridden(
                PartStyle(fill = 0xFF112233.toInt()),
                ComponentPart.EXTRA_PAGE_DOTS,
            ),
        )
        assertNull(
            styles.extraKeys.bar.onlyIfOverridden(
                PartStyle(size = 16f),
                ComponentPart.EXTRA_BAR,
            ),
        )
        assertNull(
            styles.extraKeys.writingField.onlyIfOverridden(PartStyle(), ComponentPart.EXTRA_WRITING_FIELD),
        )
        assertNotNull(
            styles.extraKeys.bar.onlyIfOverridden(
                PartStyle(fill = 0xFF112233.toInt(), transparencyPercent = 40),
                ComponentPart.EXTRA_BAR,
            ),
        )
    }

    @Test
    fun `styled writing field uses resolved content color and transparent background`() {
        val custom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(
                    writingField = PartStyle(
                        fill = 0xFF112233.toInt(),
                        content = 0xFFAABBCC.toInt(),
                    ),
                ),
            ),
        )
        val styles = stylesFor(custom)
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
        var rootView: View? = null
        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(base, com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar)
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                        LocalComponentCustomization provides custom,
                        LocalResolvedComponentStyles provides styles,
                    ) {
                        val view = LocalView.current
                        SideEffect { rootView = view }
                        Box {
                            ExtraKeysBar(
                                state = state,
                                keysVisible = true,
                                initialText = null,
                                animationsEnabled = false,
                                callbacks = hostCallbacks(),
                                onLeaveWritingPage = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()

        val editText = requireNotNull(findEditText(requireNotNull(rootView))) {
            "writing field EditText was not created"
        }
        assertEquals(0xFFAABBCC.toInt(), editText.currentTextColor)
        val background = editText.background as? ColorDrawable
        assertNotNull("styled writing field must have a transparent background", background)
        assertEquals(AndroidColor.TRANSPARENT, background!!.color)
        val writingField = requireNotNull(
            resolveExtraKeysBarStyles(styles.extraKeys, custom.extraKeys.style).writingField,
        ) { "styled writing field must resolve its override" }
        assertEquals(0xFF112233.toInt(), writingField.fillColor().toArgb())
    }

    @Test
    fun `unoverridden writing field keeps its stock appearance`() {
        val custom = ComponentCustomization()
        val styles = stylesFor(custom)
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
        var rootView: View? = null
        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(base, com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar)
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                        LocalComponentCustomization provides custom,
                        LocalResolvedComponentStyles provides styles,
                    ) {
                        val view = LocalView.current
                        SideEffect { rootView = view }
                        Box {
                            ExtraKeysBar(
                                state = state,
                                keysVisible = true,
                                initialText = null,
                                animationsEnabled = false,
                                callbacks = hostCallbacks(),
                                onLeaveWritingPage = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()

        val editText = requireNotNull(findEditText(requireNotNull(rootView))) {
            "writing field EditText was not created"
        }
        assertEquals(255, AndroidColor.alpha(editText.currentTextColor))
        val background = editText.background as? ColorDrawable
        assertTrue(
            "unstyled writing field must keep its stock background",
            background == null || background.color != AndroidColor.TRANSPARENT,
        )
    }

    @Test
    fun `writing field size 72 expands the writing page and field height`() {
        val custom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(
                    writingField = PartStyle(
                        fill = 0xFF112233.toInt(),
                        content = 0xFFAABBCC.toInt(),
                        size = 72f,
                    ),
                ),
            ),
        )
        val styles = stylesFor(custom)
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            page = ExtraKeysState.PAGE_WRITING
        }
        var rootView: View? = null
        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(base, com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar)
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                        LocalComponentCustomization provides custom,
                        LocalResolvedComponentStyles provides styles,
                    ) {
                        val view = LocalView.current
                        SideEffect { rootView = view }
                        Box {
                            ExtraKeysBar(
                                state = state,
                                keysVisible = true,
                                initialText = null,
                                animationsEnabled = false,
                                callbacks = hostCallbacks(),
                                onLeaveWritingPage = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()

        assertEquals(
            72.dp,
            extraKeysPageHeight(
                ExtraKeysState.PAGE_WRITING,
                keysVisible = true,
                gridHeight = 120.dp,
                writingPageHeight = 72.dp,
            ),
        )
        val view = requireNotNull(rootView)
        val editText = requireNotNull(findEditText(view)) {
            "writing field EditText was not created"
        }
        val expectedPx = 72f * view.resources.displayMetrics.density
        assertTrue(
            "writing field height ${editText.height}px, expected ${expectedPx}px",
            kotlin.math.abs(editText.height - expectedPx) <= 1f,
        )
    }

    @Test
    fun `toggling writing field style preserves draft and keeps the same field focused`() {
        val styledCustom = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(
                    writingField = PartStyle(
                        fill = 0xFF112233.toInt(),
                        content = 0xFFAABBCC.toInt(),
                    ),
                ),
            ),
        )
        val defaultStyles = stylesFor(ComponentCustomization())
        val styledStyles = stylesFor(styledCustom)
        var custom by mutableStateOf(ComponentCustomization())
        var resolvedStyles by mutableStateOf(defaultStyles)
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
        var rootView: View? = null
        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(base, com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar)
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                        LocalComponentCustomization provides custom,
                        LocalResolvedComponentStyles provides resolvedStyles,
                    ) {
                        val view = LocalView.current
                        SideEffect { rootView = view }
                        Box {
                            ExtraKeysBar(
                                state = state,
                                keysVisible = true,
                                initialText = null,
                                animationsEnabled = false,
                                callbacks = hostCallbacks(),
                                onLeaveWritingPage = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()

        val first = requireNotNull(findEditText(requireNotNull(rootView))) {
            "writing field EditText was not created"
        }
        val initialTextColor = first.currentTextColor
        val initialBackground = first.background
        first.setText("draft line")
        assertEquals("draft line", first.text.toString())

        custom = styledCustom
        resolvedStyles = styledStyles
        compose.waitForIdle()

        val styled = requireNotNull(findEditText(requireNotNull(rootView)))
        assertSame("style toggle must not recreate the writing field", first, styled)
        assertEquals("draft line", styled.text.toString())

        // Focus is requested through editTextRef when the writing page settles; if the style
        // toggle cleared the ref, focus would not be requested.
        state.page = ExtraKeysState.PAGE_WRITING
        compose.waitForIdle()
        assertTrue("writing field must stay focusable after style toggle", styled.isFocused)
        assertEquals("draft line", styled.text.toString())

        custom = ComponentCustomization()
        resolvedStyles = defaultStyles
        compose.waitForIdle()

        val unstyled = requireNotNull(findEditText(requireNotNull(rootView)))
        assertSame("clearing the style must not recreate the writing field", first, unstyled)
        assertEquals("draft line", unstyled.text.toString())
        assertEquals(initialTextColor, unstyled.currentTextColor)
        assertSame(initialBackground, unstyled.background)
    }
}
