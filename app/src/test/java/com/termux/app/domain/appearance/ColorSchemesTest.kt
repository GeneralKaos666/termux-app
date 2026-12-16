package com.termux.app.domain.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the bundled color scheme presets. */
class ColorSchemesTest {

    /** Every preset must carry all 259 managed colors as opaque, serializable hex. */
    @Test
    fun `every preset is complete and serializable`() {
        ColorSchemes.presets.forEach { preset ->
            assertTrue("preset name is blank", preset.name.isNotBlank())
            assertEquals("${preset.name} ansi count", INDEXED_COLOR_COUNT, preset.colors.ansi.size)

            val all = listOf(preset.colors.foreground, preset.colors.background, preset.colors.cursor) +
                preset.colors.ansi
            all.forEach { color ->
                val hex = colorToHex(color)
                assertEquals("$color is not opaque", 0xff, color ushr 24 and 0xff)
                assertEquals("$hex does not round trip", color, parseColor(hex))
                assertTrue("$hex is not six digits", Regex("^#[0-9a-f]{6}$").matches(hex))
            }
        }
    }

    @Test
    fun `the expected presets are offered`() {
        assertEquals(
            listOf(
                "Termux Default",
                "Nord",
                "Dracula",
                "Solarized Dark",
                "Solarized Light",
                "Gruvbox Dark",
                "One Dark",
                "Tokyo Night",
                "Catppuccin Mocha",
                "Gruvbox Light",
                "Rosé Pine",
                "Catppuccin Latte",
                "Tokyo Night Storm",
                "Rosé Pine Moon",
                "Gruvbox Light Hard",
            ),
            ColorSchemes.presets.map { it.name },
        )
    }

    @Test
    fun `preset names are unique`() {
        val names = ColorSchemes.presets.map { it.name }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun `the Termux default preset matches the engine default scheme`() {
        val colors = ColorSchemes.TERMUX_DEFAULT.colors
        assertEquals(0xffffffff.toInt(), colors.foreground)
        assertEquals(0xff000000.toInt(), colors.background)
        assertEquals(0xffffffff.toInt(), colors.cursor)
        assertEquals(0xff000000.toInt(), colors.ansi[0])
        assertEquals(0xffcd0000.toInt(), colors.ansi[1])
        assertEquals(0xff6495ed.toInt(), colors.ansi[4])
        assertEquals(0xff7f7f7f.toInt(), colors.ansi[8])
        assertEquals(0xff5c5cff.toInt(), colors.ansi[12])
        assertEquals(0xffffffff.toInt(), colors.ansi[15])
    }

    @Test
    fun `the extended palette is the engine default cube and grayscale ramp`() {
        val ansi = ColorSchemes.TERMUX_DEFAULT.colors.ansi
        // First cube entry is pure black; the last cube entry is pure white.
        assertEquals(0xff000000.toInt(), ansi[16])
        assertEquals(0xffffffff.toInt(), ansi[231])
        // Cube channels step through 0/95/135/175/215/255: index 22 is red=0, green=95, blue=0.
        assertEquals(0xff005f00.toInt(), ansi[22])
        // Grayscale ramp runs 8..238 in steps of 10.
        assertEquals(0xff080808.toInt(), ansi[232])
        assertEquals(0xff808080.toInt(), ansi[244])
        assertEquals(0xffeeeeee.toInt(), ansi[255])
    }

    @Test
    fun `presets are looked up by name`() {
        assertEquals(ColorSchemes.DRACULA, ColorSchemes.byName("Dracula"))
        assertNull(ColorSchemes.byName("No Such Scheme"))
    }

    @Test
    fun `the Nord palette matches the published values`() {
        val colors = ColorSchemes.NORD.colors
        assertEquals(0xffd8dee9.toInt(), colors.foreground)
        assertEquals(0xff2e3440.toInt(), colors.background)
        assertEquals(0xffd8dee9.toInt(), colors.cursor)
        assertEquals(0xffbf616a.toInt(), colors.ansi[1])
        assertEquals(0xff8fbcbb.toInt(), colors.ansi[14])
    }

    @Test
    fun `the Dracula palette matches the published values`() {
        val colors = ColorSchemes.DRACULA.colors
        assertEquals(0xfff8f8f2.toInt(), colors.foreground)
        assertEquals(0xff282a36.toInt(), colors.background)
        assertEquals(0xff50fa7b.toInt(), colors.ansi[2])
        assertEquals(0xff6272a4.toInt(), colors.ansi[8])
    }
}
