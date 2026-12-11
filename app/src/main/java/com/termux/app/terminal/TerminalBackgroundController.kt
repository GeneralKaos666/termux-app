package com.termux.app.terminal

import android.graphics.Bitmap
import android.os.Build
import com.termux.app.domain.background.BackgroundFx
import com.termux.app.ui.background.TerminalBackgroundState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The terminal background preferences the controller needs, snapshotted by the activity so the
 * controller never reads `SharedPreferences` itself.
 */
data class TerminalBackgroundPrefs(
    val wallpaperMode: Boolean,
    val imageMode: Boolean,
    val dim: Int,
    val blur: Int,
    val opacity: Int,
    val fit: com.termux.app.domain.appearance.WallpaperFit = com.termux.app.domain.appearance.WallpaperFit.CROP,
    val tintColor: Int = 0xFF000000.toInt(),
    val tintAlpha: Int = 0,
)

/**
 * Loads the configured terminal background into [TerminalBackgroundState]. In solid mode the
 * picture is cleared; in wallpaper or custom-image mode the picture is decoded on a background
 * thread and pushed in when ready. The dim, blur and opacity are applied immediately.
 *
 * The decode runs in [scope] (the activity's `lifecycleScope`), so a rotation cancels it instead of
 * letting a stale thread post into the destroyed activity's state. [scope] must be main-confined:
 * the request generation and [loadedBlur] are plain fields.
 */
class TerminalBackgroundController(
    private val scope: CoroutineScope,
    private val state: TerminalBackgroundState,
    private val prefs: () -> TerminalBackgroundPrefs,
    private val loader: suspend (wallpaperMode: Boolean, blur: Float) -> Bitmap?,
    private val isDestroyed: () -> Boolean = { false },
) {

    /** The in-flight decode, cancelled when the request it serves is superseded. */
    /** Dim and opacity are re-read after the decode; the rest of the snapshot is stale by then. */
    private fun currentPrefsDim(): Int = prefs().dim
    private fun currentPrefsOpacity(): Float = BackgroundFx.clampOpacity(prefs().opacity)

    private var loadJob: Job? = null
    private var loadedBlur = 0f
    private var generation = 0

    /**
     * Applies the configured terminal background to the Compose state.
     *
     * @param forceReload Reload the picture even if one is already showing (e.g. the wallpaper changed).
     */
    fun sync(forceReload: Boolean) {
        val snapshot = prefs()
        val dim = snapshot.dim
        val blur = BackgroundFx.clampBlurRadius(snapshot.blur)
        val opacity = BackgroundFx.clampOpacity(snapshot.opacity)

        if (!snapshot.wallpaperMode && !snapshot.imageMode) {
            // A decode that was already running must not resurrect the picture after the user
            // switched back to solid mode.
            generation++
            loadJob?.cancel()
            loadJob = null
            loadedBlur = 0f
            if (state.bitmap != null)
                state.update(null, dim, 0f, 1f, snapshot.fit, snapshot.tintColor, snapshot.tintAlpha)
            return
        }

        // Below API 31 the blur is a load-time downscale of the bitmap, so a changed radius has to
        // reload the picture; above it the RenderEffect is applied per draw, so only the state moves.
        val blurChanged = state.bitmap != null && blur != loadedBlur

        if (forceReload || (blurChanged && Build.VERSION.SDK_INT < Build.VERSION_CODES.S))
            state.update(null, dim, 0f, 1f, snapshot.fit, snapshot.tintColor, snapshot.tintAlpha)
        else state.update(state.bitmap, dim, blur, opacity, snapshot.fit, snapshot.tintColor, snapshot.tintAlpha)

        if (state.bitmap != null) return

        // A newer request supersedes the one in flight: cancel it so its result cannot land, and
        // let the newer blur/wallpaper win without waiting for the older decode.
        val request = ++generation
        loadJob?.cancel()

        loadJob = scope.launch {
            try {
                // A decode failure (for example an OOM in the bitmap scaling) must not crash the
                // activity or leave the controller unable to reload later.
                val backgroundBitmap: Bitmap? = withContext(Dispatchers.IO) {
                    runCatching { loader(snapshot.wallpaperMode, blur) }.getOrNull()
                }
                if (isDestroyed() || request != generation) return@launch
                // The radius is baked into the bitmap by the load-time downscale, so the state keeps
                // the request-time value; dim and opacity apply per draw, so read their current
                // preferences in case the user moved a slider while the picture was loading.
                val currentDim = currentPrefsDim()
                val currentOpacity = currentPrefsOpacity()
                loadedBlur = blur
                state.update(backgroundBitmap, currentDim, blur, currentOpacity, snapshot.fit, snapshot.tintColor, snapshot.tintAlpha)
            } finally {
                // A cancelled or failed decode must never leave the controller unable to reload.
                if (request == generation) loadJob = null
            }
        }
    }
}
