package com.termux.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.data.customization.CustomizationStore
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.ui.ChamferCornerShape
import org.junit.After
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** The shell theme must provide readable default text, not the platform black. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxShellThemeTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `default content color contrasts against the shell background`() {
        var contentColor = Color.Unspecified
        var backgroundColor = Color.Unspecified
        compose.setContent {
            TermuxShellTheme {
                contentColor = LocalContentColor.current
                backgroundColor = MaterialTheme.colorScheme.background
            }
        }
        compose.waitForIdle()

        assertTrue(
            "content colour $contentColor on $backgroundColor must reach 4.5:1",
            contrast(contentColor, backgroundColor) >= 4.5f,
        )
    }

    @Test
    fun `the shell provides its own type and shape tokens`() {
        var titleSize = 0.sp
        var largeShape: Shape = RectangleShape
        compose.setContent {
            TermuxShellTheme {
                titleSize = MaterialTheme.typography.titleLarge.fontSize
                largeShape = MaterialTheme.shapes.large
            }
        }
        compose.waitForIdle()

        assertEquals(20.sp, titleSize)
        // LayoutSettings defaults to 24 dp, and every shape role follows the corner setting.
        assertEquals(RoundedCornerShape(24.dp), largeShape)
    }

    @After
    fun clearCustomization() {
        CustomizationProvider.repository = null
    }

    private fun install(cornerStyle: CornerStyle, radiusDp: Int) {
        val store = object : CustomizationStore {
            override fun load(defaultMode: AppearanceMode) = AppCustomization(
                layout = LayoutSettings(cornerStyle = cornerStyle, cornerRadiusDp = radiusDp),
            )
            override fun saveChrome(settings: ChromeThemeSettings) = Unit
            override fun saveLayout(settings: LayoutSettings) = Unit
            override fun saveStatusIndicator(settings: StatusIndicatorSettings) = Unit
        }
        CustomizationProvider.repository = CustomizationRepository(
            store = store,
            defaultMode = AppearanceMode.DARK,
            readTerminalColors = { ColorSchemes.TERMUX_DEFAULT.colors },
        )
    }

    @Test
    fun `a custom radius reaches every shape role`() {
        install(CornerStyle.ROUNDED, radiusDp = 12)
        var shape: Shape = RectangleShape
        compose.setContent {
            TermuxShellTheme {
                shape = MaterialTheme.shapes.medium
            }
        }
        compose.waitForIdle()

        assertEquals(RoundedCornerShape(12.dp), shape)
    }

    @Test
    fun `a cut corner reaches every shape role`() {
        install(CornerStyle.CUT, radiusDp = 12)
        var shape: Shape = RectangleShape
        compose.setContent {
            TermuxShellTheme {
                shape = MaterialTheme.shapes.extraLarge
            }
        }
        compose.waitForIdle()

        assertEquals(ChamferCornerShape(12), shape)
    }

    private fun contrast(a: Color, b: Color): Float {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun luminance(color: Color): Float {
        fun channel(value: Float): Float =
            if (value <= 0.03928f) value / 12.92f
            else Math.pow(((value + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        return 0.2126f * channel(color.red) +
            0.7152f * channel(color.green) +
            0.0722f * channel(color.blue)
    }
}
