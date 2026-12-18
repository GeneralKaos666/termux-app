package com.termux.app.ui.appearance

import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.calculateInSampleSize
import com.termux.app.domain.appearance.DisplayPreferences
import org.junit.Assert.assertEquals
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

private class PreviewDisplayPreferences : DisplayPreferences {
    override fun getMode() = "image"
    override fun setMode(value: String) {}
    override fun getImagePath() = "/staged/background.jpg"
    override fun setImagePath(value: String?) {}
    override fun getDim() = 60
    override fun setDim(value: Int) {}
    override fun getBlur() = 0
    override fun setBlur(value: Int) {}
    override fun getOpacity() = 100
    override fun setOpacity(value: Int) {}
    override fun isMarginEnabled() = false
    override fun setMarginEnabled(value: Boolean) {}
    override fun isLinkActionSheetEnabled() = true
    override fun setLinkActionSheetEnabled(value: Boolean) {}
    override fun getInterfaceTransparency() = 30
    override fun setInterfaceTransparency(value: Int) {}
    override fun imageExists(path: String) = true
}

private class PreviewAppearancePreferences : AppearancePreferences {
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

/**
 * The background preview must not decode a multi-megabyte picture on the main thread: the sample
 * size keeps a 32 MiB [com.termux.app.data.appearance.BackgroundImageStore] file small enough to
 * draw, and the decode itself runs on the IO dispatcher.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackgroundPreviewDecodeTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a large source is sampled down for the preview`() {
        assertEquals(
            "4032x3024 must be halved until it fits twice the 120px preview",
            32,
            calculateInSampleSize(sourceWidth = 4032, sourceHeight = 3024, targetWidth = 120, targetHeight = 120),
        )
        assertTrue(4032 / 32 <= 120 * 2)
    }

    @Test
    fun `a source already near the target is not sampled`() {
        assertEquals(
            1,
            calculateInSampleSize(sourceWidth = 200, sourceHeight = 200, targetWidth = 120, targetHeight = 120),
        )
    }

    @Test
    fun `the preview decodes off the main looper for a sampled target`() {
        val image = File(temp.root, "background.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val decodedOn = AtomicReference<Thread?>()
        val decodedTarget = AtomicInteger(-1)
        val decoded = CountDownLatch(1)
        val decoder = BackgroundPreviewDecoder { _, targetWidthPx, _ ->
            decodedOn.set(Thread.currentThread())
            decodedTarget.set(targetWidthPx)
            decoded.countDown()
            null
        }

        val store = AppearanceStore(
            colorsFile = File(temp.root, ".termux/colors.properties"),
            fontFile = File(temp.root, ".termux/font.ttf"),
            preferences = PreviewAppearancePreferences(),
        )
        val controller = AppearanceController(store, PreviewDisplayPreferences())
        compose.setContent {
            AppearanceScreen(
                controller = controller,
                fontSizeRange = 10..30,
                onPickFont = {},
                onImport = {},
                onExport = {},
                onPickBackgroundImage = {},
                onRemoveBackgroundImage = {},
                onDisplayChanged = {},
                onApply = {},
                onDiscard = {},
                backgroundPreviewDecoder = decoder,
            )
        }
        compose.onNodeWithText("Terminal background").performScrollTo().performClick()
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("the preview never decoded ${image.name}", decoded.await(5, TimeUnit.SECONDS))
        assertNotSame(
            "the preview decoded on the main looper",
            Looper.getMainLooper().thread,
            decodedOn.get(),
        )
        assertTrue("the preview asked for no target width", decodedTarget.get() > 0)
    }
}
