package com.termux.app.ui.backup

import android.os.Handler
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class MainThreadGateTest {

    private val handler = Handler(Looper.getMainLooper())

    @Test
    fun `a value produced before the timeout is returned`() {
        val result = AtomicReference<String?>(null)
        val thread = Thread {
            result.set(MainThreadGate.run(handler, 5_000, block = { "session" }, discard = {}))
        }
        thread.start()
        Thread.sleep(50)
        shadowOf(Looper.getMainLooper()).idle()
        thread.join(5_000)

        assertEquals("session", result.get())
    }

    @Test
    fun `a timeout returns null and never runs the block`() {
        var ran = false
        val result = AtomicReference<String?>("unset")

        result.set(
            MainThreadGate.run(
                handler,
                timeoutMs = 20,
                block = { ran = true; "session" },
                discard = {},
            ),
        )

        assertNull(result.get())
        assertEquals(false, ran)
    }

    @Test
    fun `a rejected post returns at once instead of waiting out the timeout`() {
        val looperThread = android.os.HandlerThread("gate-quitting").apply { start() }
        val quitting = Handler(looperThread.looper)
        looperThread.quitSafely()
        var ran = false

        val started = System.nanoTime()
        val result = MainThreadGate.run(
            quitting,
            timeoutMs = 30_000,
            block = { ran = true; "session" },
            discard = {},
        )
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertNull(result)
        assertEquals("a rejected runnable must never run", false, ran)
        assertTrue("blocked for ${elapsedMs}ms on a dead looper", elapsedMs < 5_000)
    }
}
