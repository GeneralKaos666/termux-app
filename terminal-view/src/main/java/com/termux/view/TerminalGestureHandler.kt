package com.termux.view

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import android.widget.Scroller
import com.termux.terminal.TerminalEmulator

/**
 * Touch, mouse and fling dispatch for [TerminalView]. The view supplies the emulator, client,
 * selection state and callbacks through [Host]; the recognizer and fling live here.
 */
class TerminalGestureHandler(context: Context, private val host: Host) {

    interface Host {
        val emulator: TerminalEmulator?
        val client: TerminalViewClient
        val cellHeight: Int
        val viewportTopRow: Int
        val scroller: Scroller
        var scrollRemainder: Float
        var scaleFactor: Float
        fun isSelectingText(): Boolean
        fun stopTextSelection()
        fun startTextSelection(event: MotionEvent)
        fun requestViewFocus(): Boolean
        fun columnAndRow(event: MotionEvent, relativeToScroll: Boolean): IntArray
        fun linkAt(row: Int, column: Int): String?
        fun sendMouseEvent(event: MotionEvent, button: Int, pressed: Boolean)
        fun scroll(event: MotionEvent, rows: Int)
        fun showContextMenu()
        fun pasteFromClipboard()
        fun updateSelectionToolbar(event: MotionEvent)
        fun hapticFeedback()
        fun post(action: Runnable)
    }

    val recognizer: GestureAndScaleRecognizer = GestureAndScaleRecognizer(context, object : GestureAndScaleRecognizer.Listener {
        private var scrolledWithFinger = false

        override fun onUp(e: MotionEvent): Boolean {
            host.scrollRemainder = 0f
            val emulator = host.emulator
            if (emulator != null && emulator.isMouseTrackingActive && !e.isFromSource(InputDevice.SOURCE_MOUSE) && !host.isSelectingText() && !scrolledWithFinger) {
                // Quick event processing when mouse tracking is active - do not wait for check of double tapping
                // for zooming.
                host.sendMouseEvent(e, TerminalEmulator.MOUSE_LEFT_BUTTON, true)
                host.sendMouseEvent(e, TerminalEmulator.MOUSE_LEFT_BUTTON, false)
                return true
            }
            scrolledWithFinger = false
            return false
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val emulator = host.emulator ?: return true
            if (host.isSelectingText()) {
                host.stopTextSelection()
                return true
            }
            host.requestViewFocus()
            val columnAndRow = host.columnAndRow(e, true)
            val linkUri = host.linkAt(columnAndRow[1], columnAndRow[0])
            if (linkUri != null) {
                // A hyperlink hit consumes the gesture: the tap opened the link, it is not also a
                // client tap (which would toggle the soft keyboard, etc.).
                host.client.onLinkClicked(linkUri)
                return true
            }
            host.client.onSingleTapUp(e)
            return true
        }

        override fun onScroll(e2: MotionEvent, dx: Float, dy: Float): Boolean {
            val emulator = host.emulator ?: return true
            if (emulator.isMouseTrackingActive && e2.isFromSource(InputDevice.SOURCE_MOUSE)) {
                // If moving with mouse pointer while pressing button, report that instead of scroll.
                host.sendMouseEvent(e2, TerminalEmulator.MOUSE_LEFT_BUTTON_MOVED, true)
            } else {
                // If moving with mouse pointer while pressing button, report that instead of scroll.
                // This means that we never report moving with button press-events for touch input,
                // since we cannot just start sending these events without a starting press event,
                // which we do not do for touch input, only mouse in onTouchEvent().
                scrolledWithFinger = true
                scrollByPixels(e2, dy)
            }
            return true
        }

        override fun onScale(focusX: Float, focusY: Float, scale: Float): Boolean {
            if (host.emulator == null || host.isSelectingText()) return true
            host.scaleFactor *= scale
            host.scaleFactor = host.client.onScale(host.scaleFactor)
            return true
        }

        override fun onFling(e: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val emulator = host.emulator ?: return true
            // Do not start scrolling until last fling has been taken care of:
            val scroller = host.scroller
            if (!scroller.isFinished) return true

            val mouseTrackingAtStartOfFling = emulator.isMouseTrackingActive
            val scale = 0.25f
            if (mouseTrackingAtStartOfFling) {
                scroller.fling(0, 0, 0, -(velocityY * scale).toInt(), 0, 0, -emulator.mRows / 2, emulator.mRows / 2)
            } else {
                scroller.fling(0, host.viewportTopRow, 0, -(velocityY * scale).toInt(), 0, 0, -emulator.screen.activeTranscriptRows, 0)
            }

            // The frame loop outlives this dispatch, and the framework recycles the dispatched event
            // as soon as it returns, so scroll with our own copy and recycle it when the loop ends.
            val flingEvent = MotionEvent.obtain(e)
            host.post(object : Runnable {
                private var lastY = 0

                override fun run() {
                    try {
                        val current = host.emulator ?: return
                        if (mouseTrackingAtStartOfFling != current.isMouseTrackingActive) {
                            scroller.abortAnimation()
                            return
                        }
                        if (scroller.isFinished) return
                        val more = scroller.computeScrollOffset()
                        val newY = scroller.currY
                        val diff = if (mouseTrackingAtStartOfFling) newY - lastY else newY - host.viewportTopRow
                        host.scroll(flingEvent, diff)
                        lastY = newY
                        if (FlingLoop.continues(more, scroller.isFinished)) host.post(this)
                    } finally {
                        // Both this return and the abort above finish the scroller, which is the
                        // single point where the copy is no longer needed. A gone emulator also
                        // ends the loop.
                        if (scroller.isFinished || host.emulator == null) flingEvent.recycle()
                    }
                }
            })

            return true
        }

        override fun onDown(x: Float, y: Float): Boolean {
            // A new gesture starts unambiguously: a long press or a cancel owns the previous flag,
            // so a stale "scrolled" state must not suppress the next quick tap's mouse click.
            scrolledWithFinger = false
            // Why is true not returned here?
            // https://developer.android.com/training/gestures/detector.html#detect-a-subset-of-supported-gestures
            // Although setting this to true still does not solve the following errors when long pressing in terminal view text area
            // ViewDragHelper: Ignoring pointerId=0 because ACTION_DOWN was not received for this pointer before ACTION_MOVE
            // Commenting out the call to mGestureDetector.onTouchEvent(event) in GestureAndScaleRecognizer#onTouchEvent() removes
            // the error logging, so issue is related to GestureDetector
            return false
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            // Do not treat is as a single confirmed tap - it may be followed by zoom.
            return false
        }

        override fun onLongPress(e: MotionEvent) {
            if (recognizer.isInProgress()) return
            if (host.client.onLongPress(e)) return
            if (!host.isSelectingText()) {
                host.hapticFeedback()
                host.startTextSelection(e)
            }
        }
    })

