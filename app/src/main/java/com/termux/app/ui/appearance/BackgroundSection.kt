package com.termux.app.ui.appearance

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.app.data.decodeSampledBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.termux.R
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.ui.ShellIcons

/** Last-modified stamp and byte length of a preview picture, read off the main thread. */
internal data class PreviewFileStat(val lastModified: Long, val length: Long)

/** Reads the stamp and size used to notice a rewritten preview file. */
internal fun interface PreviewFileStatProvider {
    fun stat(path: String): PreviewFileStat
}

internal object DefaultPreviewFileStatProvider : PreviewFileStatProvider {
    override fun stat(path: String): PreviewFileStat {
        val file = File(path)
        return PreviewFileStat(file.lastModified(), file.length())
    }
}

private data class LoadedPreviewFileStat(val path: String, val stat: PreviewFileStat?)

/**
 * Loads a preview file's stamp and size on [Dispatchers.IO] and reloads when [path] changes.
 * Keeping the disk read out of composition prevents main-thread file IO on every recomposition.
 */
@Composable
internal fun rememberPreviewFileStat(
    path: String?,
    provider: PreviewFileStatProvider = DefaultPreviewFileStatProvider,
): PreviewFileStat? {
    val loaded by produceState<LoadedPreviewFileStat?>(null, path) {
        value = null
        value = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                LoadedPreviewFileStat(
                    path = path,
                    stat = runCatching { provider.stat(path) }.getOrNull(),
                )
            }
        }
    }
    return loaded?.takeIf { it.path == path }?.stat
}

@Composable
internal fun BackgroundModeRow(mode: String, enabled: Boolean = true, onSelect: (String) -> Unit) {
    val modes = listOf(
        Triple(
            R.string.termux_terminal_view_terminal_background_entry_solid,
            AppearanceTags.BACKGROUND_MODE_SOLID,
            BACKGROUND_MODE_SOLID,
        ),
        Triple(
            R.string.termux_terminal_view_terminal_background_entry_wallpaper,
            AppearanceTags.BACKGROUND_MODE_WALLPAPER,
            BACKGROUND_MODE_WALLPAPER,
        ),
        Triple(
            R.string.termux_terminal_view_terminal_background_entry_image,
            AppearanceTags.BACKGROUND_MODE_IMAGE,
            BACKGROUND_MODE_IMAGE,
        ),
    )
    ChipRow {
        modes.forEach { (label, tag, value) ->
            ChoiceChip(
                label = label,
                selected = mode == value,
                enabled = enabled,
                onClick = { onSelect(value) },
                modifier = Modifier.testTag(tag),
            )
        }
    }
}

@Composable
internal fun BackgroundImagePreview(
    path: String,
    decoder: BackgroundPreviewDecoder,
    fit: WallpaperFit = WallpaperFit.CROP,
    tintColor: Int = 0xFF000000.toInt(),
    tintAlpha: Int = 0,
    fileStatProvider: PreviewFileStatProvider = DefaultPreviewFileStatProvider,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .testTag(AppearanceTags.BACKGROUND_PREVIEW),
    ) {
        val density = LocalDensity.current
        // The strip is cropped to fill its width, so the width axis must survive sampling too;
        // otherwise a 32 MiB source is decoded small, then upscaled and visibly soft.
        val targetWidthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(1)
        val targetHeightPx = with(density) { BACKGROUND_PREVIEW_EDGE.toPx() }.toInt().coerceAtLeast(1)
        // The store rewrites one fixed file name, so the path alone does not change when a new
        // picture is picked; its off-main stamp and size make produceState re-decode it.
        val stamp = rememberPreviewFileStat(path, fileStatProvider)
        val bitmap by produceState<ImageBitmap?>(null, path, stamp, targetWidthPx, targetHeightPx) {
            value = if (stamp == null) {
                null
            } else {
                withContext(Dispatchers.IO) {
                    runCatching { decoder.decode(path, targetWidthPx, targetHeightPx) }.getOrNull()
                }
            }
        }
        bitmap?.let { loaded ->
            Image(
                bitmap = loaded,
                contentDescription = stringResource(R.string.appearance_background_preview_description),
                contentScale = when (fit) {
                    WallpaperFit.CROP -> ContentScale.Crop
                    WallpaperFit.FIT -> ContentScale.Fit
                    WallpaperFit.FILL -> ContentScale.FillBounds
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (tintAlpha > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(tintColor).copy(alpha = tintAlpha / 100f)),
                )
            }
        }
    }
}

@Composable
internal fun BackgroundImageRow(
    imagePresent: Boolean,
    enabled: Boolean = true,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.termux_terminal_view_terminal_background_choose_image_summary),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onPick,
            enabled = enabled,
            modifier = Modifier.testTag(AppearanceTags.BACKGROUND_CHOOSE_IMAGE),
        ) {
            Text(stringResource(R.string.termux_terminal_view_terminal_background_choose_image_title))
        }
        TextButton(
            onClick = onRemove,
            enabled = enabled && imagePresent,
            modifier = Modifier.testTag(AppearanceTags.BACKGROUND_REMOVE_IMAGE),
        ) {
            Text(stringResource(R.string.appearance_action_remove_image))
        }
    }
}

@Composable
internal fun BackgroundGalleryRow(
    entries: List<File>,
    enabled: Boolean = true,
    onSelect: (File) -> Unit,
    onRemove: (File) -> Unit,
) {
    if (entries.isEmpty()) return
    Text(
        text = stringResource(R.string.appearance_background_recent),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = stringResource(R.string.appearance_gallery_use_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(entries, key = { it.absolutePath }) { file ->
            val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.absolutePath) {
                value = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(file.absolutePath, 144, 144)?.asImageBitmap()
                }
            }
            val useLabel = stringResource(R.string.appearance_gallery_use_description, file.name)
            val removeLabel = stringResource(R.string.appearance_gallery_remove_description, file.name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        .clickable(enabled = enabled, role = Role.Button) { onSelect(file) }
                        .semantics { contentDescription = useLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    bitmap?.let { loaded ->
                        Image(
                            bitmap = loaded,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                IconButton(
                    onClick = { onRemove(file) },
                    enabled = enabled,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = removeLabel },
                ) {
                    Icon(
                        imageVector = ShellIcons.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** Height of the background strip; the width comes from the layout constraints. */
internal val BACKGROUND_PREVIEW_EDGE = 120.dp
