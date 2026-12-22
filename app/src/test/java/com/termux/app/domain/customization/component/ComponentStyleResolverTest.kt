package com.termux.app.domain.customization.component

import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentStyleResolverTest {
    private val palette = ThemePalette.build(
        ChromeThemeSettings(),
        ColorSchemes.TERMUX_DEFAULT.colors,
        true,
    )

    @Test fun `null tokens inherit palette and layout values`() {
        val layout = LayoutSettings(cornerStyle = CornerStyle.CUT, cornerRadiusDp = 7, cornerTransparencyPercent = 40)
        val resolved = resolveComponentStyles(palette, layout, ComponentCustomization())
        assertEquals(CornerStyle.CUT, resolved.sessionBar.bar.cornerStyle)
        assertEquals(7, resolved.sessionBar.bar.cornerRadiusDp)
        assertEquals(40, resolved.sessionBar.bar.transparencyPercent)
        assertEquals(48f, resolved.sessionBar.bar.size)
        assertEquals(palette.surface, resolved.sessionBar.bar.fill)
    }

    @Test fun `component override wins per token while other tokens inherit`() {
        val style = SessionBarStyle(tabActive = PartStyle(fill = 0xFF112233.toInt(), cornerRadiusDp = 3))
        val resolved = resolveComponentStyles(
            palette,
            LayoutSettings(cornerRadiusDp = 20),
            ComponentCustomization(sessionBar = SessionBarCustomization(style = style)),
        )
        assertEquals(0xFF112233.toInt(), resolved.sessionBar.tabActive.fill)
        assertEquals(3, resolved.sessionBar.tabActive.cornerRadiusDp)
        assertEquals(20, resolved.sessionBar.tabInactive.cornerRadiusDp)
    }

    @Test fun `control override layers over its base part`() {
        val base = ResolvedPartStyle(1, 2, 3, 1, 0, CornerStyle.ROUNDED, 24, 24f)
        val out = resolveControlStyle(base, PartStyle(fill = 0xFF00FF00.toInt()))
        assertEquals(0xFF00FF00.toInt(), out.fill)
        assertEquals(base.content, out.content)
    }

    @Test fun `background alpha follows transparency percent`() {
        val part = ResolvedPartStyle(0xFF102030.toInt(), 0, 0, 0, 70, CornerStyle.ROUNDED, 0, 0f)
        assertEquals(0x4D102030, part.backgroundArgb())
        val fullyTransparent = part.copy(transparencyPercent = 100)
        assertEquals(0x00102030, fullyTransparent.backgroundArgb())
    }

    @Test fun `background alpha preserves transparent fill`() {
        val transparent = ResolvedPartStyle(0x00000000, 0, 0, 0, 0, CornerStyle.ROUNDED, 0, 0f)
        assertEquals(0, transparent.backgroundArgb())
        val partial = ResolvedPartStyle(0x80102030.toInt(), 0, 0, 0, 50, CornerStyle.ROUNDED, 0, 0f)
        assertEquals(0x40102030, partial.backgroundArgb())
    }

    @Test fun `session bar parts inherit documented renderer roles and sizes`() {
        val custom = ComponentCustomization()
        val resolved = resolveComponentStyles(palette, LayoutSettings(), custom)
        val bar = resolved.sessionBar

        assertEquals(palette.surface, bar.bar.fill)
        assertEquals(palette.surfaceVariant, bar.collapse.fill)
        assertEquals(palette.onSurfaceVariant, bar.collapse.content)
        assertEquals(palette.surfaceVariant, bar.newSession.fill)
        assertEquals(palette.onSurfaceVariant, bar.actionButton.content)
        assertEquals(palette.secondaryContainer, bar.tabActive.fill)
        assertEquals(palette.onSecondaryContainer, bar.tabActive.content)
        assertEquals(0x00000000, bar.tabInactive.fill)
        assertEquals(palette.onSurfaceVariant, bar.tabInactive.content)
        assertEquals(palette.onSurfaceVariant, bar.indicator.fill)
        assertEquals(palette.outlineVariant, bar.bar.outline)
        assertEquals(1, bar.bar.outlineWidthDp)
        assertEquals(24f, bar.collapse.size)
        assertEquals(12f, bar.tabActive.size)
        assertEquals(12f, bar.tabInactive.size)
        assertEquals(1f, bar.indicator.size)
    }

    @Test fun `extra keys inherit theme roles keycap radius and scale defaults`() {
        val layout = LayoutSettings(
            cornerStyle = CornerStyle.CUT,
            cornerRadiusDp = 16,
            cornerTransparencyPercent = 25,
            outlineColor = 0xFF405060.toInt(),
            extraKeysScalePercent = 120,
        )
        val resolved = resolveComponentStyles(palette, layout, ComponentCustomization()).extraKeys

        assertEquals(palette.surface, resolved.bar.fill)
        assertEquals(palette.onSurface, resolved.keyNormal.content)
        assertEquals(0xFF405060.toInt(), resolved.keyNormal.outline)
        assertEquals(CornerStyle.CUT, resolved.keyNormal.cornerStyle)
        assertEquals(16, resolved.keyModifier.cornerRadiusDp)
        assertEquals(25, resolved.keyPressed.transparencyPercent)
        assertEquals(14f, resolved.keyNormal.size)
        assertEquals(14f, resolved.keyModifier.size)
        assertEquals(14f, resolved.keyModifierActive.size)
        assertEquals(14f, resolved.keyPressed.size)
        assertEquals(56f, resolved.writingField.size)
        assertEquals(14f, resolved.snippetChip.size)
        for (key in listOf(resolved.keyNormal, resolved.keyModifier, resolved.keyPressed, resolved.keyPopup)) {
            assertTrue(key.size >= 10f && key.size <= 20f)
        }
    }

    @Test fun `extra keys style overrides inherit per token and sanitize values`() {
        val style = ExtraKeysStyle(
            keyNormal = PartStyle(fill = 0xFF010203.toInt(), transparencyPercent = 99, size = 99f),
            writingField = PartStyle(cornerRadiusDp = 200),
        )
        val resolved = resolveComponentStyles(
            palette,
            LayoutSettings(cornerRadiusDp = 12),
            ComponentCustomization(extraKeys = ExtraKeysCustomization(style = style)),
        ).extraKeys

        assertEquals(0xFF010203.toInt(), resolved.keyNormal.fill)
        assertEquals(99, resolved.keyNormal.transparencyPercent)
        assertEquals(20f, resolved.keyNormal.size)
        assertEquals(palette.onSurface, resolved.keyNormal.content)
        assertEquals(24, resolved.writingField.cornerRadiusDp)
        assertEquals(12, resolved.keyModifier.cornerRadiusDp)
        assertEquals(palette.surface, resolved.writingField.fill)
    }

    @Test fun `modifier roles inherit normal key style until overridden`() {
        val style = ExtraKeysStyle(
            keyNormal = PartStyle(transparencyPercent = 70, cornerRadiusDp = 10),
            keyModifier = PartStyle(outlineWidthDp = 1),
        )
        val resolved = resolveComponentStyles(
            palette,
            LayoutSettings(cornerTransparencyPercent = 100),
            ComponentCustomization(extraKeys = ExtraKeysCustomization(style = style)),
        ).extraKeys

        assertEquals(70, resolved.keyModifier.transparencyPercent)
        assertEquals(10, resolved.keyModifier.cornerRadiusDp)
        assertEquals(resolved.keyNormal.fill, resolved.keyModifier.fill)
        assertEquals(1, resolved.keyModifier.outlineWidthDp)
        assertEquals(70, resolved.keyPressed.transparencyPercent)
        assertEquals(10, resolved.keyPressed.cornerRadiusDp)
        assertEquals(70, resolved.keyPopup.transparencyPercent)

        val overridden = resolveComponentStyles(
            palette,
            LayoutSettings(cornerTransparencyPercent = 100),
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    style = style.copy(
                        keyModifier = PartStyle(transparencyPercent = 40, outlineWidthDp = 2),
                    ),
                ),
            ),
        ).extraKeys
        assertEquals(40, overridden.keyModifier.transparencyPercent)
        assertEquals(2, overridden.keyModifier.outlineWidthDp)

        val active = resolveComponentStyles(
            palette,
            LayoutSettings(cornerTransparencyPercent = 100),
            ComponentCustomization(
                extraKeys = ExtraKeysCustomization(
                    style = style.copy(
                        keyModifierActive = PartStyle(fill = 0xFF224466.toInt()),
                    ),
                ),
            ),
        ).extraKeys
        assertEquals(70, active.keyModifierActive.transparencyPercent)
        assertEquals(0xFF224466.toInt(), active.keyModifierActive.fill)
    }

    @Test fun `page dots default to pill active and inactive roles`() {
        val dots = resolveComponentStyles(
            palette,
            LayoutSettings(),
            ComponentCustomization(),
        ).extraKeys.pageDots

        assertEquals(palette.surfaceVariant, dots.fill)
        assertEquals(palette.primary, dots.content)
        assertEquals(palette.onSurfaceVariant, dots.outline)
        assertEquals(0, dots.outlineWidthDp)
        assertEquals(8, dots.transparencyPercent)
        assertEquals(CornerStyle.ROUNDED, dots.cornerStyle)
        assertEquals(24, dots.cornerRadiusDp)
        assertEquals(5f, dots.size)
    }

    @Test fun `page dots override inherits tokens and clamps dot size`() {
        val style = ExtraKeysStyle(
            pageDots = PartStyle(
                fill = 0xFF102030.toInt(),
                content = 0xFF405060.toInt(),
                outline = 0xFF708090.toInt(),
                cornerStyle = CornerStyle.CUT,
                cornerRadiusDp = 99,
                size = 99f,
            ),
        )
        val dots = resolveComponentStyles(
            palette,
            LayoutSettings(),
            ComponentCustomization(extraKeys = ExtraKeysCustomization(style = style)),
        ).extraKeys.pageDots

        assertEquals(0xFF102030.toInt(), dots.fill)
        assertEquals(0xFF405060.toInt(), dots.content)
        assertEquals(0xFF708090.toInt(), dots.outline)
        assertEquals(8, dots.transparencyPercent)
        assertEquals(CornerStyle.CUT, dots.cornerStyle)
        assertEquals(24, dots.cornerRadiusDp)
        assertEquals(8f, dots.size)
    }

    @Test fun `control override keeps toggle tokens and sanitizes size`() {
        val base = ResolvedPartStyle(
            0xFF101010.toInt(), 0xFF202020.toInt(), 0xFF303030.toInt(), 1, 10,
            CornerStyle.CUT, 8, 24f,
        )
        val out = resolveControlStyle(base, PartStyle(transparencyPercent = 80, size = 99f))
        assertEquals(80, out.transparencyPercent)
        assertEquals(32f, out.size)
        assertEquals(base.fill, out.fill)
        assertEquals(base.cornerStyle, out.cornerStyle)
        assertNotEquals(base.size, out.size)
    }
}
