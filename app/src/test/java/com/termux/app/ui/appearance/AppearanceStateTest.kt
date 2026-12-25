package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.CursorBlink
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.colorLabel
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.customization.component.ValidationKind
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEventGlyphSet
import com.termux.app.domain.customization.statusindicator.StatusIndicatorIconGlyph
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private class StateAppearancePreferences : AppearancePreferences {
    var fontSizeValue = 14
    override fun getFontSize(): Int = fontSizeValue
    override fun setFontSize(size: Int) { fontSizeValue = size }
    override fun getCursorStyleOverride(): Int? = null
    override fun getDefaultCursorStyle(): Int? = null
    override fun setCursorStyle(style: Int?) = Unit
    override fun getCursorBlinkRateOverride(): Int? = null
    override fun setCursorBlinkRate(rate: Int?) = Unit
    override fun getLigatures(): Boolean = true
    override fun setLigatures(enabled: Boolean) = Unit
}

class AppearanceStateTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun appearance(
        foreground: Int = 0xffffffff.toInt(),
        fontPath: String? = null,
        fontSize: Int = 14,
        cursorStyle: CursorStyle? = CursorStyle.BLOCK,
        cursorBlinkRate: Int? = 0,
        ligatures: Boolean = true,
    ) = TerminalAppearance(
        colors = TerminalColorSet(
            foreground = foreground,
            background = 0xff000000.toInt(),
            cursor = 0xffffffff.toInt(),
            ansi = List(256) { it },
        ),
        fontPath = fontPath,
        fontSize = fontSize,
        cursorStyle = cursorStyle,
        cursorBlinkRate = cursorBlinkRate,
        ligatures = ligatures,
    )

    private fun display(transparency: Int = 30) = DisplaySettings(
        mode = "solid",
        imagePresent = false,
        dim = 60,
        blur = 0,
        opacity = 100,
        marginEnabled = false,
        linkActionSheet = true,
        interfaceTransparency = transparency,
    )

    private fun snapshot(terminal: TerminalAppearance = appearance()) = AppearanceSnapshot(
        terminal = terminal,
        display = display(),
        chrome = ChromeThemeSettings(),
        layout = LayoutSettings(),
        components = ComponentCustomization(),
    )

    private fun state(terminal: TerminalAppearance = appearance()) = AppearanceState(snapshot(terminal))

    @Test
    fun `initial snapshot is applied and clean`() {
        val state = state()
        assertEquals(state.applied.terminal, state.draft)
        assertEquals(state.applied.display, state.display)
        assertEquals(state.applied.chrome, state.chrome)
        assertEquals(state.applied.layout, state.layout)
        assertFalse(state.isDirty)
    }

    @Test
    fun `changed section count follows distinct edits and clears on discard`() {
        val state = state()
        state.setForeground(0xff112233.toInt())
        state.chrome = state.chrome.copy(accent = 0xff00ff00.toInt())
        state.layout = state.layout.copy(cornerRadiusDp = 4)
        state.display = state.display.copy(dim = 10)
        state.statusIndicator = state.statusIndicator.copy(enabled = false)

        assertEquals(6, state.changedSectionCount())
        state.discard()
        assertEquals(0, state.changedSectionCount())
    }

    @Test
    fun `colors count scheme and custom colour sections separately`() {
        val state = state()
        state.setForeground(0xff112233.toInt())

        assertEquals(2, state.changedSectionCount())
        assertTrue(state.isDirty)
    }

    @Test
    fun `derived cursor flag counts in the colors section`() {
        val state = state(appearance().copy(cursorIsDerived = true))
        state.setCursorColor(state.draft.colors.cursor)
        state.chrome = state.chrome.copy(accent = 0xff00ff00.toInt())

        assertEquals(2, state.changedSectionCount())
    }

    @Test
    fun `visible session actions count in the session bar layout section`() {
        val state = state()
        state.layout = state.layout.copy(visibleSessionActions = listOf(SessionAction.FLOAT))
        state.chrome = state.chrome.copy(accent = 0xff00ff00.toInt())

        assertEquals(2, state.changedSectionCount())

        state.discard()
        state.layout = state.layout.copy(
            visibleSessionActions = listOf(SessionAction.PALETTE),
            sessionBarPlacement = SessionBarPlacement.BOTTOM,
        )
        state.chrome = state.chrome.copy(accent = 0xff00ff00.toInt())
        assertEquals("session bar settings share one section", 2, state.changedSectionCount())
    }

    @Test
    fun `status glyph choices each count as a changed section`() {
        val state = state()
        state.statusIndicator = state.statusIndicator.copy(
            iconGlyph = StatusIndicatorIconGlyph.BELL,
        )
        assertEquals(1, state.changedSectionCount())

        state.discard()
        state.statusIndicator = state.statusIndicator.copy(
            eventGlyphSet = StatusIndicatorEventGlyphSet.ALTERNATE,
        )
        assertEquals(1, state.changedSectionCount())

        state.discard()
        state.statusIndicator = state.statusIndicator.copy(
            iconGlyph = StatusIndicatorIconGlyph.PROMPT,
            eventGlyphSet = StatusIndicatorEventGlyphSet.ALTERNATE,
        )
        assertEquals(1, state.changedSectionCount())
        assertTrue(state.isDirty)
    }

    @Test
    fun `section count matches distinct changed sections in a combined edit`() {
        val state = state()
        state.setForeground(0xff112233.toInt())
        state.setFontSize(20)
        state.statusIndicator = state.statusIndicator.copy(
            iconGlyph = StatusIndicatorIconGlyph.HASH,
            eventGlyphSet = StatusIndicatorEventGlyphSet.ALTERNATE,
        )

        assertEquals(4, state.changedSectionCount())
        assertTrue(state.isDirty)
    }

    @Test
    fun `edits in every section mark one shared draft dirty`() {
        val state = state()
        state.setForeground(0xff112233.toInt())
        state.display = state.display.copy(interfaceTransparency = 70)
        state.chrome = state.chrome.copy(accent = 0xff00ff00.toInt())
        state.layout = state.layout.copy(cornerRadiusDp = 4)
        assertTrue(state.isDirty)
        assertEquals(0xff112233.toInt(), state.draft.colors.foreground)
        assertEquals(70, state.display.interfaceTransparency)
        assertEquals(0xff00ff00.toInt(), state.chrome.accent)
        assertEquals(4, state.layout.cornerRadiusDp)
    }

    @Test
    fun `discard restores all four draft sections from applied`() {
        val state = state()
        state.setForeground(1)
        state.display = state.display.copy(dim = 10)
        state.chrome = state.chrome.copy(accent = 2)
        state.layout = state.layout.copy(cornerRadiusDp = 3)
        state.stagePendingFont(null)
        state.markRemoveInstalledFont(true)
        state.stagePendingBackgroundImage(null)
        state.markRemoveBackgroundImagePending(true)
        state.discard()
        assertEquals(state.applied.terminal, state.draft)
        assertEquals(state.applied.display, state.display)
        assertEquals(state.applied.chrome, state.chrome)
        assertEquals(state.applied.layout, state.layout)
        assertFalse(state.isDirty)
        assertNull(state.pendingFontSource)
        assertFalse(state.removeInstalledFont)
        assertNull(state.pendingBackgroundImage)
        assertFalse(state.removeBackgroundImagePending)
    }

    @Test
    fun `pending font and background flags count as dirty`() {
        val state = state()
        state.stagePendingFont(File("/tmp/a.ttf"))
        assertTrue(state.isDirty)
        state.stagePendingFont(null)
        assertFalse(state.isDirty)
        state.markRemoveInstalledFont(true)
        assertTrue(state.isDirty)
        state.markRemoveInstalledFont(false)
        assertFalse(state.isDirty)
        state.stagePendingBackgroundImage(File("/tmp/a.jpg"))
        assertTrue(state.isDirty)
        state.stagePendingBackgroundImage(null)
        assertFalse(state.isDirty)
        state.markRemoveBackgroundImagePending(true)
        assertTrue(state.isDirty)
        state.markRemoveBackgroundImagePending(false)
        assertFalse(state.isDirty)
    }

    @Test
    fun `publishApplied keeps a later edit dirty when keepDraft is true`() {
        val state = state()
        state.setForeground(1)
        val committed = state.snapshot().copy(
            terminal = state.draft.copy(colors = state.draft.colors.copy(foreground = 1)),
        )
        state.setFontSize(30)
        state.publishApplied(committed, keepDraft = true)
        assertTrue(state.isDirty)
        assertEquals(30, state.draft.fontSize)
        assertEquals(1, state.applied.terminal.colors.foreground)
        assertNull(state.pendingFontSource)
        assertFalse(state.removeInstalledFont)
    }

    @Test
    fun `publishApplied without keepDraft clears dirty and copies applied`() {
        val state = state()
        state.setFontSize(30)
        val committed = state.snapshot()
        state.publishApplied(committed, keepDraft = false)
        assertFalse(state.isDirty)
        assertEquals(30, state.draft.fontSize)
    }

    @Test
    fun `reset colours and cursor stages defaults without touching font or other sections`() {
        val terminal = appearance(
            fontPath = "/tmp/my.ttf",
            fontSize = 22,
            cursorStyle = CursorStyle.BAR,
            cursorBlinkRate = 500,
        )
        val state = state(terminal)
        state.setBackground(0xffffffff.toInt())
        state.setAnsiColor(3, 0xff00ff00.toInt())
        state.display = state.display.copy(dim = 10)
        state.chrome = state.chrome.copy(accent = 1)
        state.layout = state.layout.copy(cornerRadiusDp = 2)

        state.resetColoursAndCursor()

        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors, state.draft.colors)
        assertNull(state.draft.cursorStyle)
        assertNull(state.draft.cursorBlinkRate)
        assertEquals("/tmp/my.ttf", state.draft.fontPath)
        assertEquals(22, state.draft.fontSize)
        assertEquals(10, state.display.dim)
        assertEquals(1, state.chrome.accent)
        assertEquals(2, state.layout.cornerRadiusDp)
        assertTrue(state.isDirty)
    }

    @Test
    fun `reset app theme resets chrome and transparency only`() {
        val state = state()
        state.chrome = ChromeThemeSettings(accent = 0xff123456.toInt())
        state.display = state.display.copy(interfaceTransparency = 80, dim = 20)
        state.layout = state.layout.copy(cornerRadiusDp = 2)
        state.setForeground(0xff112233.toInt())

        state.resetAppTheme()

        assertEquals(ChromeThemeSettings(), state.chrome)
        assertEquals(30, state.display.interfaceTransparency)
        assertEquals(20, state.display.dim)
        assertEquals(2, state.layout.cornerRadiusDp)
        assertEquals(0xff112233.toInt(), state.draft.colors.foreground)
        assertTrue(state.isDirty)
    }

    @Test
    fun `extra-keys chevron stages in the draft and restores on discard or layout reset`() {
        val state = state()
        state.showExtraKeysHandle = false
        assertTrue(state.isDirty)
        assertFalse(state.snapshot().showExtraKeysHandle)

        state.discard()
        assertFalse(state.isDirty)
        assertTrue(state.showExtraKeysHandle)

        state.showExtraKeysHandle = false
        state.resetLayout()
        assertTrue(state.showExtraKeysHandle)
        assertFalse(state.isDirty)
    }

    @Test
    fun `initial snapshot carries a stored hidden chevron into a clean state`() {
        val state = AppearanceState(snapshot().copy(showExtraKeysHandle = false))

        assertFalse(state.showExtraKeysHandle)
        assertFalse(state.isDirty)
    }

    @Test
    fun `reset layout resets layout values only`() {
        val state = state()
        state.layout = state.layout.copy(cornerRadiusDp = 2, marginVerticalDp = 10)
        state.display = state.display.copy(dim = 20)
        state.chrome = state.chrome.copy(accent = 1)
        state.setForeground(0xff112233.toInt())

        state.resetLayout()

        assertEquals(LayoutSettings(), state.layout)
        assertEquals(20, state.display.dim)
        assertEquals(1, state.chrome.accent)
        assertEquals(0xff112233.toInt(), state.draft.colors.foreground)
        assertTrue(state.isDirty)
    }

    @Test
    fun `setImagePresent updates applied and matching draft`() {
        val state = AppearanceState(
            snapshot().copy(display = display().copy(mode = "image", imagePath = "/tmp/bg.jpg", imagePresent = true)),
        )
        state.setImagePresent(false)
        assertFalse(state.display.imagePresent)
        assertFalse(state.isDirty)
    }

    @Test
    fun `background change updates derived cursor`() {
        val state = state(appearance().copy(cursorIsDerived = true))
        state.setBackground(0xffffffff.toInt())
        assertEquals(0xff000000.toInt(), state.draft.colors.cursor)
        assertTrue(state.draft.cursorIsDerived)
    }

    @Test
    fun `background change updates derived cursor and write removes cursor key`() {
        val colorsFile = File(folder.root, "colors.properties").apply {
            writeText("background=#000000\n")
        }
        val fontFile = File(folder.root, "font.ttf")
        val store = AppearanceStore(colorsFile, fontFile, StateAppearancePreferences())
        val state = AppearanceState(snapshot(terminal = store.read()))
        assertTrue(state.draft.cursorIsDerived)

        state.setBackground(0xffffffff.toInt())
        store.write(state.draft)

        assertEquals(0xff000000.toInt(), state.draft.colors.cursor)
        assertFalse(colorsFile.readText().contains("cursor="))
    }

    @Test
    fun `explicit cursor survives background change`() {
        val state = state(appearance().copy(cursorIsDerived = true))
        state.setCursorColor(0xff123456.toInt())
        assertFalse(state.draft.cursorIsDerived)

        state.setBackground(0xffffffff.toInt())

        assertEquals(0xff123456.toInt(), state.draft.colors.cursor)
        assertFalse(state.draft.cursorIsDerived)
    }

    @Test
    fun `light background produces dark derived cursor and dark background produces light derived cursor`() {
        val state = state(appearance().copy(cursorIsDerived = true))

        state.setBackground(0xffffffff.toInt())
        assertEquals(0xff000000.toInt(), state.draft.colors.cursor)

        state.setBackground(0xff000000.toInt())
        assertEquals(0xffffffff.toInt(), state.draft.colors.cursor)
    }

    @Test
    fun `set colors marks a supplied scheme cursor explicit`() {
        val state = state(appearance().copy(cursorIsDerived = true))
        state.setColors(ColorSchemes.TERMUX_DEFAULT.colors)
        assertFalse(state.draft.cursorIsDerived)
    }

    @Test
    fun `set ansi color replaces only the addressed index`() {
        val state = state()
        state.setAnsiColor(5, 0xff00ff00.toInt())
        state.setAnsiColor(200, 0xff00ff00.toInt())
        assertEquals(0xff00ff00.toInt(), state.draft.colors.ansi[5])
        assertEquals(0xff00ff00.toInt(), state.draft.colors.ansi[200])
        assertEquals(4, state.draft.colors.ansi[4])
        assertEquals(INDEXED_COLOR_COUNT, state.draft.colors.ansi.size)
    }

    @Test
    fun `set ansi color rejects an out of range index`() {
        val state = state()
        assertThrows(IllegalArgumentException::class.java) { state.setAnsiColor(256, 0xff000000.toInt()) }
        assertThrows(IllegalArgumentException::class.java) { state.setAnsiColor(-1, 0xff000000.toInt()) }
    }

    @Test
    fun `a color set requires exactly two hundred fifty six indexed colors`() {
        assertThrows(IllegalArgumentException::class.java) {
            TerminalColorSet(0xff000000.toInt(), 0xff000000.toInt(), 0xff000000.toInt(), List(255) { 0 })
        }
    }

    @Test
    fun `color label names the ANSI colours and RGB cube and grayscale`() {
        assertEquals("ANSI 0 · Black", colorLabel(0))
        assertEquals("ANSI 15 · Bright White", colorLabel(15))
        assertEquals("RGB cube · red=0 green=0 blue=0", colorLabel(16))
        assertEquals("Grayscale · step 24 of 24", colorLabel(255))
    }

    @Test
    fun `cursor style maps engine values and blink rate is sanitized`() {
        assertEquals(CursorStyle.BLOCK, CursorStyle.fromValue(0))
        assertEquals(CursorStyle.BAR, CursorStyle.fromValue(2))
        assertEquals(CursorStyle.HOLLOW_BLOCK, CursorStyle.fromValue(3))
        assertEquals(CursorStyle.DOUBLE_UNDERLINE, CursorStyle.fromValue(4))
        assertEquals(CursorStyle.HOLLOW_BAR, CursorStyle.fromValue(5))
        assertEquals(CursorStyle.BLOCK, CursorStyle.fromValue(null))
        assertEquals(0, CursorBlink.sanitize(99))
        assertEquals(600, CursorBlink.sanitize(600))
    }

    @Test
    fun `setting a blink rate outside the engine range disables blinking`() {
        val state = state()
        state.setCursorBlinkRate(50)
        assertEquals(0, state.draft.cursorBlinkRate)
        state.setCursorBlinkRate(600)
        assertEquals(600, state.draft.cursorBlinkRate)
    }

    @Test
    fun `busy flag tracks in flight disk work`() {
        val state = state()
        assertFalse(state.busy)
        state.markBusy(true)
        assertTrue(state.busy)
        state.markBusy(false)
        assertFalse(state.busy)
    }

    @Test
    fun `apply phase tracks saving and failure then clears on publish or discard`() {
        val state = state()
        assertEquals(ApplyPhase.IDLE, state.applyPhase)
        state.markApplySaving()
        assertEquals(ApplyPhase.SAVING, state.applyPhase)
        state.markApplyFailed()
        assertEquals(ApplyPhase.FAILED, state.applyPhase)
        state.markApplyFailed()
        state.discard()
        assertEquals(ApplyPhase.IDLE, state.applyPhase)
        state.markApplyFailed()
        state.publishApplied(state.applied, keepDraft = false)
        assertEquals(ApplyPhase.IDLE, state.applyPhase)
    }

    @Test
    fun `component validation alert records each request and clears on discard`() {
        val state = state()
        val issues = listOf(
            ValidationIssue("extraKeys.page1.row.0.key.0", ValidationKind.EMPTY_KEY_VALUE),
            ValidationIssue("extraKeys.page1", ValidationKind.EMPTY_ROW),
        )
        assertNull(state.componentValidationAlert)

        state.markComponentValidationIssues(issues)
        val first = state.componentValidationAlert
        assertTrue(first != null)
        assertEquals("extraKeys.page1.row.0.key.0", first!!.firstPath)
        assertEquals(2, first.issueCount)

        state.markComponentValidationIssues(issues)
        assertTrue(state.componentValidationAlert!!.requestId > first.requestId)

        state.discard()
        assertNull(state.componentValidationAlert)
    }

    @Test
    fun `component edits share the draft dirty state and discard restores them`() {
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
            ),
        )
        val state = AppearanceState(snapshot().copy(components = saved))

        state.studio.update {
            it.copy(extraKeys = it.extraKeys.copy(page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("B"))))))
        }
        assertTrue(state.isDirty)
        assertEquals("B", state.snapshot().components.extraKeys.page1!!.rows.single().single().value)

        state.discard()
        assertFalse(state.isDirty)
        assertEquals("A", state.studio.draft.extraKeys.page1!!.rows.single().single().value)
    }

    @Test
    fun `component resets stage defaults and register cleared pages`() {
        val saved = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))),
                page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("B")))),
            ),
        )
        val state = AppearanceState(snapshot().copy(components = saved))

        state.resetExtraKeys()
        assertTrue(state.isDirty)
        assertNull(state.studio.draft.extraKeys.page1)
        assertNull(state.studio.draft.extraKeys.page2)
        assertEquals(setOf(1, 2), state.studio.explicitlyClearedExtraKeysPages)

        state.resetSessionBar()
        assertTrue(state.studio.draft.sessionBar.controls != null)
    }

    @Test
    fun `publishApplied preserves newer pending assets and rewrites consumed draft paths`() {
        val committed = snapshot().copy(
            terminal = snapshot().terminal.copy(fontPath = "/installed/font.ttf", fontSize = 20),
            display = snapshot().display.copy(imagePath = "/installed/bg.jpg", imagePresent = true),
        )
        val consumedFont = File("/tmp/cand.ttf")
        val consumedBg = File("/tmp/cand.jpg")
        val state = state()
        state.stagePendingFont(consumedFont)
        state.setFontPath(consumedFont.path)
        state.stagePendingBackgroundImage(consumedBg)
        state.display = state.display.copy(
            mode = "image",
            imagePath = consumedBg.path,
            imagePresent = true,
        )
        state.setFontSize(30)

        state.publishApplied(
            committed,
            keepDraft = true,
            consumed = AppearanceConsumed(fontSource = consumedFont, backgroundImage = consumedBg),
        )

        assertNull(state.pendingFontSource)
        assertNull(state.pendingBackgroundImage)
        assertEquals("/installed/font.ttf", state.draft.fontPath)
        assertEquals("/installed/bg.jpg", state.display.imagePath)
        assertEquals(30, state.draft.fontSize)
        assertTrue(state.isDirty)
    }

    @Test
    fun `publishApplied preserves a new candidate staged during apply`() {
        val old = File("/tmp/old.ttf")
        val newer = File("/tmp/newer.ttf")
        val state = state()
        state.stagePendingFont(old)
        state.stagePendingFont(newer)
        state.publishApplied(
            snapshot(),
            keepDraft = true,
            consumed = AppearanceConsumed(fontSource = old),
        )
        assertEquals(newer, state.pendingFontSource)
        assertTrue(state.isDirty)
    }

    @Test
    fun `cleared page edit during apply stays dirty and applies on the next pass`() {
        val state = state()
        val captured = state.snapshot()
        val consumed = AppearanceConsumed(clearedExtraKeysPages = emptySet())
        state.studio.clearExtraKeysPage(1)

        assertTrue(state.hasDraftChangedSince(captured, consumed))
        state.publishApplied(captured, keepDraft = true, consumed = consumed)
        assertTrue(state.isDirty)
        assertEquals(setOf(1), state.studio.explicitlyClearedExtraKeysPages)

        val committed = captured.copy(components = state.studio.materialize(state.layout))
        val nextConsumed = AppearanceConsumed(clearedExtraKeysPages = setOf(1))
        state.publishApplied(committed, keepDraft = false, consumed = nextConsumed)
        assertFalse(state.isDirty)
    }

    @Test
    fun `editing status indicator marks dirty and discard restores applied`() {
        val state = AppearanceState(snapshot().copy(statusIndicator = StatusIndicatorSettings(template = "A")))
        assertFalse(state.isDirty)

        state.statusIndicator = state.statusIndicator.copy(template = "B")
        assertTrue(state.isDirty)
        assertEquals("B", state.snapshot().statusIndicator.template)

        state.discard()
        assertEquals("A", state.statusIndicator.template)
        assertFalse(state.isDirty)
    }

    @Test
    fun `resetLayout does not change status indicator`() {
        val state = AppearanceState(snapshot().copy(statusIndicator = StatusIndicatorSettings(template = "A")))
        state.layout = state.layout.copy(cornerRadiusDp = 2)
        state.statusIndicator = state.statusIndicator.copy(template = "B")

        state.resetLayout()

        assertEquals("B", state.statusIndicator.template)
        assertEquals(LayoutSettings(), state.layout)
    }

    @Test
    fun `resetStatusIndicator resets only status indicator`() {
        val state = AppearanceState(
            snapshot().copy(statusIndicator = StatusIndicatorSettings(template = "A", durationMs = 3000)),
        )
        state.layout = state.layout.copy(cornerRadiusDp = 2)
        state.chrome = state.chrome.copy(accent = 1)
        state.statusIndicator = state.statusIndicator.copy(template = "B")

        state.resetStatusIndicator()

        assertEquals(StatusIndicatorSettings(), state.statusIndicator)
        assertEquals(2, state.layout.cornerRadiusDp)
        assertEquals(1, state.chrome.accent)
        assertTrue(state.isDirty)
    }

    @Test
    fun `publishApplied copies status indicator only when keepDraft is false`() {
        val state = AppearanceState(
            snapshot().copy(statusIndicator = StatusIndicatorSettings(template = "APPLIED")),
        )
        state.statusIndicator = state.statusIndicator.copy(template = "DRAFT")
        val committed = state.snapshot().copy(statusIndicator = StatusIndicatorSettings(template = "COMMITTED"))

        state.publishApplied(committed, keepDraft = true)
        assertEquals("DRAFT", state.statusIndicator.template)
        assertEquals("COMMITTED", state.applied.statusIndicator.template)
        assertTrue(state.isDirty)

        state.publishApplied(committed, keepDraft = false)
        assertEquals("COMMITTED", state.statusIndicator.template)
        assertFalse(state.isDirty)
    }

    @Test
    fun `publishApplied updates component saved baseline with keepDraft`() {
        val state = state()
        state.studio.update {
            it.copy(extraKeys = it.extraKeys.copy(page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A"))))))
        }
        val clean = state.studio.materialize(state.layout)
        val committed = state.snapshot().copy(components = clean)
        state.studio.update {
            it.copy(extraKeys = it.extraKeys.copy(page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("B"))))))
        }
        state.publishApplied(committed, keepDraft = true)
        assertTrue(state.isDirty)
        assertEquals("A", state.studio.saved.extraKeys.page1!!.rows.single().single().value)
        assertEquals("B", state.studio.draft.extraKeys.page2!!.rows.single().single().value)
    }

    @Test
    fun `missing display preferences use the shared margin default`() {
        assertTrue(readDisplaySettings(null).marginEnabled)
    }
}
