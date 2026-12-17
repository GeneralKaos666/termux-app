package com.termux.app.terminal

import android.content.Context
import com.termux.app.ui.ShellChromeState
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.shared.termux.extrakeys.ExtraKeysView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * The chrome wiring rules: the transparency preference lands in the Compose state, and the two
 * key grids are tracked per page so replacing one never drops the other.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class ShellChromeControllerTest {

    @Test
    fun transparencySyncsTheChromeState() {
        val chrome = ShellChromeState()
        var transparency = 42
        val controller = ShellChromeController(chrome, { transparency })

        controller.syncTransparency()
        assertEquals(42, chrome.barTransparencyPercent)

        transparency = 0
        controller.syncTransparency()
        assertEquals(0, chrome.barTransparencyPercent)
    }

    @Test
    fun secondPageReplacesOnlyItsOwnView() {
        val context: Context = RuntimeEnvironment.getApplication()
        val first = ExtraKeysView(context, null)
        val second = ExtraKeysView(context, null)
        val replacement = ExtraKeysView(context, null)
        val controller = ShellChromeController(null, { 0 })

        controller.attach(ExtraKeysState.PAGE_KEYS, first)
        controller.attach(ExtraKeysState.PAGE_KEYS_2, second)
        controller.attach(ExtraKeysState.PAGE_KEYS, replacement)

        assertSame(replacement, controller.viewFor(ExtraKeysState.PAGE_KEYS))
        assertSame(second, controller.viewFor(ExtraKeysState.PAGE_KEYS_2))
        assertEquals(2, controller.views().size)
        assertTrue(controller.views().contains(second))
        assertTrue(controller.views().contains(replacement))

        // Both grids must read one modifier map, or a modifier toggled on one page would not apply
        // on the other.
        assertSame(
            controller.specialButtonsFor(replacement),
            controller.specialButtonsFor(second),
        )

        controller.detach(ExtraKeysState.PAGE_KEYS)
        assertNull(controller.viewFor(ExtraKeysState.PAGE_KEYS))
        assertSame(second, controller.viewFor(ExtraKeysState.PAGE_KEYS_2))
    }

    @Test
    fun stylingAppliesToEveryGridAndSurvivesReplacement() {
        val context: Context = RuntimeEnvironment.getApplication()
        val first = ExtraKeysView(context, null)
        val second = ExtraKeysView(context, null)
        val controller = ShellChromeController(null, { 0 })
        controller.attach(ExtraKeysState.PAGE_KEYS, first)
        controller.attach(ExtraKeysState.PAGE_KEYS_2, second)

        controller.applyStyling(
            buttonTextAllCaps = true,
            keycapVisuals = true,
            keycapStyle = ExtraKeysView.KEYCAP_STYLE_ELEVATED,
        )

        assertEquals(ExtraKeysView.KEYCAP_STYLE_ELEVATED, first.keycapStyle)
        assertEquals(ExtraKeysView.KEYCAP_STYLE_ELEVATED, second.keycapStyle)
        assertTrue(first.keycapVisuals)

        val replacement = ExtraKeysView(context, null)
        controller.attach(ExtraKeysState.PAGE_KEYS, replacement)
        assertEquals(
            "a replaced grid must inherit the styling already in effect",
            ExtraKeysView.KEYCAP_STYLE_ELEVATED,
            replacement.keycapStyle,
        )
    }

    @Test
    fun keycapStyleLandsBeforeTheGridIsRebuilt() {
        val context: Context = RuntimeEnvironment.getApplication()
        var styleAtReload = -1
        val view = object : ExtraKeysView(context, null) {
            override fun reload(info: com.termux.shared.termux.extrakeys.ExtraKeysInfo?, heightPx: Float) {
                styleAtReload = keycapStyle
            }
        }
        val controller = ShellChromeController(null, { 0 })
        controller.attach(ExtraKeysState.PAGE_KEYS, view)

        controller.applyStylingAndReload(
            buttonTextAllCaps = false,
            keycapVisuals = true,
            keycapStyle = ExtraKeysView.KEYCAP_STYLE_ELEVATED,
            info = null,
            infoPage2 = null,
            heightPx = 64f,
        )

        assertEquals(
            "the style must be set before reload(), or the rebuilt keys keep the old look",
            ExtraKeysView.KEYCAP_STYLE_ELEVATED,
            styleAtReload,
        )
    }

    @Test
    fun extraKeysStyleSurvivesReplacement() {
        val context: Context = RuntimeEnvironment.getApplication()
        val first = ExtraKeysView(context, null)
        val controller = ShellChromeController(null, { 0 })
        val keyStyle = com.termux.shared.termux.extrakeys.ExtraKeysStyle.KeyStyle(
            0xFF112233.toInt(),
            0xFF445566.toInt(),
            0xFF778899.toInt(),
            1f,
            false,
            8f,
            14f,
        )
        val style = com.termux.shared.termux.extrakeys.ExtraKeysStyle(keyStyle, null, null, null, null)
        controller.attach(ExtraKeysState.PAGE_KEYS, first)

        controller.applyStyling(
            buttonTextAllCaps = true,
            keycapVisuals = true,
            keycapStyle = ExtraKeysView.KEYCAP_STYLE_FLAT,
            extraKeysStyle = style,
        )
        assertSame(style, first.extraKeysStyle)

        val replacement = ExtraKeysView(context, null)
        controller.attach(ExtraKeysState.PAGE_KEYS, replacement)
        assertSame(style, replacement.extraKeysStyle)
        assertSame(style, first.extraKeysStyle)
    }

    @Test
    fun extraKeysStyleLandsBeforeReload() {
        val context: Context = RuntimeEnvironment.getApplication()
        var styleAtReload: com.termux.shared.termux.extrakeys.ExtraKeysStyle? = null
        val view = object : ExtraKeysView(context, null) {
            override fun reload(info: com.termux.shared.termux.extrakeys.ExtraKeysInfo?, heightPx: Float) {
                styleAtReload = extraKeysStyle
            }
        }
        val controller = ShellChromeController(null, { 0 })
        val keyStyle = com.termux.shared.termux.extrakeys.ExtraKeysStyle.KeyStyle(
            0xFF111111.toInt(),
            0xFF222222.toInt(),
            0xFF333333.toInt(),
            2f,
            true,
            6f,
            15f,
        )
        val style = com.termux.shared.termux.extrakeys.ExtraKeysStyle(keyStyle, null, null, null, null)
        controller.attach(ExtraKeysState.PAGE_KEYS, view)

        controller.applyStylingAndReload(
            buttonTextAllCaps = false,
            keycapVisuals = true,
            keycapStyle = ExtraKeysView.KEYCAP_STYLE_FLAT,
            info = null,
            infoPage2 = null,
            heightPx = 64f,
            extraKeysStyle = style,
        )

        assertSame(
            "the extra-keys style must be set before reload()",
            style,
            styleAtReload,
        )
    }

    @Test
    fun presetChangeIsReportedOnceAndSeedingSuppressesTheFirstComparison() {
        val controller = ShellChromeController(null) { 0 }
        controller.markPresetsApplied("default", "default")

        assertFalse(controller.presetChanged("default", "default"))
        assertTrue(controller.presetChanged("vim", "default"))
        assertFalse(controller.presetChanged("vim", "default"))
        assertTrue(controller.presetChanged("vim", "arrows"))
    }
}
