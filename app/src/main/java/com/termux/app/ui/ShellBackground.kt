package com.termux.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.termux.app.domain.background.BackgroundFx
import com.termux.app.ui.background.BlurLayer
import com.termux.app.ui.background.TerminalBackgroundState

/**
 * Full-shell background: the terminal picture (plus dim) behind the bars and the terminal, so a
 * transparent bar reveals the same picture the terminal shows.
 */
@Composable
internal fun ShellBackground(
    state: TerminalBackgroundState,
    content: @Composable BoxScope.() -> Unit,
) {
    // Reused across draws: the blur is recorded into this layer once per changed picture/size/
    // crop/radius/opacity and drawn as one layer. Below API 31 the load-time downscale is the blur.
    val blurLayer = remember { BlurLayer() }
    // The picture is anchored to the tallest frame seen for this width. When the soft keyboard
    // shrinks the shell, the picture is clipped instead of re-cropped, so it does not zoom or slide
    // while the keyboard animates.
    val frameAnchor = remember { FrameAnchor() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .drawBehind {
                val picture = state.bitmap
                val frame = frameAnchor.current(size.width.toInt(), size.height.toInt())
                val dstW = frame.width
                val dstH = frame.height
                if (picture != null && dstW > 0 && dstH > 0) {
                    val srcW = picture.width
                    val srcH = picture.height
                    // Centre-crop the picture to fill the shell area. The crop is never empty,
                    // so a 1x1 live-wallpaper fallback still fills the screen.
                    val crop = BackgroundFx.centerCrop(srcW, srcH, dstW, dstH)
                    val srcOffset = IntOffset(crop.left, crop.top)
                    val cropW = crop.width
                    val cropH = crop.height
                    val opacity = state.pictureOpacity
                    val blurRadius = state.blurRadius
                    if (blurRadius > 0f) {
                        // Blur is a cached RenderEffect layer (API 31+); below that the filtered
                        // upscale of the already downscaled bitmap is the fallback blur.
                        drawIntoCanvas { canvas ->
                            blurLayer.draw(
                                canvas.nativeCanvas,
                                picture,
                                crop,
                                dstW,
                                dstH,
                                blurRadius,
                                opacity,
                            )
                        }
                    } else {
                        drawImage(
                            image = picture.asImageBitmap(),
                            srcOffset = srcOffset,
                            srcSize = IntSize(cropW, cropH),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(dstW, dstH),
                            alpha = opacity,
                        )
                    }

                    val dim = state.dimPercent
                    if (dim > 0) drawRect(Color.Black.copy(alpha = dim / 100f))
                }
            },
        content = content,
    )
}

/** Mutable holder for the draw-time anchor; not snapshot state, so it never causes recomposition. */
private class FrameAnchor {
    private var frame: BackgroundFx.Frame? = null

    fun current(width: Int, height: Int): BackgroundFx.Frame =
        BackgroundFx.anchorFrame(width, height, frame).also { frame = it }
}
