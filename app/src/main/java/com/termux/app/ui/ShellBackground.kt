package com.termux.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.termux.app.domain.appearance.WallpaperFit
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
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    // Reused across draws: the blur is recorded into this layer once per changed picture/size/
    // crop/radius/opacity and drawn as one layer. Below API 31 the load-time downscale is the blur.
    val blurLayer = remember { BlurLayer() }
    // One ImageBitmap per picture, not one allocation per draw.
    val picture = state.bitmap
    val imageBitmap = remember(picture) { picture?.asImageBitmap() }
    LaunchedEffect(picture) {
        if (picture == null) blurLayer.release()
    }
    // The picture is anchored to the tallest frame seen for this width. When the soft keyboard
    // shrinks the shell, the picture is clipped instead of re-cropped, so it does not zoom or slide
    // while the keyboard animates.
    val frameAnchor = remember { FrameAnchor() }
    Box(
        modifier = modifier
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
                    val opacity = state.pictureOpacity
                    val blurRadius = state.blurRadius
                    if (blurRadius > 0f) {
                        // Blur is a cached RenderEffect layer (API 31+); below that the filtered
                        // upscale of the already downscaled bitmap is the fallback blur.
                        drawIntoCanvas { canvas ->
                            when (state.fit) {
                                WallpaperFit.CROP -> blurLayer.draw(
                                    canvas.nativeCanvas,
                                    picture,
                                    crop,
                                    dstW,
                                    dstH,
                                    blurRadius,
                                    opacity,
                                )

                                WallpaperFit.FIT -> {
                                    val dest = BackgroundFx.fitCenter(srcW, srcH, dstW, dstH)
                                    blurLayer.draw(
                                        canvas.nativeCanvas,
                                        picture,
                                        0, 0, srcW, srcH,
                                        dest.left, dest.top, dest.width, dest.height,
                                        dstW, dstH,
                                        blurRadius,
                                        opacity,
                                    )
                                }

                                WallpaperFit.FILL -> blurLayer.draw(
                                    canvas.nativeCanvas,
                                    picture,
                                    0, 0, srcW, srcH,
                                    0, 0, dstW, dstH,
                                    dstW, dstH,
                                    blurRadius,
                                    opacity,
                                )
                            }
                        }
                    } else {
                        val image = imageBitmap ?: return@drawBehind
                        when (state.fit) {
                            WallpaperFit.CROP -> drawImage(
                                image = image,
                                srcOffset = IntOffset(crop.left, crop.top),
                                srcSize = IntSize(crop.width, crop.height),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(dstW, dstH),
                                alpha = opacity,
                            )

                            WallpaperFit.FIT -> {
                                val dest = BackgroundFx.fitCenter(srcW, srcH, dstW, dstH)
                                drawImage(
                                    image = image,
                                    srcOffset = IntOffset.Zero,
                                    srcSize = IntSize(srcW, srcH),
                                    dstOffset = IntOffset(dest.left, dest.top),
                                    dstSize = IntSize(dest.width, dest.height),
                                    alpha = opacity,
                                )
                            }

                            WallpaperFit.FILL -> drawImage(
                                image = image,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(srcW, srcH),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(dstW, dstH),
                                alpha = opacity,
                            )
                        }
                    }

                    if (state.tintAlpha > 0) {
                        drawRect(Color(state.tintColor).copy(alpha = state.tintAlpha / 100f))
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
