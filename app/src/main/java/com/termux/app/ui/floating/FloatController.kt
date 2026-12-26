package com.termux.app.ui.floating

import com.termux.app.data.floating.FloatWindowState
import com.termux.app.data.floating.FloatStatus

import com.termux.app.data.floating.FloatWindowPrefs

import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.domain.customization.BubbleSize
import com.termux.app.domain.customization.bubbleDiameterDp
import com.termux.app.domain.floating.FloatWindowGeometry

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.termux.R
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import com.termux.shared.termux.terminal.TermuxTerminalViewClientBase
import com.termux.shared.view.KeyboardUtils
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import kotlin.math.roundToInt
import androidx.core.net.toUri

/**
 * Narrow seam through which [FloatController] creates its dedicated floating session, so the
 * controller can be unit tested without a concrete [TermuxService]. Implemented by
 * `TermuxService` (whose existing `createFloatSession` already matches this shape).
 */
interface FloatSessionSource {
    fun createFloatSession(client: TerminalSessionClient): TermuxSession?

    /**
     * Terminates the shell of a session from [createFloatSession]. The float session is not in the
     * service's sessions list, so this is the only owner that can kill its process.
     */
    fun finishFloatSession(session: TermuxSession)
}

/**
 * Minimal no-op [com.termux.view.TerminalView] client for the floating terminal's embedded view.
 * Selection, link handling and key remapping are out of first-pass scope, so the base defaults
 * (`TermuxTerminalViewClientBase`) are used unchanged.
 */
class FloatViewClient : TermuxTerminalViewClientBase()

/**
 * Owns the in-app floating terminal: the collapsed bubble and expanded window overlays, and the
 * dedicated session shown in them.
 *
 * - [showNewSession] is the entry point: it checks the overlay permission, creates a session via
 *   [sessionSource], attaches it to a controller-owned [TerminalView], and expands the window.
 * - [show]/[hide] add/remove the expanded window; [stop] removes everything and finishes the
 *   session; [isShown] reports whether the window is up.
 * - The controller is its own [FloatSessionClient.Listener]; [onSessionFinished] collapses the
 *   window and clears the session.
 *
 * The [canDrawOverlays] lambda is the only Android permission decision and is injectable so the
 * gate can be driven from a JVM test.
 */
