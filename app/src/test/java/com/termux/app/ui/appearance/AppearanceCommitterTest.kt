package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.appearance.BackgroundImageStore
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.statusindicator.StatusIndicatorLimits
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AppearanceCommitterTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class FakeAppearancePreferences : AppearancePreferences {
        var fontSizeValue = 14
        var cursorStyleValue: Int? = null
        var cursorBlinkValue: Int? = null
        var ligaturesValue = true
        override fun getFontSize(): Int = fontSizeValue
        override fun setFontSize(size: Int) { fontSizeValue = size }
        override fun getCursorStyleOverride(): Int? = cursorStyleValue
        override fun getDefaultCursorStyle(): Int? = null
        override fun setCursorStyle(style: Int?) { cursorStyleValue = style }
        override fun getCursorBlinkRateOverride(): Int? = cursorBlinkValue
        override fun setCursorBlinkRate(rate: Int?) { cursorBlinkValue = rate }
        override fun getLigatures(): Boolean = ligaturesValue
        override fun setLigatures(enabled: Boolean) { ligaturesValue = enabled }
    }

    private class FakeDisplayPreferences : DisplayPreferences {
        var writes = 0
        var modeValue: String? = "solid"
        var imagePathValue: String? = null
        var dimValue = 60
        var blurValue = 0
        var opacityValue = 100
        var marginEnabledValue = false
        var linkActionSheetValue = true
        var interfaceTransparencyValue = 30
        var fitValue = WallpaperFit.CROP
        var tintColorValue = 0xff000000.toInt()
        var tintAlphaValue = 0
        override fun getMode(): String? = modeValue
        override fun setMode(value: String) { writes++; modeValue = value }
        override fun getImagePath(): String? = imagePathValue
        override fun setImagePath(value: String?) { writes++; imagePathValue = value }
        override fun getDim(): Int = dimValue
        override fun setDim(value: Int) { writes++; dimValue = value }
        override fun getBlur(): Int = blurValue
        override fun setBlur(value: Int) { writes++; blurValue = value }
        override fun getOpacity(): Int = opacityValue
        override fun setOpacity(value: Int) { writes++; opacityValue = value }
        override fun isMarginEnabled(): Boolean = marginEnabledValue
        override fun setMarginEnabled(value: Boolean) { writes++; marginEnabledValue = value }
        override fun isLinkActionSheetEnabled(): Boolean = linkActionSheetValue
        override fun setLinkActionSheetEnabled(value: Boolean) { writes++; linkActionSheetValue = value }
        override fun getInterfaceTransparency(): Int = interfaceTransparencyValue
        override fun setInterfaceTransparency(value: Int) { writes++; interfaceTransparencyValue = value }
        override fun imageExists(path: String): Boolean = File(path).isFile
        override fun getFit(): WallpaperFit = fitValue
        override fun setFit(value: WallpaperFit) { writes++; fitValue = value }
        override fun getTintColor(): Int = tintColorValue
        override fun setTintColor(value: Int) { writes++; tintColorValue = value }
        override fun getTintAlpha(): Int = tintAlphaValue
        override fun setTintAlpha(value: Int) { writes++; tintAlphaValue = value }
    }

    private class FakeWriter(
        private val fail: Boolean = false,
        private val componentsOk: Boolean = true,
    ) : AppearanceCustomizationWriter {
        var chrome: ChromeThemeSettings? = null
        var layout: LayoutSettings? = null
        var transparency: Int? = null
        var components: ComponentCustomization? = null
        var showExtraKeysHandle: Boolean? = null
        var statusIndicator: StatusIndicatorSettings? = null
        override fun writeChrome(settings: ChromeThemeSettings) {
            if (fail) throw IOException("writer failed")
            chrome = settings
        }
        override fun writeLayout(settings: LayoutSettings) {
            if (fail) throw IOException("writer failed")
            layout = settings
        }
        override fun writeInterfaceTransparency(percent: Int) {
            if (fail) throw IOException("writer failed")
            transparency = percent
        }
        override fun writeComponents(customization: ComponentCustomization): Boolean {
            if (fail) throw IOException("writer failed")
            if (!componentsOk) return false
            components = customization
            return true
        }
        override fun writeShowExtraKeysHandle(show: Boolean) {
            if (fail) throw IOException("writer failed")
            showExtraKeysHandle = show
        }
        override fun writeStatusIndicator(settings: StatusIndicatorSettings) {
            if (fail) throw IOException("writer failed")
            statusIndicator = settings
        }
    }

    private fun snapshot(
        terminal: TerminalAppearance = TerminalAppearance(
            colors = TerminalColorSet(
                foreground = 0xffffffff.toInt(),
                background = 0xff000000.toInt(),
                cursor = 0xffffffff.toInt(),
                ansi = List(256) { it },
            ),
            fontPath = null,
            fontSize = 14,
            cursorStyle = null,
            cursorBlinkRate = null,
            ligatures = true,
        ),
        display: DisplaySettings = DisplaySettings(
            mode = "solid",
            imagePresent = false,
            dim = 60,
            blur = 0,
            opacity = 100,
            marginEnabled = false,
            linkActionSheet = true,
            interfaceTransparency = 30,
        ),
        chrome: ChromeThemeSettings = ChromeThemeSettings(),
        layout: LayoutSettings = LayoutSettings(),
        components: ComponentCustomization = ComponentCustomization(),
    ) = AppearanceSnapshot(terminal, display, chrome, layout, components)

    private fun ttfBytes(): ByteArray = byteArrayOf(0x00, 0x01, 0x00, 0x00) + ByteArray(64)

    private fun committer(
        store: AppearanceStore,
        display: FakeDisplayPreferences = FakeDisplayPreferences(),
        writer: FakeWriter = FakeWriter(),
        background: BackgroundImageStore = BackgroundImageStore(File(temp.root, "background")),
        decodable: (File) -> Boolean = { true },
    ) = AppearanceCommitter(store, display, writer, background, decodable)

    @Test
    fun `commit writes every staged section and returns committed snapshot`() {
        val colorsFile = File(temp.root, ".termux/colors.properties")
        val fontFile = File(temp.root, ".termux/font.ttf")
        val store = AppearanceStore(colorsFile, fontFile, FakeAppearancePreferences())
        val displayPrefs = FakeDisplayPreferences()
        val writer = FakeWriter()
        val background = BackgroundImageStore(File(temp.root, "background"))
        val candidate = temp.newFile("bg.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        val fontCandidate = temp.newFile("font.ttf").apply { writeBytes(ttfBytes()) }
        val base = snapshot(
            terminal = snapshot().terminal.copy(colors = snapshot().terminal.colors.copy(background = 0xffffffff.toInt()), fontSize = 22),
            display = snapshot().display.copy(mode = "wallpaper", dim = 20, blur = 3, opacity = 90, marginEnabled = true, linkActionSheet = false, interfaceTransparency = 70, fit = WallpaperFit.FILL, tintColor = 0xff112233.toInt(), tintAlpha = 40),
            chrome = ChromeThemeSettings(accent = 0xff00ff00.toInt()),
            layout = LayoutSettings(cornerRadiusDp = 5),
        )

        val committed = committer(store, displayPrefs, writer, background).commit(
            AppearanceCommitter.Request(
                snapshot = base,
                fontSource = fontCandidate,
                removeInstalledFont = false,
                pendingBackgroundImage = candidate,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )

        assertNotNull(committed)
        assertTrue(colorsFile.readText().contains("background=#ffffff"))
        assertEquals(22, committed!!.terminal.fontSize)
        assertEquals(fontFile.path, committed.terminal.fontPath)
        assertTrue(fontFile.isFile)
        val imagePath = committed.display.imagePath
        assertNotNull(imagePath)
        assertTrue(File(imagePath!!).isFile)
        assertTrue(imagePath.startsWith(backgroundDir()))
        assertEquals("wallpaper", displayPrefs.modeValue)
        assertEquals(imagePath, displayPrefs.imagePathValue)
        assertEquals(20, displayPrefs.dimValue)
        assertEquals(3, displayPrefs.blurValue)
        assertEquals(90, displayPrefs.opacityValue)
        assertTrue(displayPrefs.marginEnabledValue)
        assertFalse(displayPrefs.linkActionSheetValue)
        assertEquals(70, displayPrefs.interfaceTransparencyValue)
        assertEquals(WallpaperFit.FILL, displayPrefs.fitValue)
        assertEquals(0xff112233.toInt(), displayPrefs.tintColorValue)
        assertEquals(40, displayPrefs.tintAlphaValue)
        assertEquals(base.chrome, writer.chrome)
        assertEquals(base.layout, writer.layout)
        assertEquals(70, writer.transparency)
        assertEquals(true, writer.showExtraKeysHandle)
    }

    @Test
    fun `commit persists the extra-keys chevron switch and returns it`() {
        val store = AppearanceStore(File(temp.root, "colors.properties"), File(temp.root, "font.ttf"), FakeAppearancePreferences())
        val writer = FakeWriter()
        val hidden = snapshot().copy(showExtraKeysHandle = false)

        val committed = committer(store, writer = writer).commit(
            AppearanceCommitter.Request(
                snapshot = hidden,
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )

        assertNotNull(committed)
        assertEquals(false, writer.showExtraKeysHandle)
        assertEquals(false, committed!!.showExtraKeysHandle)
    }

    @Test
    fun `commit writes sanitized status indicator and returns sanitized snapshot`() {
        val store = AppearanceStore(
            File(temp.root, "colors.properties"),
            File(temp.root, "font.ttf"),
            FakeAppearancePreferences(),
        )
        val writer = FakeWriter()
        val unsanitized = StatusIndicatorSettings(durationMs = 99999)

        val committed = committer(store, writer = writer).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot().copy(statusIndicator = unsanitized),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )

        assertNotNull(committed)
        assertEquals(StatusIndicatorLimits.MAX_DURATION_MS, writer.statusIndicator?.durationMs)
        assertEquals(StatusIndicatorLimits.MAX_DURATION_MS, committed!!.statusIndicator.durationMs)
    }

    @Test
    fun `commit removing background deletes the previous file and stores null path`() {
        val backgroundDir = File(temp.root, "background").apply { mkdirs() }
        val active = File(backgroundDir, BackgroundImageStore.DEFAULT_FILE_NAME).apply { writeBytes(byteArrayOf(1)) }
        val background = BackgroundImageStore(backgroundDir)
        val displayPrefs = FakeDisplayPreferences().apply { imagePathValue = active.absolutePath; modeValue = "image" }
        val store = AppearanceStore(File(temp.root, "colors.properties"), File(temp.root, "font.ttf"), FakeAppearancePreferences())

        val committed = committer(store, displayPrefs, background = background).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(display = snapshot().display.copy(mode = "solid", imagePresent = false)),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = true,
                previousImagePath = active.absolutePath,
            ),
        )

        assertNotNull(committed)
        assertFalse(active.exists())
        assertNull(displayPrefs.imagePathValue)
        assertNull(committed!!.display.imagePath)
        assertFalse(committed.display.imagePresent)
    }

    @Test
    fun `commit returns null and writes no appearance when candidate image is rejected`() {
        val colorsFile = File(temp.root, "colors.properties")
        val store = AppearanceStore(colorsFile, File(temp.root, "font.ttf"), FakeAppearancePreferences())
        val displayPrefs = FakeDisplayPreferences()
        val candidate = temp.newFile("bad.jpg").apply { writeBytes(byteArrayOf(1)) }

        val committed = committer(store, displayPrefs, decodable = { false }).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = candidate,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )

        assertNull(committed)
        assertFalse(colorsFile.exists())
        assertEquals(0, displayPrefs.writes)
    }

    @Test
    fun `commit returns null when appearance store write fails and does not write display prefs`() {
        val displayPrefs = FakeDisplayPreferences()
        val failingStore = object : AppearanceStore(
            File(temp.root, "colors.properties"),
            File(temp.root, "font.ttf"),
            FakeAppearancePreferences(),
        ) {
            override fun write(appearance: TerminalAppearance, fontSource: File?): com.termux.app.data.appearance.AppearanceWriteResult {
                throw IOException("disk full")
            }
        }

        val committed = committer(failingStore, displayPrefs).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )

        assertNull(committed)
        assertEquals(0, displayPrefs.writes)
    }

    @Test
    fun `commit returns null when customization writer fails`() {
        val store = AppearanceStore(File(temp.root, "colors.properties"), File(temp.root, "font.ttf"), FakeAppearancePreferences())
        val committed = committer(store, writer = FakeWriter(fail = true)).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )
        assertNull(committed)
    }

    @Test
    fun `failed commit keeps the active background and font until all writes succeed`() {
        val backgroundDir = File(temp.root, "background").apply { mkdirs() }
        val active = File(backgroundDir, BackgroundImageStore.DEFAULT_FILE_NAME).apply { writeBytes(byteArrayOf(1)) }
        val fontFile = File(temp.root, "font.ttf").apply { writeBytes(ttfBytes()) }
        val store = AppearanceStore(File(temp.root, "colors.properties"), fontFile, FakeAppearancePreferences())
        val committed = committer(
            store,
            writer = FakeWriter(fail = true),
            background = BackgroundImageStore(backgroundDir),
        ).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(),
                fontSource = null,
                removeInstalledFont = true,
                pendingBackgroundImage = null,
                removeBackgroundImage = true,
                previousImagePath = active.absolutePath,
            ),
        )
        assertNull(committed)
        assertTrue("active background survives a failed apply", active.exists())
        assertTrue("installed font survives a failed apply", fontFile.exists())
    }

    @Test
    fun `commit writes components and fails when their repository rejects`() {
        val components = ComponentCustomization()
        val store = AppearanceStore(File(temp.root, "colors.properties"), File(temp.root, "font.ttf"), FakeAppearancePreferences())
        val writer = FakeWriter()
        val committed = committer(store, writer = writer).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(components = components),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )
        assertNotNull(committed)
        assertEquals(components, writer.components)

        val rejected = committer(store, writer = FakeWriter(componentsOk = false)).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(components = components),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )
        assertNull(rejected)
    }

    @Test
    fun `failed commit with a pending background leaves the active picture untouched`() {
        val backgroundDir = File(temp.root, "background").apply { mkdirs() }
        val active = File(backgroundDir, BackgroundImageStore.DEFAULT_FILE_NAME).apply {
            writeBytes(byteArrayOf(9, 9, 9))
        }
        val candidate = temp.newFile("new.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        val store = AppearanceStore(
            File(temp.root, "colors.properties"),
            File(temp.root, "font.ttf"),
            FakeAppearancePreferences(),
        )

        val committed = committer(
            store,
            writer = FakeWriter(fail = true),
            background = BackgroundImageStore(backgroundDir),
        ).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = candidate,
                removeBackgroundImage = false,
                previousImagePath = active.absolutePath,
            ),
        )

        assertNull(committed)
        assertArrayEquals(byteArrayOf(9, 9, 9), active.readBytes())
        assertEquals(listOf(BackgroundImageStore.DEFAULT_FILE_NAME), backgroundDir.list()?.toList())
    }

    @Test
    fun `commit fails before writing when display preferences are unavailable`() {
        val colorsFile = File(temp.root, "colors.properties")
        val store = AppearanceStore(colorsFile, File(temp.root, "font.ttf"), FakeAppearancePreferences())
        val writer = FakeWriter()

        val committed = AppearanceCommitter(
            store = store,
            displayPreferences = null,
            writer = writer,
            backgroundImageStore = BackgroundImageStore(File(temp.root, "background")),
            isDecodableImage = { true },
        ).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(),
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
            ),
        )

        assertNull(committed)
        assertNull("nothing may be written when preferences are unavailable", writer.components)
        assertFalse("colors file must not be written", colorsFile.exists())
    }

    private fun backgroundDir(): String = temp.root.resolve("background").absolutePath
}
