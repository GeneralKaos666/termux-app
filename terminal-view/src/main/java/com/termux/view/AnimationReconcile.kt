package com.termux.view

import com.termux.terminal.ImageAnimationInfo

/** Pure decisions for the animation ticker's reconcile step. */
object AnimationReconcile {

    /** A version bump means replay/seek/update: restart from the engine's current frame. */
    @JvmStatic
    fun resetOnVersionChange(previousVersion: Long?, info: ImageAnimationInfo): Boolean =
        previousVersion != info.version

    /** A finite animation that already completed its loops must not be re-armed by later output. */
    @JvmStatic
    fun canArm(info: ImageAnimationInfo, loopsCompleted: Int, hasDueTime: Boolean): Boolean {
        if (!info.running || hasDueTime) return false
        if (info.loopCount <= 1) return true
        return loopsCompleted < info.loopCount - 1
    }
}
