package com.termux.app.ui.appearance

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File

private class ScreenTestAppearancePreferences : AppearancePreferences {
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

private class ScreenTestDisplayPreferences : DisplayPreferences {
    override fun getMode(): String = "solid"
    override fun setMode(value: String) {}
    override fun getImagePath(): String? = null
    override fun setImagePath(value: String?) {}
    override fun getDim(): Int = 60
    override fun setDim(value: Int) {}
    override fun getBlur(): Int = 0
    override fun setBlur(value: Int) {}
    override fun getOpacity(): Int = 100
    override fun setOpacity(value: Int) {}
    override fun isMarginEnabled(): Boolean = false
    override fun setMarginEnabled(value: Boolean) {}
    override fun isLinkActionSheetEnabled(): Boolean = true
    override fun setLinkActionSheetEnabled(value: Boolean) {}
    override fun getInterfaceTransparency(): Int = 30
    override fun setInterfaceTransparency(value: Int) {}
    override fun imageExists(path: String): Boolean = false
}

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private fun controller(): AppearanceController {
        val store = AppearanceStore(
            colorsFile = File(temp.root, "colors.properties"),
            fontFile = File(temp.root, "font.ttf"),
            preferences = ScreenTestAppearancePreferences(),
        )
        return AppearanceController(store, ScreenTestDisplayPreferences())
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp", fontScale = 2.0f)
    fun `appearance tabs remain reachable at 200 percent font scale`() {
        val controller = controller()
        compose.setContent {
            TermuxShellTheme {
                AppearanceScreen(
                    controller = controller,
                    fontSizeRange = 10..30,
                    previewLines = listOf("sample"),
                    onPickFont = {},
                    onImport = {},
                    onExport = {},
                    onPickBackgroundImage = {},
                    onRemoveBackgroundImage = {},
                    onApply = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Status indicator").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("A temporary card shown for the session events you enable.").assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp", fontScale = 1.0f)
    fun `status indicator and controls tabs are reachable at default font scale`() {
        assertTabsReachable()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp", fontScale = 1.3f)
    fun `status indicator and controls tabs are reachable at 130 percent font scale`() {
        assertTabsReachable()
    }

    private fun assertTabsReachable() {
        val controller = controller()
        compose.setContent {
            TermuxShellTheme {
                AppearanceScreen(
                    controller = controller,
                    fontSizeRange = 10..30,
                    previewLines = listOf("sample"),
                    onPickFont = {},
                    onImport = {},
                    onExport = {},
                    onPickBackgroundImage = {},
                    onRemoveBackgroundImage = {},
                    onApply = {},
                )
            }
        }
        compose.waitForIdle()

        val terminalBounds = compose.onNodeWithText("Terminal").getUnclippedBoundsInRoot()
        val statusLabel = compose.onNodeWithText("Status indicator")
        val statusBounds = statusLabel.getUnclippedBoundsInRoot()
        assertEquals(
            "Status indicator label wraps or clips inside its tab",
            (terminalBounds.bottom - terminalBounds.top).value,
            (statusBounds.bottom - statusBounds.top).value,
            0.5f,
        )
        statusLabel.performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("A temporary card shown for the session events you enable.").assertExists()

        compose.onNodeWithText("Controls").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Edit session-bar buttons and extra-key pages.").assertExists()
    }

    @Test
    fun `editing one section does not recompose the screen body`() {
        val controller = controller()
        var screenCompositions = 0
        compose.setContent {
            TermuxShellTheme {
                AppearanceScreen(
                    controller = controller,
                    fontSizeRange = 10..30,
                    previewLines = listOf("sample"),
                    onPickFont = {},
                    onImport = {},
                    onExport = {},
                    onPickBackgroundImage = {},
                    onRemoveBackgroundImage = {},
                    onApply = {},
                    onScreenComposition = { screenCompositions++ },
                )
            }
        }
        compose.waitForIdle()
        val baseline = screenCompositions
        assertTrue("screen did not compose", baseline > 0)

        controller.state.statusIndicator = controller.state.statusIndicator.copy(enabled = false)
        compose.waitForIdle()

        compose.onNodeWithTag(AppearanceTags.UNSAVED_CHANGES).assertExists()
        assertEquals("editing the draft recomposed the screen body", baseline, screenCompositions)
    }
}
