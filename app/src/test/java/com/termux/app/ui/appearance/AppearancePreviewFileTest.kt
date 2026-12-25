package com.termux.app.ui.appearance

import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearancePreviewFileTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private class RecordingFileStatProvider : PreviewFileStatProvider {
        val calls = AtomicInteger()
        val lastCallThread = AtomicReference<Thread?>()
        val called = CountDownLatch(1)
        val stat = PreviewFileStat(1234L, 99L)

        override fun stat(path: String): PreviewFileStat {
            calls.incrementAndGet()
            lastCallThread.set(Thread.currentThread())
            called.countDown()
            return stat
        }
    }

    private fun imageFile(): File =
        File(temp.root, "background.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

    @Test
    fun `background preview reads file stat off the main thread`() {
        val provider = RecordingFileStatProvider()
        val file = imageFile()
        compose.setContent {
            TermuxShellTheme {
                BackgroundImagePreview(
                    path = file.absolutePath,
                    decoder = BackgroundPreviewDecoder { _, _, _ -> null },
                    fileStatProvider = provider,
                )
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("file stat was never read", provider.called.await(5, TimeUnit.SECONDS))
        assertTrue("file stat was read more than once", provider.calls.get() >= 1)
        assertNotSame(
            "file stat ran on the main thread",
            Looper.getMainLooper().thread,
            provider.lastCallThread.get(),
        )
    }

    @Test
    fun `terminal preview image reads file stat off the main thread`() {
        val provider = RecordingFileStatProvider()
        val file = imageFile()
        val appearance = TerminalAppearance(
            colors = ColorSchemes.TERMUX_DEFAULT.colors,
            fontPath = null,
            fontSize = 14,
            cursorStyle = null,
            cursorBlinkRate = null,
        )
        val display = DisplaySettings(
            mode = TerminalBackgroundMode.IMAGE,
            imagePresent = true,
            dim = 60,
            blur = 0,
            opacity = 100,
            marginEnabled = false,
            linkActionSheet = true,
            interfaceTransparency = 30,
            imagePath = file.absolutePath,
        )
        compose.setContent {
            TermuxShellTheme {
                PreviewPane(
                    appearance = appearance,
                    cursorStyle = CursorStyle.BLOCK,
                    fontFamily = FontFamily.Monospace,
                    previewLines = listOf("line"),
                    display = display,
                    backgroundMode = TerminalBackgroundMode.IMAGE,
                    fileStatProvider = provider,
                )
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("file stat was never read", provider.called.await(5, TimeUnit.SECONDS))
        assertTrue("file stat was read more than once", provider.calls.get() >= 1)
        assertNotSame(
            "file stat ran on the main thread",
            Looper.getMainLooper().thread,
            provider.lastCallThread.get(),
        )
    }
}
