package com.termux.terminal

import com.generalkaos666.terminal.core.KittyAnimationState
import com.generalkaos666.terminal.core.TerminalImage
import com.generalkaos666.terminal.core.TerminalImageFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The facade's view of kitty animation metadata, independent of Android bitmaps. */
class ImageAnimationInfoTest {

    private fun pixels(seed: Int): ByteArray =
        ByteArray(2 * 2 * 4) { index -> (seed + index).toByte() }

    private fun animatedImage(id: Int, loops: Int): TerminalImage = TerminalImage(
        id = id,
        widthPx = 2,
        heightPx = 2,
        rgbaBytes = pixels(0),
        version = 1,
        frames = listOf(
            TerminalImageFrame(frameNumber = 2, widthPx = 2, heightPx = 2, rgbaBytes = pixels(16), gapMs = 30),
        ),
        rootGapMs = 40,
        loopCount = loops,
        animationState = KittyAnimationState.RUNNING,
    )

    @Test
    fun exposesFrameCountGapsAndLoopPolicy() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        emu.johNan.getScreenBuffer().storeImage(animatedImage(7, loops = 1))
        emu.johNan.snapshotScreenState()

        val info = emu.screen.getAnimatedImages().single()
        assertEquals(7, info.imageId)
        assertEquals(2, info.frameCount)
        assertEquals(1, info.loopCount)
        assertTrue(info.running)
        assertEquals(listOf(40, 30), info.frameGapsMs)
    }

    @Test
    fun stoppedMultiFrameImageIsReturnedForLastFrameRetention() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val img = animatedImage(9, loops = 1).copyWithAnimation(
            animationState = KittyAnimationState.STOPPED,
            version = 2,
        )
        emu.johNan.getScreenBuffer().storeImage(img)
        emu.johNan.snapshotScreenState()

        val info = emu.screen.getAnimatedImages().single()
        assertEquals(9, info.imageId)
        assertEquals(false, info.running)
        assertEquals(2L, info.version)
    }

    @Test
    fun staticSingleFrameImageIsExcluded() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
        val still = TerminalImage(
            id = 8,
            widthPx = 2,
            heightPx = 2,
            rgbaBytes = pixels(0),
            version = 1,
            animationState = KittyAnimationState.STOPPED,
        )
        emu.johNan.getScreenBuffer().storeImage(still)
        emu.johNan.snapshotScreenState()

        assertTrue(emu.screen.getAnimatedImages().isEmpty())
    }
}
