package com.termux.app.ui.appearance

import android.os.Looper
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import java.io.File

private class ScreenDisplayPreferences(
    var modeValue: String = "solid",
    var imagePathValue: String? = null,
    var imageValue: Boolean = false,
    var dimValue: Int = 60,
    var blurValue: Int = 0,
    var opacityValue: Int = 100,
    var marginValue: Boolean = false,
) : DisplayPreferences {
    var linkActionSheetValue = true
    var transparencyValue = 30
    var writes = 0
    override fun getMode() = modeValue
    override fun setMode(value: String) { writes++; modeValue = value }
    override fun getImagePath() = imagePathValue
    override fun setImagePath(value: String?) { writes++; imagePathValue = value }
    override fun getDim() = dimValue
    override fun setDim(value: Int) { writes++; dimValue = value }
    override fun getBlur() = blurValue
    override fun setBlur(value: Int) { writes++; blurValue = value }
    override fun getOpacity() = opacityValue
    override fun setOpacity(value: Int) { writes++; opacityValue = value }
    override fun isMarginEnabled() = marginValue
    override fun setMarginEnabled(value: Boolean) { writes++; marginValue = value }
    override fun isLinkActionSheetEnabled() = linkActionSheetValue
    override fun setLinkActionSheetEnabled(value: Boolean) { writes++; linkActionSheetValue = value }
    override fun getInterfaceTransparency() = transparencyValue
    override fun setInterfaceTransparency(value: Int) { writes++; transparencyValue = value }
    override fun imageExists(path: String) = imageValue
}

