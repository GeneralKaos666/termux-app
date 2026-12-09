package com.termux.app.terminal

import android.graphics.Bitmap
import com.termux.app.ui.background.TerminalBackgroundState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * The terminal background reload rules: a forced reload drops the current picture before the decode
 * starts, and below API 31 a changed blur radius has to reload because the blur is baked into the
 * bitmap by the load-time downscale.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TerminalBackgroundControllerTest {

    @Test
    fun forceReloadClearsTheBitmapBeforeLoading() = runBlocking {
        val state = TerminalBackgroundState()
        state.update(bitmap(), 60)

        val release = CompletableDeferred<Unit>()
        val loaded = bitmap()
        var calls = 0
        val controller = TerminalBackgroundController(
            scope = this,
            state = state,
            prefs = { prefs(blur = 0) },
            loader = { _, _ ->
                calls++
                release.await()
                loaded
            },
        )

        controller.sync(forceReload = true)

        // The clear is synchronous: it must not wait for the decode.
        assertNull(state.bitmap)

        release.complete(Unit)
        withTimeout(5_000) { while (state.bitmap == null) delay(10) }
        assertEquals(1, calls)
        assertSame(loaded, state.bitmap)
    }

    @Test
    @Config(sdk = [28])
    fun blurChangeReloadsBelowApi31() = runBlocking {
        val state = TerminalBackgroundState()
        state.update(bitmap(), 60)

        var calls = 0
        var seenBlur = 0f
        val controller = TerminalBackgroundController(
            scope = this,
            state = state,
            prefs = { prefs(blur = 10) },
            loader = { _, blur ->
                calls++
                seenBlur = blur
                null
            },
        )

        controller.sync(forceReload = false)

        // Below API 31 the blur is baked in at load time, so the stale picture is dropped.
        assertNull(state.bitmap)

        withTimeout(5_000) { while (calls == 0 || state.blurRadius != 10f) delay(10) }
        assertEquals(10f, seenBlur, 0.001f)
        assertEquals(1, calls)
    }

    private fun prefs(blur: Int) = TerminalBackgroundPrefs(
        wallpaperMode = true,
        imageMode = false,
        dim = 60,
        blur = blur,
        opacity = 80,
    )

    private fun bitmap(): Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
}
