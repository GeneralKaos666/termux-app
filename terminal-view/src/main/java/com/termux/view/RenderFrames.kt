package com.termux.view

/** Resolves the frame to draw: the animation clock wins over the engine's static frame. */
object RenderFrames {

    @JvmStatic
    fun frameFor(imageId: Int, frames: Map<Int, Int>, currentFrame: Int): Int =
        (frames[imageId] ?: currentFrame).coerceAtLeast(0)
}