    fun onTouchEvent(event: MotionEvent): Boolean {
        val emulator = host.emulator ?: return true
        val action = event.action

        if (host.isSelectingText()) {
            host.updateSelectionToolbar(event)
            recognizer.onTouchEvent(event)
            return true
        } else if (event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            if (event.isButtonPressed(MotionEvent.BUTTON_SECONDARY)) {
                if (action == MotionEvent.ACTION_DOWN) host.showContextMenu()
                return true
            } else if (shouldPasteOnTertiaryButton(action, event.buttonState)) {
                host.pasteFromClipboard()
                return true
            } else if (emulator.isMouseTrackingActive) { // BUTTON_PRIMARY.
                when (event.action) {
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_UP,
                    -> host.sendMouseEvent(event, TerminalEmulator.MOUSE_LEFT_BUTTON, event.action == MotionEvent.ACTION_DOWN)

                    MotionEvent.ACTION_MOVE -> host.sendMouseEvent(event, TerminalEmulator.MOUSE_LEFT_BUTTON_MOVED, true)
                }
            }
        }

        recognizer.onTouchEvent(event)
        return true
    }

    /**
     * Scroll for one event delta. A mouse drag while tracking reports a move event instead; finger
     * scroll converts pixels to whole rows and carries the remainder into the next event.
     */
    internal fun scrollByPixels(event: MotionEvent, dy: Float) {
        val emulator = host.emulator ?: return
        if (emulator.isMouseTrackingActive && event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            // If moving with mouse pointer while pressing button, report that instead of scroll.
            // This means that we never report moving with button press-events for touch input,
            // since we cannot just start sending these events without a starting press event,
            // which we do not do for touch input, only mouse in onTouchEvent().
            host.sendMouseEvent(event, TerminalEmulator.MOUSE_LEFT_BUTTON_MOVED, true)
            return
        }
        var distanceY = dy
        distanceY += host.scrollRemainder
        val deltaRows = (distanceY / host.cellHeight).toInt()
        host.scrollRemainder = distanceY - deltaRows * host.cellHeight
        host.scroll(event, deltaRows)
    }

    /** Stops a running fling (selection start or detach). */
    fun abortFling() {
        host.scroller.abortAnimation()
    }

    fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val emulator = host.emulator ?: return false
        if (event.isFromSource(InputDevice.SOURCE_MOUSE) && event.action == MotionEvent.ACTION_SCROLL) {
            val up = event.getAxisValue(MotionEvent.AXIS_VSCROLL) > 0.0f
            host.scroll(event, if (up) -3 else 3)
            return true
        }
        return false
    }

    companion object {
        /** Middle button pastes on press only; drag/up events carrying the same button state do not. */
        internal fun shouldPasteOnTertiaryButton(action: Int, buttonState: Int): Boolean {
            return action == MotionEvent.ACTION_DOWN &&
                (buttonState and MotionEvent.BUTTON_TERTIARY) != 0
        }
    }
}
