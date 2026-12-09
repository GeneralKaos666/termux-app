package com.termux.app.terminal

import android.graphics.Bitmap
import com.termux.app.ui.background.TerminalBackgroundState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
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

    private fun prefs(blur: Int, wallpaper: Boolean = true, image: Boolean = false) = TerminalBackgroundPrefs(
        wallpaperMode = wallpaper,
        imageMode = image,
        dim = 60,
        blur = blur,
        opacity = 80,
    )

    private fun bitmap(): Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

    @Test
    fun switchingToSolidModeCancelsTheDecode() = runBlocking {
        val state = TerminalBackgroundState()
        val release = CompletableDeferred<Unit>()
        var solid = false
        var calls = 0
        val controller = TerminalBackgroundController(
            scope = this,
            state = state,
            prefs = { prefs(blur = 0, wallpaper = !solid, image = false) },
            loader = { _, _ ->
                calls++
                val bmp = bitmap()
                release.await()
                bmp
            },
        )

        controller.sync(forceReload = true)
        assertNull(state.bitmap)
        // Let the decode start and park on `release`; polling keeps this deterministic under load.
        withTimeout(5_000) { while (calls < 1) delay(10) }

        // Switch back to solid while the decode is still running.
        solid = true
        controller.sync(forceReload = false)
        release.complete(Unit)
        delay(100)

        assertEquals(1, calls)
        assertNull("a decode that was superseded must not resurrect the picture", state.bitmap)
    }

    @Test
    fun aFailingDecodeDoesNotBlockLaterReloads() = runBlocking {
        var fail = true
        var calls = 0
        val state = TerminalBackgroundState()
        val controller = TerminalBackgroundController(
            scope = this,
            state = state,
            prefs = { prefs(blur = 0) },
            loader = { _, _ ->
                calls++
                if (fail) throw IllegalStateException("decode failed")
                bitmap()
            },
        )

        controller.sync(forceReload = true)
        withTimeout(5_000) { while (calls < 1) delay(10) }
        fail = false
        controller.sync(forceReload = true)
        withTimeout(5_000) { while (state.bitmap == null) delay(10) }

        assertEquals(2, calls)
    }

    @Test
    fun aDestroyedActivityDoesNotPublish() = runBlocking {
        val state = TerminalBackgroundState()
        val controller = TerminalBackgroundController(
            scope = this,
            state = state,
            prefs = { prefs(blur = 0) },
            loader = { _, _ -> bitmap() },
            isDestroyed = { true },
        )

        controller.sync(forceReload = true)
        delay(100)

        assertNull(state.bitmap)
    }
}
