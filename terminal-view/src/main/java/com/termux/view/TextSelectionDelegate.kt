package com.termux.view

import android.view.ActionMode
import android.view.Menu
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import com.termux.view.textselection.TextSelectionCursorController

/**
 * Owns the text-selection lifecycle around [TextSelectionCursorController]: creation and observer
 * registration, start/stop, copy-mode notifications, stored selection, handle tint and the
 * action-mode/floating-toolbar glue.
 */
class TextSelectionDelegate(
    private val view: TerminalView,
    private val client: () -> TerminalViewClient,
) {
    private var controller: TextSelectionCursorController? = null
    var handleTint: Int = 0
        set(value) {
            field = value
            controller?.setHandleTint(value)
        }

    private val restoreToolbarRunnable = Runnable {
        controller?.restoreToolbar()
    }

    /** The controller, created and registered with the touch-mode observer on first use. */
    fun controller(): TextSelectionCursorController {
        var current = controller
        if (current == null) {
            current = TextSelectionCursorController(view)
            controller = current
            val observer: ViewTreeObserver? = view.viewTreeObserver
            if (observer != null) {
                observer.addOnTouchModeChangeListener(current)
            }
        }
        return current
    }

    fun render() {
        controller?.render()
    }

    fun selectors(out: IntArray) {
        controller?.getSelectors(out)
    }

    fun isSelecting(): Boolean = controller?.isActive() ?: false

    fun selectedText(): String? =
        if (isSelecting()) controller?.selectedText else null

    fun storedSelectedText(): String? = controller?.storedSelectedText

    fun unsetStoredSelectedText() {
        controller?.unsetStoredSelectedText()
    }

    fun actionMode(): ActionMode? = controller?.actionMode

    /** Starts selection; returns false when the view cannot take focus. */
    fun start(event: MotionEvent): Boolean {
        if (!view.requestFocus()) return false
        view.removeCallbacks(restoreToolbarRunnable)
        controller().show(event)
        client().copyModeChanged(isSelecting())
        view.invalidate()
        return true
    }

    /** Stops selection and notifies the client only when it was active. */
    fun stop(): Boolean = stop(force = false)

    /** Stops selection, bypassing the post-show grace period when [force] is set. */
    fun stop(force: Boolean): Boolean {
        val hidden = if (force) controller?.hideNow() ?: false else controller?.hide() ?: false
        if (!hidden) return false
        view.removeCallbacks(restoreToolbarRunnable)
        client().copyModeChanged(isSelecting())
        view.invalidate()
        return true
    }

    fun decrementCursors(decrement: Int) {
        controller?.decrementYTextSelectionCursors(decrement)
    }

    fun onContextMenuClosed(menu: Menu) {
        // Unset the stored text since it shouldn't be used anymore and should be cleared from memory
        unsetStoredSelectedText()
    }

    fun hideFloatingToolbar() {
        if (controller?.hasToolbar() == true) {
            view.removeCallbacks(restoreToolbarRunnable)
            controller?.hideToolbar()
        }
    }

    fun hideFloatingToolbarAfterDelay() {
        if (controller?.hasToolbar() == true) {
            val delay = ViewConfiguration.getDoubleTapTimeout()
            view.postDelayed(restoreToolbarRunnable, delay.toLong())
        }
    }

    fun updateFloatingToolbarVisibility(event: MotionEvent) {
        if (controller?.hasToolbar() == true) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> hideFloatingToolbar()

                MotionEvent.ACTION_UP, // fall through
                MotionEvent.ACTION_CANCEL,
                -> hideFloatingToolbarAfterDelay()
            }
        }
    }

    /** Re-registers an existing controller when the view is attached. */
    fun onAttached() {
        controller?.let { view.viewTreeObserver.addOnTouchModeChangeListener(it) }
    }

    /** Stops selection, unregisters and detaches the controller when the view is detached. */
    fun onDetached() {
        controller?.let {
            // Might solve the following exception
            // android.view.WindowLeaked: Activity com.termux.app.TermuxActivity has leaked window android.widget.PopupWindow
            stop(force = true)
            view.viewTreeObserver.removeOnTouchModeChangeListener(it)
            it.onDetached()
        }
    }
}
