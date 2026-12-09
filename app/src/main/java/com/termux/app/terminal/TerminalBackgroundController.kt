package com.termux.app.terminal

import android.graphics.Bitmap
import android.os.Build
import com.termux.app.domain.background.BackgroundFx
import com.termux.app.ui.background.TerminalBackgroundState
import kotlinx.coroutines.CoroutineScope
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
)

/**
 * Loads the configured terminal background into [TerminalBackgroundState]. In solid mode the
 * picture is cleared; in wallpaper or custom-image mode the picture is decoded on a background
 * thread and pushed in when ready. The dim, blur and opacity are applied immediately.
 *
 * The decode runs in [scope] (the activity's `lifecycleScope`), so a rotation cancels it instead of
 * letting a stale thread post into the destroyed activity's state.
 */
class TerminalBackgroundController(
    private val scope: CoroutineScope,
    private val state: TerminalBackgroundState,
    private val prefs: () -> TerminalBackgroundPrefs,
    private val loader: suspend (wallpaperMode: Boolean, blur: Float) -> Bitmap?,
    private val isDestroyed: () -> Boolean = { false },
) {

    private var loading = false
    private var loadedBlur = 0f

    /** Whether a picture is currently shown. */
    fun isLoaded(): Boolean = state.bitmap != null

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
            loading = false
            loadedBlur = 0f
            if (state.bitmap != null)
                state.update(null, dim)
            return
        }

        // Below API 31 the blur is a load-time downscale of the bitmap, so a changed radius has to
        // reload the picture; above it the RenderEffect is applied per draw, so only the state moves.
        val blurChanged = state.bitmap != null && blur != loadedBlur

        if (forceReload || (blurChanged && Build.VERSION.SDK_INT < Build.VERSION_CODES.S))
            state.update(null, dim)
        else state.update(state.bitmap, dim, blur, opacity)

        if (state.bitmap != null || loading) return
        loading = true

        scope.launch {
            val backgroundBitmap: Bitmap? = withContext(Dispatchers.IO) {
                loader(snapshot.wallpaperMode, blur)
            }
            loading = false
            if (isDestroyed()) return@launch
            // The radius is baked into the bitmap by the load-time downscale, so the state keeps
            // the request-time value; dim and opacity apply per draw, so read their current
            // preferences in case the user moved a slider while the picture was loading.
            val currentPrefs = prefs()
            val currentDim = currentPrefs.dim
            val currentOpacity = BackgroundFx.clampOpacity(currentPrefs.opacity)
            loadedBlur = blur
            state.update(backgroundBitmap, currentDim, blur, currentOpacity)
        }
    }
}
