package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.appearance.BackgroundImageStore
import com.termux.app.data.appearance.StagedAppearanceWrite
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
        var failNextFontSizeWrite = false
        override fun getFontSize(): Int = fontSizeValue
        override fun setFontSize(size: Int) {
            if (failNextFontSizeWrite) {
                failNextFontSizeWrite = false
                throw IOException("font size write failed")
            }
            fontSizeValue = size
        }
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
        var failAt: String? = null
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
        private fun failIf(name: String) {
            if (failAt == name) {
                failAt = null
                throw IOException("display write failed: $name")
            }
        }
        override fun getMode(): String? = modeValue
        override fun setMode(value: String) { failIf("mode"); writes++; modeValue = value }
        override fun getImagePath(): String? = imagePathValue
        override fun setImagePath(value: String?) { failIf("imagePath"); writes++; imagePathValue = value }
        override fun getDim(): Int = dimValue
        override fun setDim(value: Int) { failIf("dim"); writes++; dimValue = value }
        override fun getBlur(): Int = blurValue
        override fun setBlur(value: Int) { failIf("blur"); writes++; blurValue = value }
        override fun getOpacity(): Int = opacityValue
        override fun setOpacity(value: Int) { failIf("opacity"); writes++; opacityValue = value }
        override fun isMarginEnabled(): Boolean = marginEnabledValue
        override fun setMarginEnabled(value: Boolean) { failIf("margin"); writes++; marginEnabledValue = value }
        override fun isLinkActionSheetEnabled(): Boolean = linkActionSheetValue
        override fun setLinkActionSheetEnabled(value: Boolean) { failIf("link"); writes++; linkActionSheetValue = value }
        override fun getInterfaceTransparency(): Int = interfaceTransparencyValue
        override fun setInterfaceTransparency(value: Int) { failIf("transparency"); writes++; interfaceTransparencyValue = value }
        override fun imageExists(path: String): Boolean = File(path).isFile
        override fun getFit(): WallpaperFit = fitValue
        override fun setFit(value: WallpaperFit) { failIf("fit"); writes++; fitValue = value }
        override fun getTintColor(): Int = tintColorValue
        override fun setTintColor(value: Int) { failIf("tintColor"); writes++; tintColorValue = value }
        override fun getTintAlpha(): Int = tintAlphaValue
        override fun setTintAlpha(value: Int) { failIf("tintAlpha"); writes++; tintAlphaValue = value }
    }

    private class FakeWriter(
        private val fail: Boolean = false,
        private val componentsOk: Boolean = true,
        private val failAt: String? = null,
        private val throwOnRestore: Boolean = false,
        initial: AppearanceSnapshot? = null,
    ) : AppearanceCustomizationWriter {
        var restores = 0
        var chrome: ChromeThemeSettings? = initial?.chrome
        var layout: LayoutSettings? = initial?.layout
        var transparency: Int? = initial?.display?.interfaceTransparency
        var components: ComponentCustomization? = initial?.components
        var showExtraKeysHandle: Boolean? = initial?.showExtraKeysHandle
        var statusIndicator: StatusIndicatorSettings? = initial?.statusIndicator
        private fun failIf(name: String) {
            if (fail || failAt == name) throw IOException("writer failed")
        }
        override fun writeChrome(settings: ChromeThemeSettings) {
            failIf("chrome")
            chrome = settings
        }
        override fun writeLayout(settings: LayoutSettings) {
            failIf("layout")
            layout = settings
        }
        override fun writeInterfaceTransparency(percent: Int) {
            failIf("transparency")
            transparency = percent
        }
        override fun writeComponents(customization: ComponentCustomization): Boolean {
            failIf("components")
            if (!componentsOk) return false
            components = customization
            return true
        }
        override fun writeShowExtraKeysHandle(show: Boolean) {
            failIf("showExtraKeysHandle")
            showExtraKeysHandle = show
        }
        override fun writeStatusIndicator(settings: StatusIndicatorSettings) {
            failIf("statusIndicator")
            statusIndicator = settings
        }
        override fun restore(snapshot: AppearanceSnapshot, showExtraKeysHandle: Boolean) {
            restores++
            if (throwOnRestore) throw IOException("writer restore failed")
            chrome = snapshot.chrome
            layout = snapshot.layout
            transparency = snapshot.display.interfaceTransparency
            components = snapshot.components
            this.showExtraKeysHandle = showExtraKeysHandle
            statusIndicator = snapshot.statusIndicator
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
                previous = snapshot(),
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
                previous = snapshot(),
            ),
        )

        assertNotNull(committed)
        assertEquals(false, writer.showExtraKeysHandle)
        assertEquals(false, committed!!.showExtraKeysHandle)
    }

    @Test
    fun `commit rejects conflicting pending and removal background before writing`() {
        val dir = temp.newFolder("conflicting-background")
        val backgroundDir = File(dir, "background").apply { mkdirs() }
        val active = File(backgroundDir, BackgroundImageStore.DEFAULT_FILE_NAME).apply {
            writeBytes(byteArrayOf(9, 8, 7))
        }
        val candidate = File(dir, "new.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        val colorsFile = File(dir, "colors.properties")
        val store = AppearanceStore(colorsFile, File(dir, "font.ttf"), FakeAppearancePreferences())
        val displayPrefs = FakeDisplayPreferences().apply {
            modeValue = "image"
            imagePathValue = active.absolutePath
            dimValue = 55
        }
        val previous = snapshot(
            display = snapshot().display.copy(
                mode = "image",
                imagePresent = true,
                imagePath = active.absolutePath,
                dim = 55,
            ),
        )
        val target = previous.copy(
            terminal = previous.terminal.copy(fontSize = 22),
            display = previous.display.copy(mode = "solid", imagePresent = false, dim = 20),
            chrome = ChromeThemeSettings(accent = 0xff222222.toInt()),
        )
        val writer = FakeWriter()

        val committed = committer(
            store,
            displayPrefs,
            writer,
            BackgroundImageStore(backgroundDir),
        ).commit(
            AppearanceCommitter.Request(
                snapshot = target,
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = candidate,
                removeBackgroundImage = true,
                previousImagePath = active.absolutePath,
                previous = previous,
            ),
        )

        assertNull(committed)
        assertEquals(0, displayPrefs.writes)
        assertEquals("image", displayPrefs.modeValue)
        assertEquals(active.absolutePath, displayPrefs.imagePathValue)
        assertFalse(colorsFile.exists())
        assertArrayEquals(byteArrayOf(9, 8, 7), active.readBytes())
        assertEquals(listOf(BackgroundImageStore.DEFAULT_FILE_NAME), backgroundDir.list()?.toList())
        assertNull(writer.chrome)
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
                previous = snapshot(),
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
                previous = snapshot(),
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
                previous = snapshot(),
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
            override fun stage(appearance: TerminalAppearance, fontSource: File?): StagedAppearanceWrite? {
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
                previous = snapshot(),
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
                previous = snapshot(),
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
                previous = snapshot(),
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
                previous = snapshot(),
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
                previous = snapshot(),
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
                previous = snapshot(),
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
                previous = snapshot(),
            ),
        )

        assertNull(committed)
        assertNull("nothing may be written when preferences are unavailable", writer.components)
        assertFalse("colors file must not be written", colorsFile.exists())
    }

    @Test
    fun `font copy failure leaves colors preferences and customization stores unchanged`() {
        val dir = temp.newFolder("font-copy-failure")
        val colorsFile = File(dir, "colors.properties").apply { writeText("foreground=#112233\n") }
        val originalColors = colorsFile.readText()
        val fontFile = File(dir, "font.ttf").apply { writeBytes(ttfBytes()) }
        val originalFont = fontFile.readBytes().toList()
        val appearancePrefs = FakeAppearancePreferences().apply {
            fontSizeValue = 13
            cursorStyleValue = 2
            cursorBlinkValue = 500
            ligaturesValue = false
        }
        val displayPrefs = FakeDisplayPreferences().apply {
            modeValue = "image"
            imagePathValue = "/pictures/old.jpg"
            dimValue = 40
            blurValue = 7
            opacityValue = 80
            marginEnabledValue = true
            linkActionSheetValue = false
            interfaceTransparencyValue = 65
            fitValue = WallpaperFit.FIT
            tintColorValue = 0xff010203.toInt()
            tintAlphaValue = 12
        }
        val previous = snapshot().copy(showExtraKeysHandle = false)
        val writer = FakeWriter(initial = previous)
        val source = temp.newFile("copy-fail.ttf").apply { writeBytes(ttfBytes()) }
        val store = AppearanceStore(colorsFile, fontFile, appearancePrefs) { _, target ->
            target.outputStream().use { it.write(0x6a) }
            throw IOException("copy failed")
        }

        val committed = committer(store, displayPrefs, writer).commit(
            AppearanceCommitter.Request(
                snapshot = snapshot(),
                fontSource = source,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = "/pictures/old.jpg",
                previous = previous,
            ),
        )

        assertNull(committed)
        assertEquals(originalColors, colorsFile.readText())
        assertEquals(13, appearancePrefs.fontSizeValue)
        assertEquals(2, appearancePrefs.cursorStyleValue)
        assertEquals(500, appearancePrefs.cursorBlinkValue)
        assertFalse(appearancePrefs.ligaturesValue)
        assertEquals(originalFont, fontFile.readBytes().toList())
        assertEquals(setOf("colors.properties", "font.ttf"), dir.list()!!.toSet())
        assertEquals(0, displayPrefs.writes)
        assertEquals(previous.chrome, writer.chrome)
        assertEquals(previous.layout, writer.layout)
        assertEquals(previous.display.interfaceTransparency, writer.transparency)
        assertEquals(previous.components, writer.components)
        assertEquals(previous.showExtraKeysHandle, writer.showExtraKeysHandle)
        assertEquals(previous.statusIndicator, writer.statusIndicator)
    }

    @Test
    fun `writer failure at each write restores prior customization stores`() {
        val previous = snapshot(
            display = snapshot().display.copy(interfaceTransparency = 35),
            chrome = ChromeThemeSettings(accent = 0xff111111.toInt()),
            layout = LayoutSettings(cornerRadiusDp = 9),
        ).copy(
            showExtraKeysHandle = false,
            statusIndicator = StatusIndicatorSettings(template = "previous"),
        )
        val target = previous.copy(
            display = previous.display.copy(interfaceTransparency = 80),
            chrome = ChromeThemeSettings(accent = 0xff222222.toInt()),
            layout = LayoutSettings(cornerRadiusDp = 16),
            showExtraKeysHandle = true,
            statusIndicator = StatusIndicatorSettings(template = "target"),
        )
        val failPoints = listOf(
            "components",
            "chrome",
            "layout",
            "transparency",
            "showExtraKeysHandle",
            "statusIndicator",
        )

        failPoints.forEach { failAt ->
            val dir = temp.newFolder("writer-$failAt")
            val colorsFile = File(dir, "colors.properties")
            val store = AppearanceStore(colorsFile, File(dir, "font.ttf"), FakeAppearancePreferences())
            val displayPrefs = FakeDisplayPreferences()
            val writer = FakeWriter(failAt = failAt, initial = previous)

            val committed = committer(store, displayPrefs, writer).commit(
                AppearanceCommitter.Request(
                    snapshot = target,
                    fontSource = null,
                    removeInstalledFont = false,
                    pendingBackgroundImage = null,
                    removeBackgroundImage = false,
                    previousImagePath = null,
                    previous = previous,
                ),
            )

            assertNull("expected failure at $failAt", committed)
            assertEquals("chrome after $failAt", previous.chrome, writer.chrome)
            assertEquals("layout after $failAt", previous.layout, writer.layout)
            assertEquals(
                "transparency after $failAt",
                previous.display.interfaceTransparency,
                writer.transparency,
            )
            assertEquals("components after $failAt", previous.components, writer.components)
            assertEquals("handle after $failAt", previous.showExtraKeysHandle, writer.showExtraKeysHandle)
            assertEquals("status after $failAt", previous.statusIndicator, writer.statusIndicator)
            assertTrue("restore called for $failAt", writer.restores >= 1)
            assertEquals("display untouched for $failAt", 0, displayPrefs.writes)
            assertFalse("colors untouched for $failAt", colorsFile.exists())
        }
    }

    @Test
    fun `terminal commit failure rolls back customization and display preferences`() {
        val dir = temp.newFolder("terminal-failure")
        val colorsFile = File(dir, "colors.properties").apply { writeText("foreground=#010203\n") }
        val originalColors = colorsFile.readText()
        val fontFile = File(dir, "font.ttf").apply { writeBytes(ttfBytes()) }
        val originalFont = fontFile.readBytes().toList()
        val appearancePrefs = FakeAppearancePreferences().apply {
            fontSizeValue = 14
            cursorStyleValue = 1
            cursorBlinkValue = 300
            ligaturesValue = true
            failNextFontSizeWrite = true
        }
        val displayPrefs = FakeDisplayPreferences().apply {
            modeValue = "solid"
            dimValue = 55
            blurValue = 2
            opacityValue = 90
            marginEnabledValue = false
            linkActionSheetValue = true
            interfaceTransparencyValue = 45
            fitValue = WallpaperFit.CROP
            tintColorValue = 0xff000000.toInt()
            tintAlphaValue = 0
        }
        val previous = snapshot(
            display = snapshot().display.copy(
                interfaceTransparency = 45,
                dim = 55,
                blur = 2,
                opacity = 90,
            ),
            chrome = ChromeThemeSettings(accent = 0xff111111.toInt()),
            layout = LayoutSettings(cornerRadiusDp = 5),
        ).copy(
            showExtraKeysHandle = false,
            statusIndicator = StatusIndicatorSettings(template = "previous"),
        )
        val target = previous.copy(
            terminal = previous.terminal.copy(
                colors = previous.terminal.colors.copy(
                    foreground = 0xff445566.toInt(),
                    background = 0xffffffff.toInt(),
                ),
                fontSize = 22,
            ),
            display = previous.display.copy(
                interfaceTransparency = 85,
                dim = 15,
                blur = 9,
                opacity = 70,
            ),
            chrome = ChromeThemeSettings(accent = 0xffabcdef.toInt()),
            layout = LayoutSettings(cornerRadiusDp = 12),
            showExtraKeysHandle = true,
            statusIndicator = StatusIndicatorSettings(template = "target"),
        )
        val writer = FakeWriter(initial = previous)
        val store = AppearanceStore(colorsFile, fontFile, appearancePrefs)

        val committed = committer(store, displayPrefs, writer).commit(
            AppearanceCommitter.Request(
                snapshot = target,
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
                previous = previous,
            ),
        )

        assertNull(committed)
        assertEquals(originalColors, colorsFile.readText())
        assertEquals(originalFont, fontFile.readBytes().toList())
        assertEquals(14, appearancePrefs.fontSizeValue)
        assertEquals(1, appearancePrefs.cursorStyleValue)
        assertEquals(300, appearancePrefs.cursorBlinkValue)
        assertTrue(appearancePrefs.ligaturesValue)
        assertEquals(previous.chrome, writer.chrome)
        assertEquals(previous.layout, writer.layout)
        assertEquals(previous.display.interfaceTransparency, writer.transparency)
        assertEquals(previous.components, writer.components)
        assertEquals(previous.showExtraKeysHandle, writer.showExtraKeysHandle)
        assertEquals(previous.statusIndicator, writer.statusIndicator)
        assertTrue(writer.restores >= 1)
        assertEquals("solid", displayPrefs.modeValue)
        assertEquals(55, displayPrefs.dimValue)
        assertEquals(2, displayPrefs.blurValue)
        assertEquals(90, displayPrefs.opacityValue)
        assertEquals(45, displayPrefs.interfaceTransparencyValue)
    }

    @Test
    fun `background install happens only after other commits can succeed`() {
        val dir = temp.newFolder("background-last")
        val backgroundDir = File(dir, "backgrounds").apply { mkdirs() }
        val active = File(backgroundDir, BackgroundImageStore.DEFAULT_FILE_NAME).apply {
            writeBytes(byteArrayOf(9, 8, 7))
        }
        val candidate = File(dir, "new.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        val colorsFile = File(dir, "colors.properties").apply { writeText("foreground=#010203\n") }
        val originalColors = colorsFile.readText()
        val displayPrefs = FakeDisplayPreferences().apply {
            modeValue = "image"
            imagePathValue = active.absolutePath
            dimValue = 55
            tintAlphaValue = 4
            failAt = "tintAlpha"
        }
        val previous = snapshot(
            display = snapshot().display.copy(
                mode = "image",
                imagePresent = true,
                imagePath = active.absolutePath,
                dim = 55,
                interfaceTransparency = 45,
            ),
            chrome = ChromeThemeSettings(accent = 0xff111111.toInt()),
        ).copy(statusIndicator = StatusIndicatorSettings(template = "previous"))
        val target = previous.copy(
            display = previous.display.copy(
                dim = 20,
                blur = 5,
                opacity = 75,
                interfaceTransparency = 80,
            ),
            chrome = ChromeThemeSettings(accent = 0xff222222.toInt()),
        )
        val writer = FakeWriter(initial = previous)
        val store = AppearanceStore(colorsFile, File(dir, "font.ttf"), FakeAppearancePreferences())

        val committed = AppearanceCommitter(
            store = store,
            displayPreferences = displayPrefs,
            writer = writer,
            backgroundImageStore = BackgroundImageStore(backgroundDir),
            isDecodableImage = { true },
        ).commit(
            AppearanceCommitter.Request(
                snapshot = target,
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = candidate,
                removeBackgroundImage = false,
                previousImagePath = active.absolutePath,
                previous = previous,
            ),
        )

        assertNull(committed)
        assertArrayEquals(byteArrayOf(9, 8, 7), active.readBytes())
        assertEquals(listOf(BackgroundImageStore.DEFAULT_FILE_NAME), backgroundDir.list()?.toList())
        assertEquals(originalColors, colorsFile.readText())
        assertEquals("image", displayPrefs.modeValue)
        assertEquals(active.absolutePath, displayPrefs.imagePathValue)
        assertEquals(55, displayPrefs.dimValue)
        assertEquals(4, displayPrefs.tintAlphaValue)
        assertEquals(previous.chrome, writer.chrome)
        assertTrue(writer.restores >= 1)
    }

    @Test
    fun `customization restore guards each store and checks component failure`() {
        val snapshot = snapshot().copy(
            display = snapshot().display.copy(interfaceTransparency = 70),
            showExtraKeysHandle = false,
        )
        val attempts = mutableListOf<String>()

        val failures = restoreCustomizationStores(
            snapshot = snapshot,
            showExtraKeysHandle = snapshot.showExtraKeysHandle,
            writeChrome = {
                attempts += "chrome"
                throw IOException("chrome restore failed")
            },
            writeLayout = { attempts += "layout" },
            writeTransparency = { attempts += "transparency" },
            replaceComponents = {
                attempts += "components"
                false
            },
            writeHandle = { attempts += "handle" },
            writeStatus = { attempts += "status" },
        )

        assertEquals(
            listOf("chrome", "layout", "transparency", "components", "handle", "status"),
            attempts,
        )
        assertEquals(2, failures.size)
    }

    @Test
    fun `rollback restores terminal and display even when writer restore throws`() {
        val dir = temp.newFolder("writer-restore-failure")
        val colorsFile = File(dir, "colors.properties").apply { writeText("foreground=#010203\n") }
        val originalColors = colorsFile.readText()
        val fontFile = File(dir, "font.ttf").apply { writeBytes(ttfBytes()) }
        val originalFont = fontFile.readBytes().toList()
        val appearancePrefs = FakeAppearancePreferences().apply { fontSizeValue = 14 }
        val displayPrefs = FakeDisplayPreferences().apply {
            dimValue = 55
            interfaceTransparencyValue = 45
            failAt = "tintAlpha"
        }
        val previous = snapshot(
            display = snapshot().display.copy(dim = 55, interfaceTransparency = 45),
        ).copy(showExtraKeysHandle = false)
        val target = previous.copy(
            terminal = previous.terminal.copy(
                colors = previous.terminal.colors.copy(background = 0xffffffff.toInt()),
                fontSize = 22,
            ),
            display = previous.display.copy(dim = 15, interfaceTransparency = 80),
            showExtraKeysHandle = true,
        )
        val writer = FakeWriter(throwOnRestore = true, initial = previous)
        val store = AppearanceStore(colorsFile, fontFile, appearancePrefs)

        val committed = committer(store, displayPrefs, writer).commit(
            AppearanceCommitter.Request(
                snapshot = target,
                fontSource = null,
                removeInstalledFont = false,
                pendingBackgroundImage = null,
                removeBackgroundImage = false,
                previousImagePath = null,
                previous = previous,
            ),
        )

        assertNull(committed)
        assertEquals(originalColors, colorsFile.readText())
        assertEquals(originalFont, fontFile.readBytes().toList())
        assertEquals(14, appearancePrefs.fontSizeValue)
        assertEquals(55, displayPrefs.dimValue)
        assertEquals(45, displayPrefs.interfaceTransparencyValue)
        assertEquals(1, writer.restores)
    }

    private fun backgroundDir(): String = temp.root.resolve("background").absolutePath
}
