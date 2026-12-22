package com.termux.app.ui.theme

import com.termux.app.domain.customization.ChromePalette
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedExtraKeysStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.backgroundArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentStylesTest {

    private val palette = ChromePalette(
        background = 0xFF101010.toInt(),
        onBackground = 0xFFF0F0F0.toInt(),
        surface = 0xFF181818.toInt(),
        onSurface = 0xFFE0E0E0.toInt(),
        surfaceVariant = 0xFF202020.toInt(),
        onSurfaceVariant = 0xFFC0C0C0.toInt(),
        surfaceContainerLowest = 0xFF101010.toInt(),
        surfaceContainerLow = 0xFF141414.toInt(),
        surfaceContainer = 0xFF1A1A1A.toInt(),
        surfaceContainerHigh = 0xFF1C1C1C.toInt(),
        surfaceContainerHighest = 0xFF242424.toInt(),
        outlineVariant = 0xFF404040.toInt(),
        primary = 0xFF80A0FF.toInt(),
        onPrimary = 0xFF000000.toInt(),
        primaryContainer = 0xFF304080.toInt(),
        onPrimaryContainer = 0xFFFFFFFF.toInt(),
        secondary = 0xFFC080FF.toInt(),
        onSecondary = 0xFF000000.toInt(),
        secondaryContainer = 0xFF402060.toInt(),
        onSecondaryContainer = 0xFFFFFFFF.toInt(),
        tertiary = 0xFF80FFFF.toInt(),
        onTertiary = 0xFF000000.toInt(),
        error = 0xFFFF8080.toInt(),
        onError = 0xFF000000.toInt(),
        outline = 0xFF808080.toInt(),
    )

    private fun part(
        fill: Int,
        content: Int,
        outline: Int,
        outlineWidthDp: Int = 1,
        transparencyPercent: Int = 0,
        cornerStyle: CornerStyle = CornerStyle.ROUNDED,
        cornerRadiusDp: Int = 8,
        size: Float = 14f,
    ) = ResolvedPartStyle(
        fill = fill,
        content = content,
        outline = outline,
        outlineWidthDp = outlineWidthDp,
        transparencyPercent = transparencyPercent,
        cornerStyle = cornerStyle,
        cornerRadiusDp = cornerRadiusDp,
        size = size,
    )

    private fun resolved(): ResolvedExtraKeysStyle {
        val bar = part(0xFF010101.toInt(), 0xFF020202.toInt(), 0xFF030303.toInt())
        return ResolvedExtraKeysStyle(
            bar = bar,
            keyNormal = part(
                0xFF111111.toInt(), 0xFF121212.toInt(), 0xFF131313.toInt(),
                outlineWidthDp = 2, cornerRadiusDp = 7, size = 13f,
            ),
            keyModifier = part(
                0xFF212121.toInt(), 0xFF222222.toInt(), 0xFF232323.toInt(),
                outlineWidthDp = 3, cornerStyle = CornerStyle.CUT, cornerRadiusDp = 9,
                size = 15f,
            ),
            keyModifierActive = part(
                0xFF313131.toInt(), 0xFF323232.toInt(), 0xFF333333.toInt(),
                outlineWidthDp = 4, cornerStyle = CornerStyle.CUT, cornerRadiusDp = 11,
                size = 16f,
            ),
            keyPressed = part(
                0xFF414141.toInt(), 0xFF424242.toInt(), 0xFF434343.toInt(),
                outlineWidthDp = 1, cornerRadiusDp = 5, size = 17f,
            ),
            keyPopup = part(
                0xFF515151.toInt(), 0xFF525252.toInt(), 0xFF535353.toInt(),
                outlineWidthDp = 0, cornerStyle = CornerStyle.CUT, cornerRadiusDp = 3,
                size = 18f,
            ),
            writingField = part(0xFF616161.toInt(), 0xFF626262.toInt(), 0xFF636363.toInt()),
            snippetChip = part(0xFF717171.toInt(), 0xFF727272.toInt(), 0xFF737373.toInt()),
            pageDots = part(0xFF818181.toInt(), 0xFF828282.toInt(), 0xFF838383.toInt()),
        )
    }

    @Test
    fun `chrome palette maps from color scheme roles`() {
        val mapped = palette.toColorScheme(dark = true).toChromePalette()
        assertEquals(palette, mapped)
    }

    @Test
    fun `background alpha maps transparency 0 and 70 to FF and 4D`() {
        val style = resolved().copy(
            keyNormal = part(0xFF112233.toInt(), 0xFF445566.toInt(), 0xFF778899.toInt(), transparencyPercent = 0),
        )
        val opaque = style.toNativeExtraKeysStyle(
            ExtraKeysStyle(keyNormal = PartStyle(fill = 0xFF112233.toInt())),
        )!!.normalKey!!
        assertEquals(0xFF112233.toInt(), opaque.fillColor)

        val transparentStyle = style.copy(
            keyNormal = part(0xFF112233.toInt(), 0xFF445566.toInt(), 0xFF778899.toInt(), transparencyPercent = 70),
        )
        val transparent = transparentStyle.toNativeExtraKeysStyle(
            ExtraKeysStyle(keyNormal = PartStyle(transparencyPercent = 70)),
        )!!.normalKey!!
        assertEquals(0x4D112233, transparent.fillColor)
        assertEquals(0xFF445566.toInt(), transparent.contentColor)
    }

    @Test
    fun `background alpha maps 100 percent transparency to transparent`() {
        val style = resolved().copy(
            keyNormal = part(0xFF112233.toInt(), 0xFF445566.toInt(), 0xFF778899.toInt(), transparencyPercent = 100),
        )
        val transparent = style.toNativeExtraKeysStyle(
            ExtraKeysStyle(keyNormal = PartStyle(transparencyPercent = 100)),
        )!!.normalKey!!
        assertEquals(0x00112233, transparent.fillColor)
        assertEquals(0xFF445566.toInt(), transparent.contentColor)
    }

    @Test
    fun `native mapper copies every role and cut flag`() {
        val style = resolved()
        val overrides = ExtraKeysStyle(
            keyNormal = PartStyle(fill = 0xFF111111.toInt()),
            keyModifier = PartStyle(fill = 0xFF212121.toInt()),
            keyModifierActive = PartStyle(fill = 0xFF313131.toInt()),
            keyPressed = PartStyle(fill = 0xFF414141.toInt()),
            keyPopup = PartStyle(fill = 0xFF515151.toInt()),
        )

        val native = style.toNativeExtraKeysStyle(overrides)
        assertNotNull(native)

        fun assertRole(
            keyStyle: com.termux.shared.termux.extrakeys.ExtraKeysStyle.KeyStyle?,
            resolved: ResolvedPartStyle,
            cut: Boolean,
        ) {
            assertNotNull(keyStyle)
            assertEquals(resolved.backgroundArgb(), keyStyle!!.fillColor)
            assertEquals(resolved.content, keyStyle.contentColor)
            assertEquals(resolved.outline, keyStyle.outlineColor)
            assertEquals(resolved.outlineWidthDp.toFloat(), keyStyle.outlineWidthDp)
            assertEquals(cut, keyStyle.cutCorners)
            assertEquals(resolved.cornerRadiusDp.toFloat(), keyStyle.cornerRadiusDp)
            assertEquals(resolved.size, keyStyle.textSizeSp)
        }

        assertRole(native!!.normalKey, style.keyNormal, false)
        assertRole(native.modifierKey, style.keyModifier, true)
        assertRole(native.modifierActiveKey, style.keyModifierActive, true)
        assertRole(native.pressedKey, style.keyPressed, false)
        assertRole(native.popupKey, style.keyPopup, true)
    }

    @Test
    fun `native mapper ignores an inapplicable size-only popup override`() {
        val style = resolved()
        assertNull(
            style.toNativeExtraKeysStyle(
                ExtraKeysStyle(keyPopup = PartStyle(size = 18f)),
            ),
        )
    }

    @Test
    fun `native mapper returns null without role overrides and maps every key role from one override`() {
        val style = resolved()
        assertNull(style.toNativeExtraKeysStyle(ExtraKeysStyle()))
        assertNull(style.toNativeExtraKeysStyle(ExtraKeysStyle(bar = PartStyle(fill = 0xFF010203.toInt()))))

        val onlyNormal = style.toNativeExtraKeysStyle(
            ExtraKeysStyle(keyNormal = PartStyle(content = 0xFF000000.toInt())),
        )
        assertNotNull(onlyNormal!!.normalKey)
        assertNotNull(onlyNormal.modifierKey)
        assertNotNull(onlyNormal.modifierActiveKey)
        assertNotNull(onlyNormal.pressedKey)
        assertNotNull(onlyNormal.popupKey)
        assertFalse(onlyNormal.normalKey!!.cutCorners)
        assertTrue(style.toNativeExtraKeysStyle(overrides = ExtraKeysStyle(keyPopup = PartStyle(fill = 1)))!!.popupKey!!.cutCorners)
    }
}
