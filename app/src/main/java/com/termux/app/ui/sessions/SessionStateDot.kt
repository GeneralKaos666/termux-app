package com.termux.app.ui.sessions

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.component.SessionStatusCustomization
import com.termux.app.domain.customization.component.SessionStatusGlyph
import com.termux.app.domain.customization.component.resolveSessionStatusIcon
import com.termux.app.domain.sessions.SessionStatus
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.materialIcon
import com.termux.app.ui.theme.LocalShellAnimationsEnabled

/**
 * Status indicator for a session tab. Each semantic state has a distinct default shape as well as
 * a distinct colour, so state is not conveyed by colour alone (WCAG 1.4.1). Users can override the
 * glyph and colour per state; the unseen state keeps its halo behind the chosen glyph.
 */
@Composable
internal fun SessionStateDot(
    status: SessionStatus,
    customization: SessionStatusCustomization,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = LocalShellAnimationsEnabled.current
    val colorSpec = if (animationsEnabled) tween<Color>(200) else snap()
    val defaultColor = defaultSessionStatusColor(status)
    val resolved = remember(status, customization, defaultColor) {
        resolveSessionStatusIcon(status, customization, defaultColor.toArgb())
    }
    val color by animateColorAsState(
        targetValue = Color(resolved.color),
        animationSpec = colorSpec,
        label = "sessionStatusColor",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (status == SessionStatus.UNSEEN) 0.28f else 0f,
        animationSpec = if (animationsEnabled) tween(200) else snap(),
        label = "sessionUnseenHalo",
    )
    // The wrapper keeps every tab the same width whether or not the halo is drawn, so an unseen
    // marker appearing cannot shift the neighbouring tabs.
    Box(modifier = modifier.size(16.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = haloAlpha)),
        )
        StatusGlyph(glyph = resolved.glyph, color = color)
    }
}

/** Semantic theme colour used when the user has not overridden a status colour. */
@Composable
internal fun defaultSessionStatusColor(status: SessionStatus): Color = when (status) {
    SessionStatus.IDLE,
    SessionStatus.BUSY,
    SessionStatus.UNSEEN -> MaterialTheme.colorScheme.primary
    SessionStatus.EXITED_SUCCESS -> MaterialTheme.colorScheme.onSurfaceVariant
    SessionStatus.EXITED_ERROR -> MaterialTheme.colorScheme.error
}

@Composable
internal fun StatusGlyph(
    glyph: SessionStatusGlyph,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(16.dp), contentAlignment = Alignment.Center) {
        StatusGlyphShape(glyph, color)
    }
}

@Composable
private fun StatusGlyphShape(glyph: SessionStatusGlyph, color: Color) {
    val vector = StatusGlyphIcons.vector(glyph)
    if (vector != null) {
        Icon(
            imageVector = vector,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        return
    }
    when (glyph) {
        SessionStatusGlyph.DOT -> Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        SessionStatusGlyph.RING -> Box(
            modifier = Modifier
                .size(10.dp)
                .border(width = 2.dp, color = color, shape = CircleShape),
        )
        SessionStatusGlyph.RING_DOT -> Box(
            modifier = Modifier
                .size(14.dp)
                .border(width = 2.dp, color = color, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
        SessionStatusGlyph.SQUARE -> Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        SessionStatusGlyph.DIAMOND -> Box(
            modifier = Modifier
                .size(8.dp)
                .graphicsLayer { rotationZ = 45f }
                .background(color),
        )
        SessionStatusGlyph.TERMINAL,
        SessionStatusGlyph.PROMPT,
        SessionStatusGlyph.PLAY,
        SessionStatusGlyph.PAUSE,
        SessionStatusGlyph.BELL,
        SessionStatusGlyph.SPARKLE,
        SessionStatusGlyph.CHECK,
        SessionStatusGlyph.CROSS -> Unit
    }
}

private object StatusGlyphIcons {
    private val Play: ImageVector = materialIcon("Play", "M8 5v14l11-7z")

    private val Pause: ImageVector = materialIcon("Pause", "M6 19h4V5H6v14zm8-14v14h4V5h-4z")

    private val Sparkle: ImageVector = materialIcon(
        "Sparkle",
        "M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4" +
            " 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25" +
            "L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z",
    )

    fun vector(glyph: SessionStatusGlyph): ImageVector? = when (glyph) {
        SessionStatusGlyph.TERMINAL -> ShellIcons.TerminalWindow
        SessionStatusGlyph.PROMPT -> ShellIcons.ChevronRight
        SessionStatusGlyph.PLAY -> Play
        SessionStatusGlyph.PAUSE -> Pause
        SessionStatusGlyph.BELL -> ShellIcons.Bell
        SessionStatusGlyph.SPARKLE -> Sparkle
        SessionStatusGlyph.CHECK -> ShellIcons.Check
        SessionStatusGlyph.CROSS -> ShellIcons.Close
        SessionStatusGlyph.DOT,
        SessionStatusGlyph.RING,
        SessionStatusGlyph.RING_DOT,
        SessionStatusGlyph.SQUARE,
        SessionStatusGlyph.DIAMOND -> null
    }
}
