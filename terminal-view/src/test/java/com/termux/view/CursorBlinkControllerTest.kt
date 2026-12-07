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
    fun cursorOnlyFrameIsOneShot() {
        controller.markCursorOnlyFrame()
        assertTrue(controller.consumeCursorOnlyFrame())
        assertFalse(controller.consumeCursorOnlyFrame())
    }
}
