package com.termux.app.data.appearance

import com.termux.app.domain.appearance.FontValidator

import com.termux.app.domain.appearance.FontError

import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.ColorSchemes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * Unit tests for reading and writing the appearance: `colors.properties` (managed keys rewritten,
 * every other line kept), the custom font file, the existing font-size preference and the
 * app-local cursor preferences.
 */
class AppearanceStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var colorsFile: File
    private lateinit var fontFile: File

    private class FakePreferences(
        var storedFontSize: Int = 14,
        var storedCursorStyle: Int? = null,
        var storedCursorBlinkRate: Int? = null,
        var propertyCursorStyle: Int? = null,
        var storedLigatures: Boolean = true,
    ) : AppearancePreferences {
        override fun getFontSize(): Int = storedFontSize
        override fun setFontSize(size: Int) {
            storedFontSize = size
        }

        override fun getCursorStyleOverride(): Int? = storedCursorStyle
        override fun getDefaultCursorStyle(): Int? = propertyCursorStyle
        override fun setCursorStyle(style: Int?) {
            storedCursorStyle = style
        }

        override fun getCursorBlinkRateOverride(): Int? = storedCursorBlinkRate
        override fun setCursorBlinkRate(rate: Int?) {
            storedCursorBlinkRate = rate
        }

        override fun getLigatures(): Boolean = storedLigatures
        override fun setLigatures(enabled: Boolean) {
            storedLigatures = enabled
        }
    }

    @Before
    fun setUp() {
        colorsFile = File(temp.root, ".termux/colors.properties")
        fontFile = File(temp.root, ".termux/font.ttf")
        colorsFile.parentFile!!.mkdirs()
    }

    private fun store(preferences: AppearancePreferences = FakePreferences()): AppearanceStore =
        AppearanceStore(colorsFile, fontFile, preferences)

    private fun appearance(
        foreground: Int = 0xff112233.toInt(),
        background: Int = 0xff445566.toInt(),
        cursor: Int = 0xff778899.toInt(),
        fontSize: Int = 18,
        cursorStyle: CursorStyle? = CursorStyle.UNDERLINE,
        cursorBlinkRate: Int? = 600,
        ligatures: Boolean = true,
    ) = TerminalAppearance(
        colors = TerminalColorSet(foreground, background, cursor, List(256) { 0xff000000.toInt() + it }),
        fontPath = null,
        fontSize = fontSize,
        cursorStyle = cursorStyle,
        cursorBlinkRate = cursorBlinkRate,
        ligatures = ligatures,
    )

    // --- reading -----------------------------------------------------------------------------

    @Test
    fun `read falls back to the Termux default scheme when no colors file exists`() {
        val read = store().read()

        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors, read.colors)
        assertNull(read.fontPath)
    }

    @Test
    fun `read parses the managed color keys`() {
        colorsFile.writeText(
            """
            foreground=#ff0000
            background=#00ff00
            cursor=#0000ff
            color0=#101010
            color15=#f0f0f0
            """.trimIndent() + "\n",
        )

        val colors = store().read().colors

        assertEquals(0xffff0000.toInt(), colors.foreground)
        assertEquals(0xff00ff00.toInt(), colors.background)
        assertEquals(0xff0000ff.toInt(), colors.cursor)
        assertEquals(0xff101010.toInt(), colors.ansi[0])
        assertEquals(0xfff0f0f0.toInt(), colors.ansi[15])
        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors.ansi[7], colors.ansi[7])
    }

    @Test
    fun `read parses the extended palette keys`() {
        colorsFile.writeText(
            """
            foreground=#ff0000
            color16=#121212
            color231=#abcabc
            color255=#eeeeee
            """.trimIndent() + "\n",
        )

        val colors = store().read().colors

        assertEquals(0xffff0000.toInt(), colors.foreground)
        assertEquals(0xff121212.toInt(), colors.ansi[16])
        assertEquals(0xffabcabc.toInt(), colors.ansi[231])
        assertEquals(0xffeeeeee.toInt(), colors.ansi[255])
        // An unset extended key falls back to the engine default cube/ramp value.
        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors.ansi[17], colors.ansi[17])
    }

    @Test
    fun `read marks missing cursor as derived`() {
        colorsFile.writeText("background=#000000\n")
        val derived = store().read()
        assertTrue(derived.cursorIsDerived)
        assertEquals(0xffffffff.toInt(), derived.colors.cursor)

        colorsFile.writeText("background=#000000\ncursor=#123456\n")
        val explicit = store().read()
        assertFalse(explicit.cursorIsDerived)
        assertEquals(0xff123456.toInt(), explicit.colors.cursor)
    }

    @Test
    fun `write removes cursor key when cursor is derived and keeps it when explicit`() {
        colorsFile.writeText("background=#000000\n")
        val derived = store().read()
        assertTrue(derived.cursorIsDerived)

        store().write(derived)
        assertFalse(colorsFile.readText().contains("cursor="))
        assertTrue(store().read().cursorIsDerived)

        store().write(derived.copy(cursorIsDerived = false))
        assertTrue(colorsFile.readText().contains("cursor=#ffffff"))
        assertFalse(store().read().cursorIsDerived)
    }

    @Test
    fun `read picks a contrasting cursor when the file does not set one`() {
        colorsFile.writeText("background=#000000\n")
        assertEquals(0xffffffff.toInt(), store().read().colors.cursor)

        colorsFile.writeText("background=#ffffff\n")
        assertEquals(0xff000000.toInt(), store().read().colors.cursor)
    }

    @Test
    fun `read falls back to the default for an unparseable value`() {
        colorsFile.writeText("foreground=not-a-color\nbackground=#123456\n")

        val read = store().read()

        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors.foreground, read.colors.foreground)
        assertEquals(0xff123456.toInt(), read.colors.background)
    }

    @Test
    fun `read reports a custom font only when the font file has content`() {
        val read = store().read()
        assertNull(read.fontPath)

        fontFile.writeText("")
        assertNull(store().read().fontPath)

        fontFile.writeBytes(ttfBytes())
        assertEquals(fontFile.path, store().read().fontPath)
    }

    @Test
    fun `read takes font size and cursor settings from the preferences`() {
        val preferences = FakePreferences(storedFontSize = 21, storedCursorStyle = CursorStyle.BAR.value, storedCursorBlinkRate = 400)
        val read = store(preferences).read()

        assertEquals(21, read.fontSize)
        assertEquals(CursorStyle.BAR, read.cursorStyle)
        assertEquals(400, read.cursorBlinkRate)
    }

    @Test
    fun `read maps the new cursor styles`() {
        assertEquals(
            CursorStyle.HOLLOW_BLOCK,
            store(FakePreferences(storedCursorStyle = CursorStyle.HOLLOW_BLOCK.value)).read().cursorStyle,
        )
        assertEquals(
            CursorStyle.DOUBLE_UNDERLINE,
            store(FakePreferences(storedCursorStyle = CursorStyle.DOUBLE_UNDERLINE.value)).read().cursorStyle,
        )
        assertEquals(
            CursorStyle.HOLLOW_BAR,
            store(FakePreferences(storedCursorStyle = CursorStyle.HOLLOW_BAR.value)).read().cursorStyle,
        )
    }

    @Test
    fun `read leaves the cursor unset when no override is stored`() {
        val read = store(FakePreferences(storedCursorStyle = null, storedCursorBlinkRate = null)).read()

        // No app-local override means "follow termux.properties", which the screen represents as null.
        assertNull(read.cursorStyle)
        assertNull(read.cursorBlinkRate)
    }

    @Test
    fun `default cursor resolution uses the property value or the engine default`() {
        assertEquals(CursorStyle.BAR, store(FakePreferences(propertyCursorStyle = CursorStyle.BAR.value)).defaultCursorStyle())
        assertEquals(CursorStyle.BLOCK, store(FakePreferences(propertyCursorStyle = null)).defaultCursorStyle())
    }

    // --- writing -----------------------------------------------------------------------------

    @Test
    fun `write serializes the managed colors`() {
        store().write(appearance())

        val text = colorsFile.readText()
        assertTrue(text, text.contains("foreground=#112233"))
        assertTrue(text, text.contains("background=#445566"))
        assertTrue(text, text.contains("cursor=#778899"))
        assertTrue(text, text.contains("color0=#000000"))
        assertTrue(text, text.contains("color15=#00000f"))
    }

    @Test
    fun `write preserves comments and non-color lines`() {
        colorsFile.writeText(
            """
            # my hand written theme
            foreground=#ff0000

            # another comment
            """.trimIndent() + "\n",
        )

        store().write(appearance())

        val lines = colorsFile.readLines()
        assertTrue(lines.contains("# my hand written theme"))
        assertTrue(lines.contains("# another comment"))
        assertTrue(lines.contains("foreground=#112233"))
        assertEquals(1, lines.count { it.startsWith("foreground=") })
    }

    @Test
    fun `write serializes the extended palette keys`() {
        store().write(appearance())

        val text = colorsFile.readText()
        assertTrue(text, text.contains("color16=#000010"))
        assertTrue(text, text.contains("color255=#0000ff"))
    }

    @Test
    fun `write of a missing file appends every managed key once`() {
        store().write(appearance())

        val lines = colorsFile.readLines().filter { it.isNotBlank() }
        val managed = listOf("foreground", "background", "cursor") + (0..255).map { "color$it" }
        assertEquals(managed, lines.map { it.substringBefore('=') })
        assertEquals(managed.size, lines.size)
    }

    @Test
    fun `write then read is stable`() {
        val store = store()
        val written = appearance()
        store.write(written)

        val read = store.read()
        assertEquals(written.colors, read.colors)
        assertEquals(written.fontSize, read.fontSize)
        assertEquals(written.cursorStyle, read.cursorStyle)
        assertEquals(written.cursorBlinkRate, read.cursorBlinkRate)

        store.write(read)
        assertEquals(read.colors, store.read().colors)
    }

    @Test
    fun `write stores the font size and the cursor preferences`() {
        val preferences = FakePreferences()
        store(preferences).write(appearance(fontSize = 26, cursorStyle = CursorStyle.BAR, cursorBlinkRate = 1200))

        assertEquals(26, preferences.storedFontSize)
        assertEquals(CursorStyle.BAR.value, preferences.storedCursorStyle)
        assertEquals(1200, preferences.storedCursorBlinkRate)
    }

    @Test
    fun `write stores an out of range blink rate as disabled`() {
        val preferences = FakePreferences()
        store(preferences).write(appearance(cursorBlinkRate = 50))

        assertEquals(0, preferences.storedCursorBlinkRate)
    }

    @Test
    fun `write clears the cursor override when the appearance follows the default`() {
        val preferences = FakePreferences(storedCursorStyle = CursorStyle.BAR.value, storedCursorBlinkRate = 1200)
        store(preferences).write(appearance(cursorStyle = null, cursorBlinkRate = null))

        assertNull(preferences.storedCursorStyle)
        assertNull(preferences.storedCursorBlinkRate)
    }

    @Test
    fun `ligatures round-trip through the store`() {
        val preferences = FakePreferences()
        store(preferences).write(appearance().copy(ligatures = false))

        assertFalse(preferences.storedLigatures)
        assertFalse(store(preferences).read().ligatures)
    }

    @Test
    fun `a store with the default preference reads ligatures as on`() {
        assertTrue(store(FakePreferences()).read().ligatures)
    }

    // --- font handling -----------------------------------------------------------------------

    @Test
    fun `write installs a valid custom font`() {
        val source = temp.newFile("MyFont.ttf").apply { writeBytes(ttfBytes()) }
        val store = store()

        val result = store.write(appearance(), fontSource = source)

        assertNull(result.fontError)
        assertTrue(result.fontInstalled)
        assertEquals(source.readBytes().toList(), fontFile.readBytes().toList())
    }

    @Test
    fun `write keeps the previous font when the candidate is not a font`() {
        fontFile.writeBytes(ttfBytes())
        val previous = fontFile.readBytes().toList()
        val source = temp.newFile("not-a-font.ttf").apply { writeText("hello") }
        val store = store()

        val result = store.write(appearance(), fontSource = source)

        assertEquals(FontError.INVALID, result.fontError)
        assertTrue(result.fontInstalled)
        assertEquals(previous, fontFile.readBytes().toList())
    }

    @Test
    fun `write rejects an oversized font`() {
        val source = temp.newFile("huge.ttf")
        source.outputStream().use { out ->
            out.write(ttfBytes())
            out.write(ByteArray((FontValidator.MAX_FONT_BYTES - 4 + 1).toInt()))
        }
        val store = store()

        val result = store.write(appearance(), fontSource = source)

        assertEquals(FontError.TOO_LARGE, result.fontError)
        assertEquals(false, fontFile.exists())
    }

    @Test
    fun `write installs the font without leaving a temp file behind`() {
        val source = temp.newFile("MyFont.ttf").apply { writeBytes(ttfBytes()) }
        val store = store()

        store.write(appearance(), fontSource = source)

        assertEquals(setOf(fontFile.name, colorsFile.name), fontFile.parentFile!!.list()!!.toSet())
    }

    @Test
    fun `write keeps the previous font when installing the new one fails partway`() {
        fontFile.writeBytes(ttfBytes())
        val previous = fontFile.readBytes().toList()
        val source = temp.newFile("MyFont.ttf").apply { writeBytes(ttfBytes()) }
        val store = AppearanceStore(colorsFile, fontFile, FakePreferences()) { _, target ->
            target.outputStream().use { it.write(0x6a) } // a partial write, then a failure
            throw IOException("simulated install failure")
        }
        val result = store.write(appearance(), fontSource = source)
        assertEquals(FontError.COPY_FAILED, result.fontError)
        assertEquals(previous, fontFile.readBytes().toList())
        assertFalse(File(fontFile.parentFile, fontFile.name + ".tmp").exists())
    }

    @Test
    fun `injectable copy failure leaves colors preferences and font unchanged`() {
        colorsFile.writeText("foreground=#101010\nbackground=#202020\ncursor=#303030\n")
        val originalColors = colorsFile.readText()
        fontFile.writeBytes(ttfBytes())
        val originalFont = fontFile.readBytes().toList()
        val preferences = FakePreferences(
            storedFontSize = 17,
            storedCursorStyle = CursorStyle.BAR.value,
            storedCursorBlinkRate = 450,
            storedLigatures = false,
        )
        val source = temp.newFile("MyFont.ttf").apply { writeBytes(ttfBytes()) }
        val store = AppearanceStore(colorsFile, fontFile, preferences) { _, target ->
            target.outputStream().use { it.write(0x6a) }
            throw IOException("simulated install failure")
        }

        val result = store.write(appearance(), fontSource = source)

        assertEquals(FontError.COPY_FAILED, result.fontError)
        assertTrue(result.fontInstalled)
        assertEquals(originalColors, colorsFile.readText())
        assertEquals(originalFont, fontFile.readBytes().toList())
        assertEquals(17, preferences.storedFontSize)
        assertEquals(CursorStyle.BAR.value, preferences.storedCursorStyle)
        assertEquals(450, preferences.storedCursorBlinkRate)
        assertFalse(preferences.storedLigatures)
        assertEquals(setOf("colors.properties", "font.ttf"), colorsFile.parentFile!!.list()!!.toSet())
    }

    @Test
    fun `write propagates color staging io failure instead of reporting success`() {
        val blocker = File(temp.root, "blocked").apply { writeText("not a directory") }
        val blockedColors = File(blocker, "colors.properties")
        val preferences = FakePreferences()
        val store = AppearanceStore(blockedColors, fontFile, preferences)
        val source = temp.newFile("MyFont.ttf").apply { writeBytes(ttfBytes()) }

        assertThrows(IOException::class.java) { store.write(appearance()) }
        assertThrows(IOException::class.java) { store.write(appearance(), fontSource = source) }
        assertEquals(14, preferences.storedFontSize)
        assertFalse(fontFile.exists())
    }

    @Test
    fun `write reports a missing candidate file`() {
        val store = store()

        val result = store.write(appearance(), fontSource = File(temp.root, "gone.ttf"))

        assertEquals(FontError.NOT_FOUND, result.fontError)
        assertEquals(false, result.fontInstalled)
    }

    @Test
    fun `write without a candidate leaves the installed font alone`() {
        fontFile.writeBytes(ttfBytes())
        val store = store()

        val result = store.write(appearance(), fontSource = null)

        assertNull(result.fontError)
        assertTrue(result.fontInstalled)
        assertTrue(fontFile.exists())
    }

    @Test
    fun `remove font deletes the installed file and is idempotent`() {
        fontFile.writeBytes(ttfBytes())
        val store = store()

        assertTrue(store.removeFont())
        assertEquals(false, fontFile.exists())
        assertTrue(store.removeFont())
        assertNull(store.read().fontPath)
    }

    @Test
    fun `font validator accepts the known font signatures`() {
        listOf(
            byteArrayOf(0x00, 0x01, 0x00, 0x00),
            "true".toByteArray(),
            "OTTO".toByteArray(),
            "ttcf".toByteArray(),
        ).forEach { signature ->
            val file = temp.newFile()
            file.writeBytes(signature)
            assertNull("signature ${signature.joinToString { "%02x".format(it) }}", FontValidator.validate(file))
        }
        assertNotNull(FontValidator.validate(temp.newFile()))
    }

    private fun ttfBytes(): ByteArray = byteArrayOf(0x00, 0x01, 0x00, 0x00) + ByteArray(64)
}