private class ScreenAppearancePreferences : AppearancePreferences {
    override fun getFontSize(): Int = 14
    override fun setFontSize(size: Int) {}
    override fun getCursorStyleOverride(): Int? = null
    override fun getDefaultCursorStyle(): Int? = null
    override fun setCursorStyle(style: Int?) {}
    override fun getCursorBlinkRateOverride(): Int? = null
    override fun setCursorBlinkRate(rate: Int?) {}
    override fun getLigatures(): Boolean = true
    override fun setLigatures(enabled: Boolean) {}
}

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceDisplayScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private fun showScreen(
        display: ScreenDisplayPreferences,
        expandedSections: List<String> = listOf("Terminal background", "Terminal padding"),
        onPickBackgroundImage: () -> Unit = {},
    ): AppearanceController {
        val store = AppearanceStore(
            colorsFile = File(temp.root, ".termux/colors.properties"),
            fontFile = File(temp.root, ".termux/font.ttf"),
            preferences = ScreenAppearancePreferences(),
        )
        val controller = AppearanceController(
            store,
            display,
            ChromeThemeSettings(),
            LayoutSettings(),
        )
        compose.setContent {
            AppearanceScreen(
                controller = controller,
                fontSizeRange = 10..30,
                onPickFont = {},
                onImport = {},
                onExport = {},
                onPickBackgroundImage = onPickBackgroundImage,
                onRemoveBackgroundImage = controller::removeBackgroundImage,
                onApply = {},
            )
        }
        expandedSections.forEach { label ->
            compose.onNodeWithText(label).performScrollTo().performClick()
        }
        shadowOf(Looper.getMainLooper()).idle()
        return controller
    }

    @Test
    fun `solid mode hides picture-only controls and drops opacity from the summary`() {
        showScreen(ScreenDisplayPreferences(modeValue = "solid"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_DIM).assertDoesNotExist()
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_BLUR).assertDoesNotExist()
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_OPACITY).assertDoesNotExist()
        compose.onNodeWithTag("background_tint_alpha").assertDoesNotExist()
        compose.onNodeWithText("Picture fit").assertDoesNotExist()
        compose.onNodeWithText("Solid colour · opacity 100%").assertDoesNotExist()
    }

    @Test
    fun `wallpaper mode keeps picture-only controls and shows opacity`() {
        showScreen(ScreenDisplayPreferences(modeValue = "wallpaper"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_DIM).assertExists()
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_BLUR).assertExists()
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_OPACITY).assertExists()
        compose.onNodeWithTag("background_tint_alpha").assertExists()
        compose.onNodeWithText("Picture fit").assertExists()
        compose.onNodeWithText("System wallpaper · opacity 100%").assertExists()
    }

    @Test
    fun `solid mode hides the image controls`() {
        showScreen(ScreenDisplayPreferences(modeValue = "solid"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_CHOOSE_IMAGE).assertDoesNotExist()
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_REMOVE_IMAGE).assertDoesNotExist()
    }

    @Test
    fun `image mode shows the image controls`() {
        showScreen(ScreenDisplayPreferences(modeValue = "image", imagePathValue = "/tmp/bg.jpg", imageValue = true))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_CHOOSE_IMAGE).assertExists()
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_REMOVE_IMAGE).assertExists()
    }

    @Test
    fun `image mode without a file falls back to solid in the UI`() {
        showScreen(ScreenDisplayPreferences(modeValue = "image", imageValue = false))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_CHOOSE_IMAGE).assertDoesNotExist()
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_REMOVE_IMAGE).assertDoesNotExist()
    }

    @Test
    fun `selecting image mode without a file reveals the picker without changing the draft`() {
        val controller = showScreen(ScreenDisplayPreferences(modeValue = "solid"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_MODE_IMAGE)
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)

        assertEquals("solid", controller.state.display.mode)
        assertFalse(controller.hasUnsavedChanges)
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_CHOOSE_IMAGE).assertExists()
    }

    @Test
    fun `an image file shows its preview`() {
        val image = File(temp.root, "background.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        showScreen(
            ScreenDisplayPreferences(
                modeValue = "image",
                imagePathValue = image.absolutePath,
                imageValue = true,
            ),
        )

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_PREVIEW).assertExists()
    }

    @Test
    fun `a staged background image shows the controls without writing preferences`() {
        val display = ScreenDisplayPreferences(modeValue = "solid")
        val controller = showScreen(display)
        val candidate = File(temp.root, "candidate.jpg").apply { writeBytes(byteArrayOf(1, 2)) }

        controller.stageBackgroundImage(candidate)
        compose.waitForIdle()

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_REMOVE_IMAGE).assertExists()
        assertTrue(controller.hasUnsavedChanges)
        assertEquals(0, display.writes)
    }

    @Test
    fun `removing a background image stages solid mode and keeps the file until apply`() {
        val active = File(temp.root, "active.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        val display = ScreenDisplayPreferences(
            modeValue = "image",
            imagePathValue = active.absolutePath,
            imageValue = true,
        )
        val controller = showScreen(display)

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_REMOVE_IMAGE)
            .performScrollTo()
            .performClick()

        assertTrue(active.exists())
        assertEquals("solid", controller.state.display.mode)
        assertEquals(null, controller.state.display.imagePath)
        assertTrue(controller.hasUnsavedChanges)
        assertEquals(0, display.writes)
    }

    @Test
    fun `the picture sliders show the existing summaries`() {
        showScreen(ScreenDisplayPreferences(modeValue = "wallpaper"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_DIM)
            .performScrollTo()
        compose.onNodeWithText("Darkens the background picture to keep text readable. Percentage: 60")
            .assertExists()
    }

    @Test
    fun `an unchanged slider release does not mark dirty`() {
        val controller = showScreen(ScreenDisplayPreferences(modeValue = "wallpaper"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_DIM)
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(60f) }

        assertFalse(controller.hasUnsavedChanges)
    }

    @Test
    fun `a slider exposes its label to accessibility`() {
        showScreen(ScreenDisplayPreferences(modeValue = "wallpaper"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_DIM)
            .performScrollTo()
            .assertContentDescriptionEquals("Background dim")
    }

    @Test
    fun `background sliders expose the XML ranges`() {
        showScreen(ScreenDisplayPreferences(modeValue = "wallpaper"))

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_DIM)
            .assertRangeInfoEquals(ProgressBarRangeInfo(60f, 0f..90f))
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_BLUR)
            .assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..25f))
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_OPACITY)
            .assertRangeInfoEquals(ProgressBarRangeInfo(100f, 10f..100f))
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("App transparency").performScrollTo().performClick()
        compose.onNodeWithTag(AppearanceTags.DISPLAY_INTERFACE_TRANSPARENCY)
            .assertRangeInfoEquals(ProgressBarRangeInfo(30f, 0f..100f))
    }

    @Test
    fun `tapping a slider value opens exact entry and stages the typed value`() {
        val controller = showScreen(ScreenDisplayPreferences(modeValue = "wallpaper"))
        compose.onNodeWithTag(AppearanceTags.BACKGROUND_DIM)
            .performScrollTo()
            .assertExists()
        compose.onNodeWithTag("${AppearanceTags.BACKGROUND_DIM}_value").performScrollTo().performClick()
        compose.onNodeWithTag(AppearanceTags.VALUE_EDIT_FIELD).assertExists()
        compose.onNodeWithTag(AppearanceTags.VALUE_EDIT_FIELD).performTextReplacement("25")
        compose.onNodeWithTag(AppearanceTags.VALUE_EDIT_CONFIRM).performClick()
        compose.waitForIdle()

        assertEquals(25, controller.state.display.dim)
        assertTrue(controller.hasUnsavedChanges)
    }

    @Test
    fun `high transparency warns low contrast and preview matches runtime alpha`() {
        val display = ScreenDisplayPreferences().apply { transparencyValue = 80 }
        showScreen(display, expandedSections = emptyList())

        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("App transparency").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("80% transparent · low contrast").assertExists()
        compose.onNodeWithTag("appearance_chrome_transparency_warning")
            .performScrollTo()
            .assertExists()
        assertEquals(0f, appThemePreviewAlpha(100), 0f)
        assertEquals(0.2f, appThemePreviewAlpha(80), 0.01f)
    }

    @Test
    fun `margin switch reflects the stored value`() {
        showScreen(ScreenDisplayPreferences(marginValue = true))

        compose.onNodeWithTag(AppearanceTags.DISPLAY_MARGIN).assertIsOn()
    }

    @Test
    fun `margin switch is off when the stored value is off`() {
        showScreen(ScreenDisplayPreferences(marginValue = false))

        compose.onNodeWithTag(AppearanceTags.DISPLAY_MARGIN).assertIsOff()
    }

    @Test
    fun `changing the mode stages the new display state without writing`() {
        val display = ScreenDisplayPreferences(modeValue = "solid")
        val controller = showScreen(display)

        compose.onNodeWithTag(AppearanceTags.BACKGROUND_MODE_WALLPAPER)
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)

        assertEquals("wallpaper", controller.state.display.mode)
        assertTrue(controller.hasUnsavedChanges)
        assertEquals(0, display.writes)
    }
}