class FloatController @JvmOverloads constructor(
    private val context: Context,
    private val sessionSource: FloatSessionSource,
    private val fontSize: Int,
    private val canDrawOverlays: () -> Boolean = { Settings.canDrawOverlays(context) },
    private val onSessionStateChanged: () -> Unit = {},
    private val animationsEnabled: () -> Boolean = { ValueAnimator.areAnimatorsEnabled() },
) : FloatSessionClient.Listener {

    /** The dedicated float session, exposed for the test to observe the listener clearing it. */
    internal var floatSession: TermuxSession? = null
        private set

    private val windowManager: WindowManager? =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    internal val terminalView = TerminalView(context, null).apply {
        setTerminalViewClient(FloatViewClient())
        // The activity's terminal comes from view_terminal.xml, which sets this flag. Without it a
        // programmatically created view rejects requestFocus(), so tapping the float terminal would
        // never make it the served view and the soft keyboard could not bind to it.
        isFocusableInTouchMode = true
        // The activity path applies the user's font size before the view is attached; without a
        // renderer the first layout throws a NullPointerException out of updateSize().
        setTextSize(fontSize)
    }

    private val prefs = FloatWindowPrefs.create(context)

    private val sessionClient = FloatSessionClient(this)

    private var windowOverlay: FloatOverlayView? = null
    private var bubbleOverlay: FloatOverlayView? = null

    private var windowParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    /** Whether the expanded window overlay is currently added. */
    private var shown = false

    /** Invalidates stale hide/collapse end actions when the window is shown or removed. */
    private var windowAnimationToken = 0
    private var windowAnimator: ViewPropertyAnimator? = null

    /**
     * Shows the expanded floating terminal. If the overlay permission is missing, launches the
     * system manage-overlay screen and does nothing else.
     */
    fun showNewSession() {
        // Check the permission before reusing a live session too: the user (or the system) can
        // revoke "Display over other apps" while the session is collapsed, and addView would
        // throw BadTokenException in the service process.
        if (!ensureOverlayPermission()) return
        if (floatSession != null) {
            show()
            return
        }
        val session = sessionSource.createFloatSession(sessionClient) ?: return
        floatSession = session
        terminalView.attachSession(session.terminalSession)
        show()
        publishStatus()
        onSessionStateChanged()
    }

    /** Expands to the window, hiding the bubble. */
    fun show() {
        cancelWindowAnimation()
        removeBubble()
        showWindow()
        publishStatus()
    }

    /** Removes the expanded window (collapse). */
    fun hide() {
        animateWindowOut { removeWindow() }
    }

    /** Removes both overlays and finishes the session. */
    fun stop() {
        removeWindow()
        removeBubble()
        floatSession?.let(sessionSource::finishFloatSession)
        floatSession = null
        publishStatus()
        onSessionStateChanged()
    }

    /** Whether the expanded window overlay is currently up. */
    fun isShown(): Boolean = shown

    /** Whether a dedicated float session is currently running. */
    fun isSessionRunning(): Boolean = floatSession != null

    /** Publishes the current overlay/session state for observers outside the overlay. */
    private fun publishStatus() {
        FloatStatus.update {
            it.copy(
                windowShown = shown,
                bubbleVisible = bubbleOverlay != null,
                sessionRunning = floatSession != null,
            )
        }
    }

    // --- FloatSessionClient.Listener ---------------------------------------------------------

    override fun onTextChanged() = Unit

    override fun onTitleChanged() = Unit

    override fun onColorsChanged() = Unit

    override fun onSessionFinished() {
        // Remove both overlays: leaving the bubble lets a tap re-open a finished TerminalView.
        removeWindow()
        removeBubble()
        floatSession = null
        publishStatus()
        onSessionStateChanged()
    }

    // --- expanded window ---------------------------------------------------------------------

    private fun ensureOverlayPermission(): Boolean {
        if (canDrawOverlays()) return true
        launchOverlayPermission()
        return false
    }

    private fun showWindow() {
        if (shown) return
        if (!ensureOverlayPermission()) return

        val state = prefs.read()
        // Clamp the stored (or default) geometry so the window always lands fully on screen: the
        // default 300x420dp at x=200dp would otherwise open with its right edge off a phone screen.
        val params = WindowManager.LayoutParams(
            dp(state.width),
            dp(state.height),
            FloatWindowGeometry.windowType(Build.VERSION.SDK_INT),
            // Focusable for the IME, but touches outside the window must reach the activity and
            // other apps instead of being swallowed by the overlay.
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = dp(state.x)
            this.y = dp(state.y)
            clampWindowGeometry(this)
        }
        windowParams = params

        val overlay = FloatOverlayView(context) {
            FloatingWindow(
                terminalView = terminalView,
                onDrag = { onWindowDrag(it) },
                onDragEnd = { onWindowDragEnd() },
                onResize = { onWindowResize(it) },
                onResizeEnd = { onWindowResizeEnd() },
                onCollapse = { collapseToBubble() },
                onClose = { stop() },
                onToggleKeyboard = { toggleKeyboard() },
            )
        }
        windowOverlay = overlay
        try {
            windowManager?.addView(overlay.view, params)
        } catch (e: Exception) {
            // The permission can be revoked between the check and addView; never crash the app
            // process for a decoration.
            com.termux.shared.logger.Logger.logStackTraceWithMessage(
                "FloatController", "Failed to add the float window overlay", e,
            )
            overlay.destroy()
            windowOverlay = null
            windowParams = null
            shown = false
            publishStatus()
            return
        }
        shown = true
        publishStatus()
    }

    /** Re-clamps both overlays after a rotation/density change without changing the session. */
    fun refreshGeometry() {
        if (windowOverlay == null && bubbleOverlay == null) return
        val metrics = context.resources.displayMetrics
        windowParams?.let { params ->
            clampWindowGeometry(params)
            windowOverlay?.view?.let { windowManager?.updateViewLayout(it, params) }
        }
        bubbleParams?.let { params ->
            params.x = FloatWindowGeometry.clampX(params.x, params.width, metrics.widthPixels)
            params.y = FloatWindowGeometry.clampY(params.y, params.height, metrics.heightPixels)
            bubbleOverlay?.view?.let { windowManager?.updateViewLayout(it, params) }
        }
    }

    private fun clampWindowGeometry(
        params: WindowManager.LayoutParams,
        widthDelta: Int = 0,
        heightDelta: Int = 0,
    ) {
        val metrics = context.resources.displayMetrics
        params.width = FloatWindowGeometry.clampWidth(
            params.width + widthDelta,
            dp(MIN_WIDTH_DP),
            metrics.widthPixels,
        )
        params.height = FloatWindowGeometry.clampHeight(
            params.height + heightDelta,
            dp(MIN_HEIGHT_DP),
            metrics.heightPixels,
        )
        params.x = FloatWindowGeometry.clampX(params.x, params.width, metrics.widthPixels)
        params.y = FloatWindowGeometry.clampY(params.y, params.height, metrics.heightPixels)
    }

    private fun removeWindow() {
        cancelWindowAnimation()
        windowOverlay?.let { overlay ->
            detachOverlay(overlay, "Failed to remove the float window overlay")
        }
        windowOverlay = null
        windowParams = null
        shown = false
        publishStatus()
    }

    private fun onWindowDrag(delta: IntOffset) {
        val params = windowParams ?: return
        updateDragPosition(params, windowOverlay, delta)
    }

    private fun onWindowDragEnd() {
        windowParams?.let(::persistGeometry)
    }

    private fun onWindowResize(delta: IntSize) {
        val params = windowParams ?: return
        clampWindowGeometry(params, widthDelta = delta.width, heightDelta = delta.height)
        windowOverlay?.view?.let { windowManager?.updateViewLayout(it, params) }
    }

    private fun onWindowResizeEnd() {
        windowParams?.let(::persistGeometry)
    }

    private fun persistGeometry(params: WindowManager.LayoutParams) {
        prefs.write(
            FloatWindowState(
                x = pxToDp(params.x),
                y = pxToDp(params.y),
                width = pxToDp(params.width),
                height = pxToDp(params.height),
            ),
        )
    }

    private fun toggleKeyboard() {
        terminalView.requestFocus()
        KeyboardUtils.toggleSoftKeyboard(context)
    }

    // --- collapsed bubble --------------------------------------------------------------------

    private fun collapseToBubble() {
        val at = windowParams?.let { it.x to it.y }
        animateWindowOut {
            removeWindow()
            showBubble(at?.first, at?.second)
        }
    }

    /** Plays the window shrink/fade, then runs [after]. */
    private fun animateWindowOut(after: () -> Unit) {
        val view = windowOverlay?.view
        if (view == null || !shouldAnimateWindowExit(view, animationsEnabled())) {
            after()
            return
        }
        windowAnimator?.cancel()
        val token = ++windowAnimationToken
        val animator = view.animate()
            .alpha(0f)
            .scaleX(0.92f)
            .scaleY(0.92f)
            .setDuration(120)
            .withEndAction {
                if (token != windowAnimationToken) return@withEndAction
                windowAnimator = null
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
                after()
            }
        windowAnimator = animator
        animator.start()
    }

    private fun cancelWindowAnimation() {
        windowAnimationToken++
        windowAnimator?.cancel()
        windowAnimator = null
        windowOverlay?.view?.let { view ->
            view.alpha = 1f
            view.scaleX = 1f
            view.scaleY = 1f
        }
    }

    private fun showBubble(x: Int? = null, y: Int? = null) {
        if (bubbleOverlay != null) return

        val size = dp(currentBubbleDiameterDp())
        val metrics = context.resources.displayMetrics
        val params = WindowManager.LayoutParams(
            size,
            size,
            FloatWindowGeometry.windowType(Build.VERSION.SDK_INT),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = FloatWindowGeometry.clampX(x ?: 0, size, metrics.widthPixels)
            this.y = FloatWindowGeometry.clampY(
                y ?: (metrics.heightPixels / 2),
                size,
                metrics.heightPixels,
            )
        }
        bubbleParams = params

        val overlay = FloatOverlayView(context) {
            FloatingBubble(
                onTap = { if (floatSession == null) showNewSession() else show() },
                onDrag = { onBubbleDrag(it) },
                onReset = { resetBubblePosition() },
            )
        }
        bubbleOverlay = overlay
        try {
            windowManager?.addView(overlay.view, params)
        } catch (e: Exception) {
            // The permission can be revoked between the check and addView. A detached overlay left
            // in the field would make every later showBubble return early, so clear it.
            com.termux.shared.logger.Logger.logStackTraceWithMessage(
                "FloatController", "Failed to add the float bubble overlay", e,
            )
            overlay.destroy()
            bubbleOverlay = null
            bubbleParams = null
        }
        publishStatus()
    }

    /** Re-applies a changed bubble size to the window; safe when no bubble is shown. */
    fun refreshBubbleSize() {
        val params = bubbleParams ?: return
        val size = dp(currentBubbleDiameterDp())
        if (params.width == size && params.height == size) return
        val metrics = context.resources.displayMetrics
        params.width = size
        params.height = size
        params.x = FloatWindowGeometry.clampX(params.x, size, metrics.widthPixels)
        params.y = FloatWindowGeometry.clampY(params.y, size, metrics.heightPixels)
        bubbleOverlay?.view?.let { windowManager?.updateViewLayout(it, params) }
    }

    private fun currentBubbleDiameterDp(): Int = bubbleDiameterDp(
        CustomizationProvider.repository?.state?.value?.layout?.bubbleSize ?: BubbleSize.MEDIUM,
    )

    private fun removeBubble() {
        bubbleOverlay?.let { overlay ->
            detachOverlay(overlay, "Failed to remove the float bubble overlay")
        }
        bubbleOverlay = null
        bubbleParams = null
        publishStatus()
    }

    private fun detachOverlay(overlay: FloatOverlayView, failureMessage: String) {
        // A revoked app-op can drop the window first; removeView on a detached view throws.
        if (overlay.view.isAttachedToWindow) {
            runCatching { windowManager?.removeView(overlay.view) }
                .onFailure {
                    com.termux.shared.logger.Logger.logStackTraceWithMessage(
                        "FloatController", failureMessage, it,
                    )
                }
        }
        overlay.destroy()
    }

    private fun updateDragPosition(
        params: WindowManager.LayoutParams,
        overlay: FloatOverlayView?,
        delta: IntOffset,
    ) {
        val metrics = context.resources.displayMetrics
        val clamped = clampDragPosition(
            params.x, params.y, params.width, params.height,
            delta, metrics.widthPixels, metrics.heightPixels,
        )
        params.x = clamped.x
        params.y = clamped.y
        overlay?.view?.let { windowManager?.updateViewLayout(it, params) }
    }

    private fun onBubbleDrag(delta: IntOffset) {
        val params = bubbleParams ?: return
        updateDragPosition(params, bubbleOverlay, delta)
    }

    /** Returns the bubble to the default left edge, vertically centred. */
    fun resetBubblePosition() {
        val params = bubbleParams ?: return
        val metrics = context.resources.displayMetrics
        params.x = FloatWindowGeometry.clampX(0, params.width, metrics.widthPixels)
        params.y = FloatWindowGeometry.clampY(
            (metrics.heightPixels - params.height) / 2,
            params.height,
            metrics.heightPixels,
        )
        bubbleOverlay?.view?.let { windowManager?.updateViewLayout(it, params) }
    }

    // --- permission --------------------------------------------------------------------------

    private fun launchOverlayPermission() {
        Toast.makeText(
            context,
            context.getString(R.string.float_overlay_permission_explainer),
            Toast.LENGTH_LONG,
        ).show()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            "package:${context.packageName}".toUri(),
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    private fun pxToDp(value: Int): Int = (value / context.resources.displayMetrics.density).roundToInt()

    companion object {
        const val DEFAULT_FONT_SIZE = 14
        const val MIN_WIDTH_DP = 200
        const val MIN_HEIGHT_DP = 200
    }
}

/**
 * Whether the collapsed window should play its shrink/fade before removal. Detached views and
 * devices with system animations off ("remove animations", animator scale 0) remove immediately.
 */
internal fun shouldAnimateWindowExit(view: View?, animationsEnabled: Boolean): Boolean =
    animationsEnabled && view != null && view.isAttachedToWindow

/**
 * Applies a drag [delta] to a position and clamps the result so the view stays fully on screen.
 * Pure (no window manager) so the drag clamp path can be unit tested directly.
 */
internal fun clampDragPosition(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    delta: IntOffset,
    maxX: Int,
    maxY: Int,
): IntOffset = IntOffset(
    FloatWindowGeometry.clampX(x + delta.x, width, maxX),
    FloatWindowGeometry.clampY(y + delta.y, height, maxY),
)
