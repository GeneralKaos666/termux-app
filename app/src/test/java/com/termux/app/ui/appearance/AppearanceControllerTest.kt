package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppearanceControllerTest {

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
        override fun setFontSize(size: Int) { storedFontSize = size }
        override fun getCursorStyleOverride(): Int? = storedCursorStyle
        override fun getDefaultCursorStyle(): Int? = propertyCursorStyle
        override fun setCursorStyle(style: Int?) { storedCursorStyle = style }
        override fun getCursorBlinkRateOverride(): Int? = storedCursorBlinkRate
        override fun setCursorBlinkRate(rate: Int?) { storedCursorBlinkRate = rate }
        override fun getLigatures(): Boolean = storedLigatures
        override fun setLigatures(enabled: Boolean) { storedLigatures = enabled }
    }

    private class FakeDisplayPreferences(
        var modeValue: String? = "solid",
        var imagePathValue: String? = null,
        var imageExistsValue: Boolean = false,
        var dimValue: Int = 60,
    ) : DisplayPreferences {
        var writes = 0
        override fun getMode(): String? = modeValue
        override fun setMode(value: String) { writes++; modeValue = value }
        override fun getImagePath(): String? = imagePathValue
        override fun setImagePath(value: String?) { writes++; imagePathValue = value }
        override fun getDim(): Int = dimValue
        override fun setDim(value: Int) { writes++; dimValue = value }
        override fun getBlur(): Int = 0
        override fun setBlur(value: Int) { writes++ }
        override fun getOpacity(): Int = 100
        override fun setOpacity(value: Int) { writes++ }
        override fun isMarginEnabled(): Boolean = false
        override fun setMarginEnabled(value: Boolean) { writes++ }
        override fun isLinkActionSheetEnabled(): Boolean = true
        override fun setLinkActionSheetEnabled(value: Boolean) { writes++ }
        override fun getInterfaceTransparency(): Int = 30
        override fun setInterfaceTransparency(value: Int) { writes++ }
        override fun imageExists(path: String): Boolean = imageExistsValue
        override fun getFit(): WallpaperFit = WallpaperFit.CROP
        override fun setFit(value: WallpaperFit) { writes++ }
        override fun getTintColor(): Int = 0xff000000.toInt()
        override fun setTintColor(value: Int) { writes++ }
        override fun getTintAlpha(): Int = 0
        override fun setTintAlpha(value: Int) { writes++ }
    }

    @Before
    fun setUp() {
        colorsFile = File(temp.root, ".termux/colors.properties")
        fontFile = File(temp.root, ".termux/font.ttf")
        colorsFile.parentFile!!.mkdirs()
    }

    private fun store(preferences: AppearancePreferences = FakePreferences()): AppearanceStore =
        AppearanceStore(colorsFile, fontFile, preferences)

    private fun controller(
        preferences: AppearancePreferences = FakePreferences(),
        display: FakeDisplayPreferences = FakeDisplayPreferences(),
    ) = AppearanceController(store(preferences), display)

    @Test
    fun `opening the screen reads appearance without writing`() {
        val preferences = FakePreferences()
        val display = FakeDisplayPreferences()
        val controller = controller(preferences, display)
        assertFalse(colorsFile.exists())
        assertFalse(fontFile.exists())
        assertEquals(0, display.writes)
        assertFalse(controller.hasUnsavedChanges)
    }

    @Test
    fun `initial status indicator and legacy master flag are exposed`() {
        val statusIndicator = StatusIndicatorSettings(template = "custom", durationMs = 3000)
        val controller = AppearanceController(
            store(preferences = FakePreferences()),
            initialStatusIndicator = statusIndicator,
            legacyStatusIndicatorMasterOff = true,
        )

        assertEquals(statusIndicator, controller.state.statusIndicator)
        assertEquals(statusIndicator, controller.state.snapshot().statusIndicator)
        assertEquals(statusIndicator, controller.state.applied.statusIndicator)
        assertTrue(controller.legacyStatusIndicatorMasterOff)
        assertFalse(controller.hasUnsavedChanges)
    }

    @Test
    fun `preview font is the installed font when nothing is staged`() {
        fontFile.writeBytes(byteArrayOf(1, 2, 3))
        assertEquals(fontFile, controller().previewFontFile)
    }

    @Test
    fun `preview font is null when no font is installed`() {
        assertNull(controller().previewFontFile)
    }

    @Test
    fun `preview cursor follows property default and staged override`() {
        val controller = controller(FakePreferences(propertyCursorStyle = CursorStyle.BAR.value))
        assertEquals(CursorStyle.BAR, controller.previewCursorStyle)
        controller.state.setCursorStyle(CursorStyle.UNDERLINE)
        assertEquals(CursorStyle.UNDERLINE, controller.previewCursorStyle)
        controller.state.setCursorStyle(null)
        assertEquals(CursorStyle.BAR, controller.previewCursorStyle)
    }

    @Test
    fun `staged edits mark dirty without prefs writes`() {
        val preferences = FakePreferences()
        val display = FakeDisplayPreferences()
        val controller = controller(preferences, display)
        controller.state.setBackground(0xffffffff.toInt())
        controller.state.setFontSize(26)
        controller.state.setCursorStyle(CursorStyle.BAR)
        controller.state.display = controller.state.display.copy(dim = 10)
        controller.state.chrome = controller.state.chrome.copy(accent = 1)
        controller.state.layout = controller.state.layout.copy(cornerRadiusDp = 2)
        assertTrue(controller.hasUnsavedChanges)
        assertEquals(14, preferences.storedFontSize)
        assertNull(preferences.storedCursorStyle)
        assertEquals(0, display.writes)
        assertFalse(colorsFile.exists())
    }

    @Test
    fun `chosen font is previewed then staged, and replacing deletes the first candidate`() {
        val controller = controller()
        val first = temp.newFile("first.ttf").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val second = temp.newFile("second.ttf").apply { writeBytes(byteArrayOf(4, 5, 6)) }

        controller.chooseFont(first)
        assertEquals(first, controller.previewFontFile)
        assertTrue(controller.hasUnsavedChanges)
        assertFalse(fontFile.exists())

        controller.chooseFont(second)
        assertEquals(second, controller.previewFontFile)
        assertFalse("the replaced candidate must be deleted", first.exists())
        assertTrue(second.exists())
        assertFalse(fontFile.exists())
    }

    @Test
    fun `removing an installed font stays staged and discard deletes the pending candidate`() {
        fontFile.writeBytes(byteArrayOf(1, 2, 3))
        val controller = controller()
        val candidate = temp.newFile("candidate.ttf").apply { writeBytes(byteArrayOf(4, 5)) }
        controller.chooseFont(candidate)
        controller.discard()
        assertFalse(candidate.exists())
        assertTrue(fontFile.exists())
        assertEquals(fontFile, controller.previewFontFile)
        assertFalse(controller.hasUnsavedChanges)

        controller.removeFont()
        assertNull(controller.previewFontFile)
        assertTrue(controller.hasUnsavedChanges)
        assertTrue("font stays until apply", fontFile.exists())
    }

    @Test
    fun `removing a font that is not installed is not a change`() {
        val controller = controller()
        controller.removeFont()
        assertFalse(controller.hasUnsavedChanges)
        assertNull(controller.previewFontFile)
    }

    @Test
    fun `staging a background candidate marks dirty without touching prefs or active file`() {
        val display = FakeDisplayPreferences()
        val controller = controller(display = display)
        val candidate = temp.newFile("candidate.jpg").apply { writeBytes(byteArrayOf(1, 2)) }

        controller.stageBackgroundImage(candidate)

        assertTrue(controller.hasUnsavedChanges)
        assertEquals(candidate.absolutePath, controller.state.display.imagePath)
        assertEquals("image", controller.state.display.mode)
        assertTrue(controller.state.display.imagePresent)
        assertEquals(0, display.writes)
    }

    @Test
    fun `removing a staged background candidate deletes it and falls back to solid`() {
        val display = FakeDisplayPreferences()
        val controller = controller(display = display)
        val candidate = temp.newFile("candidate.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        controller.stageBackgroundImage(candidate)

        controller.removeBackgroundImage()

        assertFalse(candidate.exists())
        assertNull(controller.state.display.imagePath)
        assertEquals("solid", controller.state.display.mode)
        assertFalse(controller.state.display.imagePresent)
        assertFalse(controller.hasUnsavedChanges)
    }

    @Test
    fun `replacing a background candidate deletes the old candidate`() {
        val controller = controller()
        val first = temp.newFile("first.jpg").apply { writeBytes(byteArrayOf(1)) }
        val second = temp.newFile("second.jpg").apply { writeBytes(byteArrayOf(2)) }
        controller.stageBackgroundImage(first)
        controller.stageBackgroundImage(second)
        assertFalse(first.exists())
        assertTrue(second.exists())
        assertEquals(second.absolutePath, controller.state.display.imagePath)
    }

    @Test
    fun `discard deletes staged background candidate and restores applied image`() {
        val active = temp.newFile("active.jpg").apply { writeBytes(byteArrayOf(1)) }
        val display = FakeDisplayPreferences(modeValue = "image", imagePathValue = active.absolutePath, imageExistsValue = true)
        val controller = controller(display = display)
        val candidate = temp.newFile("candidate.jpg").apply { writeBytes(byteArrayOf(2)) }
        controller.stageBackgroundImage(candidate)

        controller.discard()

        assertFalse(candidate.exists())
        assertTrue(active.exists())
        assertEquals(active.absolutePath, controller.state.display.imagePath)
        assertFalse(controller.hasUnsavedChanges)
        assertEquals(0, display.writes)
    }

    @Test
    fun `publishApplied deletes only consumed candidates and keeps a newer staged candidate`() {
        val controller = controller()
        val consumedFont = temp.newFile("consumed.ttf").apply { writeBytes(byteArrayOf(1)) }
        val consumedBg = temp.newFile("consumed.jpg").apply { writeBytes(byteArrayOf(2)) }
        val newerFont = temp.newFile("newer.ttf").apply { writeBytes(byteArrayOf(3)) }
        controller.chooseFont(consumedFont)
        controller.stageBackgroundImage(consumedBg)
        controller.state.stagePendingFont(newerFont)

        controller.publishApplied(
            controller.state.snapshot(),
            keepDraft = true,
            consumed = AppearanceConsumed(
                fontSource = consumedFont,
                backgroundImage = consumedBg,
            ),
        )

        assertFalse(consumedFont.exists())
        assertFalse(consumedBg.exists())
        assertTrue(newerFont.exists())
        assertEquals(newerFont, controller.state.pendingFontSource)
        assertNull(controller.state.pendingBackgroundImage)
    }

    @Test
    fun `removing an applied background marks pending removal and keeps file until apply`() {
        val active = temp.newFile("active.jpg").apply { writeBytes(byteArrayOf(1)) }
        val display = FakeDisplayPreferences(modeValue = "image", imagePathValue = active.absolutePath, imageExistsValue = true)
        val controller = controller(display = display)

        controller.removeBackgroundImage()

        assertTrue(controller.state.removeBackgroundImagePending)
        assertTrue(active.exists())
        assertNull(controller.state.display.imagePath)
        assertTrue(controller.hasUnsavedChanges)
        assertEquals(0, display.writes)
    }
}
