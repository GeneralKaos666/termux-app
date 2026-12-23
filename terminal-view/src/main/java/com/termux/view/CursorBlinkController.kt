package com.termux.view

import com.termux.terminal.TerminalEmulator

/** Posts frame callbacks; production wraps [android.view.Choreographer], tests tick a fake. */
interface FrameScheduler {
    fun post(callback: () -> Unit)
    fun remove(callback: () -> Unit)
}

/**
 * Owns the cursor's fade-blink and eased-move state and the frame loop, leaving only Android glue
 * in [TerminalView]. [CursorFx] supplies the pure math. All calls run on the UI thread.
 */
class CursorBlinkController(
    private val scheduler: FrameScheduler,
    private val clock: () -> Long,
    private val onFrame: (oldRow: Float, oldCol: Float, newRow: Float, newCol: Float) -> Unit,
) {
    /** Half-life of the eased glide: the remaining distance halves every this many milliseconds. */
    var easingHalfLifeMs: Float = 26f

    var emulator: TerminalEmulator? = null

    var blinkRate: Int = 0

    var animatorScale: Float = 1f
        set(value) {
            rebaseEnvelope(field, value)
            field = value.coerceAtLeast(0f)
        }

    var alpha: Float = 1f
        private set
    var displayRow: Float = -1f
        private set
    var displayCol: Float = -1f
        private set
    var easing: Boolean = false
        private set
    var blinkRunning: Boolean = false
        private set

    private var envelopeStartMs = clock()
    private var lastFrameMs = -1L
    private var cursorOnlyFrame = false
    private var framePosted = false
    private var blinkRequested = false
    private val frameCallback: () -> Unit = { onFrame() }

    private fun animationsEnabled(): Boolean = animatorScale > 0f

    /** Whether the emulator currently draws the cursor; a null emulator keeps the loop alive. */
    private fun cursorVisible(): Boolean {
        val emulator = emulator ?: return true
        return emulator.shouldCursorBeVisible()
    }

    /**
     * Advances the visual state before a frame. A bar/underline cursor keeps the position it was
     * last drawn at after the cursor moves, so the loop can glide it; hidden or non-easeable cursors
     * snap. Resumes a blink paused while the cursor was hidden.
     */
    fun updateBeforeRender(blinkEnabled: Boolean, easeable: Boolean) {
        val emulator = emulator ?: return
        if (blinkRequested && !blinkRunning && animationsEnabled() &&
            blinkEnabled && emulator.shouldCursorBeVisible()
        ) {
            beginBlinking()
        }
        val row = emulator.cursorRow.toFloat()
        val col = emulator.cursorCol.toFloat()
        if (!emulator.shouldCursorBeVisible()) {
            // A hidden cursor neither draws nor schedules frames; snap so showing it starts clean.
            easing = false
            displayRow = row
            displayCol = col
            return
        }
        if (!blinkEnabled || !easeable) {
            easing = false
            displayRow = row
            displayCol = col
            return
        }
        if (displayRow < 0f || displayCol < 0f) {
            displayRow = row
            displayCol = col
            return
        }
        if (animationsEnabled() && (displayRow != row || displayCol != col) && !easing) {
            easing = true
            if (!blinkRunning) postFrame()
        }
    }

    /** Starts the fade envelope and the frame loop; a zero animator scale keeps the cursor steady. */
    fun startBlinking() {
        scheduler.remove(frameCallback)
        framePosted = false
        blinkRunning = false
        blinkRequested = false
        alpha = 1f
        if (!animationsEnabled()) return
        blinkRequested = true
        if (!cursorVisible()) return
        beginBlinking()
    }

    private fun beginBlinking() {
        blinkRunning = true
        envelopeStartMs = clock()
        lastFrameMs = -1L
        alpha = 1f
        postFrame()
    }

    /** Stops the loop, restores opacity and drops any glide so the next draw snaps to the cell. */
    fun stop() {
        scheduler.remove(frameCallback)
        framePosted = false
        blinkRunning = false
        blinkRequested = false
        easing = false
        alpha = 1f
        displayRow = -1f
        displayCol = -1f
    }

    /** Snaps the drawn cursor without stopping an active blink loop (rebinds and resizes call this). */
    fun reset() {
        easing = false
        displayRow = -1f
        displayCol = -1f
        cursorOnlyFrame = false
    }

    fun markCursorOnlyFrame() {
        cursorOnlyFrame = true
    }

    /** Consumes the cursor-only marker; a frame that repaints only the cursor must not clear dirty rows. */
    fun consumeCursorOnlyFrame(): Boolean {
        val value = cursorOnlyFrame
        cursorOnlyFrame = false
        return value
    }

    private fun postFrame() {
        if (framePosted) return
        framePosted = true
        scheduler.post(frameCallback)
    }

    private fun onFrame() {
        framePosted = false
        val emulator = emulator
        if (emulator == null) {
            // Keep the loop alive across a session rebind that momentarily has no emulator.
            if (blinkRunning || easing) postFrame()
            return
        }
        if (!emulator.shouldCursorBeVisible()) {
            // A hidden cursor neither draws nor schedules frames; keep the blink request so the next
            // visible render can resume the loop.
            blinkRunning = false
            easing = false
            alpha = 1f
            lastFrameMs = -1L
            return
        }
        if (!blinkRunning && !easing) return
        val now = clock()
        val oldRow = if (displayRow >= 0f) displayRow else emulator.cursorRow.toFloat()
        val oldCol = if (displayCol >= 0f) displayCol else emulator.cursorCol.toFloat()
        if (blinkRunning) {
            val period = (2.0 * blinkRate * animatorScale).toLong().coerceAtLeast(1L)
            alpha = CursorFx.blinkAlpha(now - envelopeStartMs, period)
        } else {
            alpha = 1f
        }
        if (easing) {
            val dtMs = if (lastFrameMs >= 0L) (now - lastFrameMs).toFloat() else 0f
            val targetRow = emulator.cursorRow.toFloat()
            val targetCol = emulator.cursorCol.toFloat()
            val halfLife = easingHalfLifeMs * animatorScale
            displayRow = CursorFx.easeTowards(displayRow, targetRow, dtMs, halfLife)
            displayCol = CursorFx.easeTowards(displayCol, targetCol, dtMs, halfLife)
            if (Math.abs(displayRow - targetRow) < 0.05f) displayRow = targetRow
            if (Math.abs(displayCol - targetCol) < 0.05f) displayCol = targetCol
            if (displayRow == targetRow && displayCol == targetCol) easing = false
        }
        lastFrameMs = now
        val newRow = if (displayRow >= 0f) displayRow else emulator.cursorRow.toFloat()
        val newCol = if (displayCol >= 0f) displayCol else emulator.cursorCol.toFloat()
        onFrame(oldRow, oldCol, newRow, newCol)
        if (blinkRunning || easing) postFrame()
    }

    /** Moves the envelope start so a scale change keeps the current fade phase. */
    private fun rebaseEnvelope(oldScale: Float, newScale: Float) {
        if (!blinkRunning || oldScale == newScale) return
        val now = clock()
        val oldPeriod = (2.0 * blinkRate * oldScale).toLong().coerceAtLeast(1L)
        val newPeriod = (2.0 * blinkRate * newScale.coerceAtLeast(0f)).toLong().coerceAtLeast(1L)
        val phase = ((now - envelopeStartMs) % oldPeriod + oldPeriod) % oldPeriod
        envelopeStartMs = now - (phase.toFloat() / oldPeriod * newPeriod).toLong()
    }
}
