package com.termux.app.ui.appearance

import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import com.termux.app.data.WallpaperSource
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PreviewBackdropTest {

    private fun display(
        mode: String = TerminalBackgroundMode.WALLPAPER,
        imagePresent: Boolean = false,
        dim: Int = 60,
        blur: Int = 0,
        opacity: Int = 100,
        fit: WallpaperFit = WallpaperFit.CROP,
        tintColor: Int = 0xFF000000.toInt(),
        tintAlpha: Int = 0,
    ) = DisplaySettings(
        mode = mode,
        imagePresent = imagePresent,
        dim = dim,
        blur = blur,
        opacity = opacity,
        marginEnabled = false,
        linkActionSheet = true,
        interfaceTransparency = 30,
        fit = fit,
        tintColor = tintColor,
        tintAlpha = tintAlpha,
    )

    @Test
    fun `picture opacity is the fraction drawn under tint and dim`() {
        assertEquals(1f, previewBackdrop(display(opacity = 100), TerminalBackgroundMode.WALLPAPER).pictureAlpha)
        assertEquals(0.5f, previewBackdrop(display(opacity = 50), TerminalBackgroundMode.WALLPAPER).pictureAlpha)
        assertEquals(0.1f, previewBackdrop(display(opacity = 0), TerminalBackgroundMode.WALLPAPER).pictureAlpha)
    }

    @Test
    fun `wallpaper keeps fit blur tint and dim settings`() {
        val backdrop = previewBackdrop(
            display(
                mode = TerminalBackgroundMode.WALLPAPER,
                dim = 60,
                blur = 12,
                opacity = 50,
                fit = WallpaperFit.FIT,
                tintColor = 0xFF112233.toInt(),
                tintAlpha = 40,
            ),
            TerminalBackgroundMode.WALLPAPER,
        )
        assertEquals(0.5f, backdrop.pictureAlpha)
        assertEquals(WallpaperFit.FIT, backdrop.fit)
        assertEquals(12, backdrop.blurDp)
        assertEquals(0xFF112233.toInt(), backdrop.tintColor)
        assertEquals(0.4f, backdrop.tintAlpha)
        assertEquals(0.6f, backdrop.dimAlpha)
    }

    @Test
    fun `solid mode ignores picture-only dim and tint`() {
        val backdrop = previewBackdrop(
            display(mode = TerminalBackgroundMode.SOLID, dim = 90, tintAlpha = 100),
            TerminalBackgroundMode.SOLID,
        )
        assertEquals(0f, backdrop.dimAlpha)
    }

    @Test
    fun `terminal preview line cap shrinks on short screens`() {
        assertEquals(4, previewLineCap(480))
        assertEquals(8, previewLineCap(800))
    }

    @Test
    fun `effective background mode falls back to solid when the image is absent`() {
        assertEquals(
            TerminalBackgroundMode.SOLID,
            effectiveBackgroundMode(display(mode = TerminalBackgroundMode.IMAGE, imagePresent = false), false),
        )
        assertEquals(
            TerminalBackgroundMode.IMAGE,
            effectiveBackgroundMode(display(mode = TerminalBackgroundMode.IMAGE, imagePresent = true), false),
        )
        assertEquals(
            TerminalBackgroundMode.IMAGE,
            effectiveBackgroundMode(display(mode = TerminalBackgroundMode.SOLID), imageModeRequested = true),
        )
        assertEquals(
            TerminalBackgroundMode.WALLPAPER,
            effectiveBackgroundMode(display(mode = TerminalBackgroundMode.WALLPAPER), false),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PreviewPaneTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `wallpaper preview loads the system wallpaper source`() {
        val calls = AtomicInteger()
        val loaded = CountDownLatch(1)
        val source = object : WallpaperSource {
            override fun systemWallpaper(): android.graphics.Bitmap {
                val bitmap = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
                calls.incrementAndGet()
                loaded.countDown()
                return bitmap
            }

            override fun customImage(path: String?): android.graphics.Bitmap? = null

            override fun downscaleForBlur(bitmap: android.graphics.Bitmap?, blurRadius: Float) = bitmap
        }
        val appearance = TerminalAppearance(
            colors = ColorSchemes.TERMUX_DEFAULT.colors,
            fontPath = null,
            fontSize = 14,
            cursorStyle = null,
            cursorBlinkRate = null,
        )
        val display = DisplaySettings(
            mode = TerminalBackgroundMode.WALLPAPER,
            imagePresent = false,
            dim = 60,
            blur = 12,
            opacity = 50,
            marginEnabled = false,
            linkActionSheet = true,
            interfaceTransparency = 30,
            fit = WallpaperFit.FILL,
            tintColor = 0xFF112233.toInt(),
            tintAlpha = 40,
        )
        compose.setContent {
            TermuxShellTheme {
                PreviewPane(
                    appearance = appearance,
                    cursorStyle = CursorStyle.BLOCK,
                    fontFamily = FontFamily.Monospace,
                    previewLines = listOf("line"),
                    display = display,
                    backgroundMode = TerminalBackgroundMode.WALLPAPER,
                    wallpaperSource = source,
                )
            }
        }
        compose.waitForIdle()
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()

        org.junit.Assert.assertTrue(
            "wallpaper source was not read",
            loaded.await(5, TimeUnit.SECONDS),
        )
        org.junit.Assert.assertTrue("wallpaper source was not read", calls.get() > 0)
    }

    @Test
    fun `preview uses the passed effective mode instead of raw display mode`() {
        val appearance = TerminalAppearance(
            colors = ColorSchemes.TERMUX_DEFAULT.colors,
            fontPath = null,
            fontSize = 14,
            cursorStyle = null,
            cursorBlinkRate = null,
        )
        val display = DisplaySettings(
            mode = TerminalBackgroundMode.IMAGE,
            imagePresent = false,
            dim = 60,
            blur = 0,
            opacity = 100,
            marginEnabled = false,
            linkActionSheet = true,
            interfaceTransparency = 30,
        )
        assertNotEquals(
            "missing image must not use the raw image mode",
            TerminalBackgroundMode.IMAGE,
            effectiveBackgroundMode(display, false),
        )
    }
}
