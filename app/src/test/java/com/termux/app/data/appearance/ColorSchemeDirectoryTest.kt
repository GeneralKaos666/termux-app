package com.termux.app.data.appearance

import com.termux.app.domain.appearance.ColorSchemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Unit tests for the user scheme loader: one named preset per `*.properties` file, missing keys
 * falling back to the Termux default, and unreadable entries skipped instead of failing the list.
 */
class ColorSchemeDirectoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `loads properties files as presets named by filename`() {
        val directory = temp.newFolder("colors")
        File(directory, "Dracula.properties").writeText(
            """
            foreground=#f8f8f2
            background=#282a36
            cursor=#f8f8f2
            color0=#21222c
            color15=#ffffff
            """.trimIndent(),
        )
        File(directory, "nord.PROPERTIES").writeText("background = #2e3440")

        val presets = ColorSchemeDirectory.load(directory)

        assertEquals(listOf("Dracula", "nord"), presets.map { it.name })
        assertEquals(0xfff8f8f2.toInt(), presets[0].colors.foreground)
        assertEquals(0xff282a36.toInt(), presets[0].colors.background)
        assertEquals(0xff21222c.toInt(), presets[0].colors.ansi[0])
        assertEquals(0xffffffff.toInt(), presets[0].colors.ansi[15])
    }

    @Test
    fun `loads files from subdirectories with relative names`() {
        val directory = temp.newFolder("colors")
        File(directory, "gruvbox").mkdirs()
        File(directory, "gruvbox/dark.properties").writeText("background=#282828")
        File(directory, "gruvbox/light.properties").writeText("background=#fbf1c7")
        File(directory, "top.properties").writeText("background=#000000")

        val presets = ColorSchemeDirectory.load(directory)

        assertEquals(listOf("gruvbox/dark", "gruvbox/light", "top"), presets.map { it.name })
        assertEquals(0xff282828.toInt(), presets[0].colors.background)
    }

    @Test
    fun `missing keys fall back to the Termux default scheme`() {
        val directory = temp.newFolder("colors")
        File(directory, "partial.properties").writeText("background=#ffffff")

        val preset = ColorSchemeDirectory.load(directory).single()
        val defaults = ColorSchemes.TERMUX_DEFAULT.colors

        assertEquals(defaults.foreground, preset.colors.foreground)
        assertEquals(0xffffffff.toInt(), preset.colors.background)
        assertEquals(0xff000000.toInt(), preset.colors.cursor)
        assertEquals(defaults.ansi, preset.colors.ansi)
    }

    @Test
    fun `unparseable colors fall back per key`() {
        val directory = temp.newFolder("colors")
        File(directory, "broken.properties").writeText(
            """
            foreground=not-a-color
            background=#000000
            """.trimIndent(),
        )

        val preset = ColorSchemeDirectory.load(directory).single()

        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors.foreground, preset.colors.foreground)
        assertEquals(0xff000000.toInt(), preset.colors.background)
    }

    @Test
    fun `ignores files that are not properties and directories`() {
        val directory = temp.newFolder("colors")
        File(directory, "notes.txt").writeText("foreground=#ffffff")
        File(directory, "nested.properties").mkdir()
        File(directory, "valid.properties").writeText("background=#000000")

        val presets = ColorSchemeDirectory.load(directory)

        assertEquals(listOf("valid"), presets.map { it.name })
    }

    @Test
    fun `missing directory yields no presets`() {
        assertTrue(ColorSchemeDirectory.load(File(temp.root, "absent")).isEmpty())
    }
}
