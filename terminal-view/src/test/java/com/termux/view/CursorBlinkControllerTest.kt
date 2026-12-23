package com.termux.view

import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class CursorStubOutput : TerminalOutput() {
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String, newTitle: String) {}
    override fun onCopyTextToClipboard(text: String) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}

private class FakeScheduler : FrameScheduler {
    var posted = 0
    var callback: (() -> Unit)? = null
    override fun post(callback: () -> Unit) {
        posted++
        this.callback = callback
    }
    override fun remove(callback: () -> Unit) {
        if (this.callback === callback) this.callback = null
    }
    fun tick() {
        callback?.invoke()
    }
}

class CursorBlinkControllerTest {

    private var now = 0L
    private val scheduler = FakeScheduler()
    private val emulator = TerminalEmulator(CursorStubOutput(), 20, 6, 10, 20, 0, null)
    private var draws = 0
    private val controller = CursorBlinkController(scheduler, { now }) { _, _, _, _ -> draws++ }
        .apply { this.emulator = this@CursorBlinkControllerTest.emulator }

    private fun append(text: String) {
        val bytes = text.toByteArray()
        emulator.append(bytes, bytes.size)
    }

    @Test
    fun cursorMoveStartsEasingOnlyWhenAllowed() {
        controller.updateBeforeRender(blinkEnabled = true, easeable = true)
        append("\r\n")
        controller.updateBeforeRender(blinkEnabled = true, easeable = true)

        assertTrue(controller.easing)
        assertTrue(scheduler.posted > 0)
    }

    @Test
    fun removeAnimationsKeepsTheCursorSteady() {
        controller.animatorScale = 0f
        controller.updateBeforeRender(blinkEnabled = true, easeable = true)
        append("\r\n")
        controller.updateBeforeRender(blinkEnabled = true, easeable = true)

        assertFalse(controller.easing)
        assertFalse(controller.blinkRunning)
        assertEquals(1f, controller.alpha, 0.001f)
    }

    @Test
    fun stopResetsAndStopsReposting() {
        controller.updateBeforeRender(blinkEnabled = true, easeable = true)
        append("\r\n")
        controller.updateBeforeRender(blinkEnabled = true, easeable = true)
        controller.stop()
        val postedAfterStop = scheduler.posted
        scheduler.tick()

        assertEquals(1f, controller.alpha, 0.001f)
        assertFalse(controller.easing)
        assertEquals(postedAfterStop, scheduler.posted)
    }

    @Test
    fun blinkFrameFadesAtHalfPeriod() {
        controller.blinkRate = 500
        controller.startBlinking()
        now += 500
        scheduler.tick()

        assertEquals(0f, controller.alpha, 0.001f)
        assertTrue(draws > 0)
    }

    @Test
    fun resetKeepsTheBlinkLoopAlive() {
        controller.blinkRate = 500
        controller.startBlinking()
        now += 100
        scheduler.tick()
        controller.reset()
        val posted = scheduler.posted
        scheduler.tick()

        assertTrue(controller.blinkRunning)
        assertTrue("reset must not cancel the loop", scheduler.posted > posted)
    }

    @Test
    fun firstFrameIsFullyVisible() {
        controller.blinkRate = 500
        controller.startBlinking()
        scheduler.tick()

        assertEquals(1f, controller.alpha, 0.001f)
    }

    @Test
    fun scaleRebaseKeepsTheFadePhase() {
        controller.blinkRate = 500
        controller.startBlinking()
        now += 500
        scheduler.tick()
        val midPhase = controller.alpha

        controller.animatorScale = 2f
        scheduler.tick()

        assertEquals(midPhase, controller.alpha, 0.01f)
    }

    @Test
    fun nullEmulatorKeepsTheLoopAlive() {
        controller.blinkRate = 500
        controller.startBlinking()
        controller.emulator = null
        val posted = scheduler.posted
        now += 100
        scheduler.tick()

        assertTrue("a rebind gap must not kill the loop", scheduler.posted > posted)
    }

    @Test
    fun hiddenCursorStopsPostingAndDrawingUntilVisible() {
        controller.blinkRate = 500
        controller.startBlinking()
        scheduler.tick()
        val postedBeforeHide = scheduler.posted
        val drawsBeforeHide = draws

        append("\u001B[?25l")
        scheduler.tick()
        assertEquals("a hidden cursor must not repost frames", postedBeforeHide, scheduler.posted)
        assertEquals("a hidden cursor must not invalidate", drawsBeforeHide, draws)

        append("\u001B[?25h")
        controller.updateBeforeRender(blinkEnabled = true, easeable = false)
        assertTrue("showing the cursor resumes the blink loop", scheduler.posted > postedBeforeHide)
        scheduler.tick()
        assertTrue("visible frames invalidate again", draws > drawsBeforeHide)
    }

    @Test
    fun startBlinkingWhileHiddenWaitsForVisibility() {
        controller.blinkRate = 500
        append("\u001B[?25l")

        controller.startBlinking()
        assertEquals("a hidden cursor must not schedule a blink frame", 0, scheduler.posted)

        append("\u001B[?25h")
        controller.updateBeforeRender(blinkEnabled = true, easeable = false)
        assertTrue(controller.blinkRunning)
        assertTrue(scheduler.posted > 0)
    }

    @Test
    fun hiddenCursorDoesNotStartEasingOrPostFrames() {
        controller.updateBeforeRender(blinkEnabled = true, easeable = true)
        append("\u001B[?25l")
        append("\r\n")
        val postedBefore = scheduler.posted

        controller.updateBeforeRender(blinkEnabled = true, easeable = true)

        assertFalse(controller.easing)
        assertEquals(postedBefore, scheduler.posted)
        assertEquals(1f, controller.displayRow, 0.001f)
    }

    @Test
    fun cursorOnlyFrameIsOneShot() {
        controller.markCursorOnlyFrame()
        assertTrue(controller.consumeCursorOnlyFrame())
        assertFalse(controller.consumeCursorOnlyFrame())
    }
}
