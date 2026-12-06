package com.termux.view

import com.termux.terminal.ImageAnimationInfo

/**
 * Pure frame/loop policy for kitty animation. Mirrors the engine protocol: `loopCount == 1` is
 * infinite, `N > 1` plays `N - 1` loops, `0` uses the default (never stops from loop counting).
 */
object KittyAnimationClock {

    private const val MIN_FRAME_DELAY_MS = 16L

    class Step(
        @JvmField val frameIndex: Int,
        @JvmField val delayMs: Long,
        @JvmField val loopsCompleted: Int,
        @JvmField val stop: Boolean,
    )

    @JvmStatic
    fun start(info: ImageAnimationInfo): Step {
        val frame = info.currentFrameIndex.coerceIn(0, info.frameCount - 1)
        val stop = !info.running || info.frameCount <= 1
        return Step(frame, delayFor(info, frame), 0, stop)
    }

    @JvmStatic
    fun advance(info: ImageAnimationInfo, frameIndex: Int, loopsCompleted: Int): Step {
        if (!info.running || info.frameCount <= 1) {
            return Step(frameIndex, MIN_FRAME_DELAY_MS, loopsCompleted, true)
        }
        val next = (frameIndex + 1) % info.frameCount
        val loops = if (next == 0) loopsCompleted + 1 else loopsCompleted
        if (info.loopCount > 1 && loops >= info.loopCount - 1) {
            // Finite loop: keep the frame that was on screen when the last loop completed.
            return Step(frameIndex, MIN_FRAME_DELAY_MS, loops, true)
        }
        return Step(next, delayFor(info, next), loops, false)
    }

    private fun delayFor(info: ImageAnimationInfo, frameIndex: Int): Long {
        val gap = info.frameGapsMs.getOrElse(frameIndex) { 0 }.toLong()
        return maxOf(MIN_FRAME_DELAY_MS, gap)
    }
}
