package com.termux.terminal

/** Renderer-facing animation metadata for one kitty image. */
data class ImageAnimationInfo(
    val imageId: Int,
    val frameCount: Int,
    val currentFrameIndex: Int,
    val loopCount: Int,
    val running: Boolean,
    val frameGapsMs: IntArray,
)
