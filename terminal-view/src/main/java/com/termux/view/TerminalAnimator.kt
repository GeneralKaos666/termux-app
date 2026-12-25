package com.termux.view

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.termux.terminal.ImageAnimationInfo
import com.termux.terminal.ImagePlacementInfo
import com.termux.terminal.TerminalEmulator
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Owns the kitty image animation ticker: the per-image frame/loop/due state, the reconcile pass
 * and the main-looper tick. [TerminalView] delegates to it and only supplies geometry and
 * invalidation.
 */
internal class TerminalAnimator(private val host: Host) {

    /** The view-side geometry and invalidation the ticker needs; implemented by [TerminalView]. */
    interface Host {
        val emulator: TerminalEmulator?
        val topRow: Int

        /** Whether a tick should be scheduled: the view is attached and visible. */
        val canScheduleTick: Boolean

        val viewWidth: Int
        val viewHeight: Int
        val fontLineSpacing: Float
        val fontLineSpacingAndAscent: Float
        val fontWidth: Float

        fun invalidate()
        fun invalidate(left: Int, top: Int, right: Int, bottom: Int)
    }

    /** Kitty animation: active frame per image, completed loops, and next-frame due times. */
    private val mAnimationFrames = HashMap<Int, Int>()
    private val mAnimationLoops = HashMap<Int, Int>()
    private val mAnimationDue = HashMap<Int, Long>()
    private val mAnimationVersions = HashMap<Int, Long>()
    private val mAnimationHandler = Handler(Looper.getMainLooper())
    private val mAnimationRunnable = Runnable { onAnimationTick() }
    private var mAnimatedImages: List<ImageAnimationInfo> = emptyList()

    /** The frame currently shown for each image; the renderer paints from this map. */
    val frames: Map<Int, Int> get() = mAnimationFrames

    /** Drops all animation state and any pending tick, for a session rebind. */
    fun reset() {
        mAnimationHandler.removeCallbacks(mAnimationRunnable)
        mAnimationFrames.clear()
        mAnimationLoops.clear()
        mAnimationDue.clear()
        mAnimationVersions.clear()
        mAnimatedImages = emptyList()
    }

    /** Cancels a pending tick without touching the animation state, for a hidden/detached view. */
    fun stopTicking() {
        mAnimationHandler.removeCallbacks(mAnimationRunnable)
    }

    /**
     * Re-reads animation metadata: drop images that no longer exist, clamp frames, and give every
     * running image a due time. Only the images whose state is RUNNING are scheduled.
     */
    fun reconcileAnimations() {
        val emulator = host.emulator
        if (emulator == null) {
            mAnimationHandler.removeCallbacks(mAnimationRunnable)
            mAnimatedImages = emptyList()
            mAnimationDue.clear()
            return
        }
        val infos = emulator.screen.getAnimatedImages()
        val ids = infos.mapTo(HashSet()) { it.imageId }
        mAnimationFrames.keys.retainAll(ids)
        mAnimationLoops.keys.retainAll(ids)
        mAnimationDue.keys.retainAll(ids)
        mAnimationVersions.keys.retainAll(ids)
        val now = SystemClock.uptimeMillis()
        for (info in infos) {
            if (AnimationReconcile.resetOnVersionChange(mAnimationVersions[info.imageId], info)) {
                mAnimationVersions[info.imageId] = info.version
                mAnimationFrames[info.imageId] = info.currentFrameIndex.coerceIn(0, info.frameCount - 1)
                mAnimationLoops[info.imageId] = 0
                mAnimationDue.remove(info.imageId)
            }
            val frame = (mAnimationFrames[info.imageId] ?: info.currentFrameIndex)
                .coerceIn(0, info.frameCount - 1)
            mAnimationFrames[info.imageId] = frame
            if (!info.running) {
                mAnimationDue.remove(info.imageId)
                continue
            }
            val loops = mAnimationLoops[info.imageId] ?: 0
            if (AnimationReconcile.canArm(info, loops, mAnimationDue.containsKey(info.imageId))) {
                mAnimationDue[info.imageId] = now + KittyAnimationClock.start(info).delayMs
            }
        }
        mAnimatedImages = infos
        scheduleAnimationTick()
    }

    private fun scheduleAnimationTick() {
        mAnimationHandler.removeCallbacks(mAnimationRunnable)
        if (!host.canScheduleTick || mAnimationDue.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        val next = mAnimationDue.values.min()
        mAnimationHandler.postDelayed(mAnimationRunnable, (next - now).coerceAtLeast(0))
    }

    private fun onAnimationTick() {
        val emulator = host.emulator ?: return
        val now = SystemClock.uptimeMillis()
        val placementsByImage = emulator.screen.getImagePlacements().groupBy { it.imageId }
        for (info in mAnimatedImages) {
            if (!info.running) continue
            val due = mAnimationDue[info.imageId] ?: continue
            if (due > now) continue
            val frame = mAnimationFrames[info.imageId] ?: info.currentFrameIndex
            val loops = mAnimationLoops[info.imageId] ?: 0
            val step = KittyAnimationClock.advance(info, frame, loops)
            mAnimationFrames[info.imageId] = step.frameIndex
            mAnimationLoops[info.imageId] = step.loopsCompleted
            if (step.stop) {
                mAnimationDue.remove(info.imageId)
            } else {
                mAnimationDue[info.imageId] = now + step.delayMs
            }
            if (step.frameIndex != frame) {
                invalidateAnimatedImage(info.imageId, placementsByImage[info.imageId].orEmpty())
            }
        }
        scheduleAnimationTick()
    }

    /**
     * Invalidates one image. Placeholder pixels live in arbitrary cells, so a virtual placement
     * falls back to a full repaint; normal placements keep the rect-only path.
     */
    private fun invalidateAnimatedImage(
        imageId: Int,
        placements: List<ImagePlacementInfo>,
    ) {
        val emulator = host.emulator ?: return
        if (needsFullImageInvalidation(placements)) {
            host.invalidate()
            return
        }
        val transcriptRows = emulator.screen.activeTranscriptRows
        for (placement in placements) {
            val rect = ImageViewport.destination(
                placement, host.topRow, transcriptRows,
                host.fontLineSpacingAndAscent, host.fontWidth,
                host.fontLineSpacing, host.topRow, host.topRow + emulator.mRows,
            ) ?: continue
            val left = floor(rect.left).toInt().coerceIn(0, host.viewWidth)
            val top = floor(rect.top).toInt().coerceIn(0, host.viewHeight)
            val right = ceil(rect.right).toInt().coerceIn(0, host.viewWidth)
            val bottom = ceil(rect.bottom).toInt().coerceIn(0, host.viewHeight)
            if (right > left && bottom > top) host.invalidate(left, top, right, bottom)
        }
    }

    companion object {
        /** Virtual placeholders can live in any cell, and an empty list leaves no rect to repaint. */
        @JvmStatic
        fun needsFullImageInvalidation(placements: List<ImagePlacementInfo>): Boolean =
            placements.isEmpty() || placements.any { it.isVirtual }
    }
}
