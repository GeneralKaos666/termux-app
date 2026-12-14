package com.termux.app.ui.terminal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.pkg.PackagePhase
import com.termux.app.domain.pkg.PackageProgress
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import kotlinx.coroutines.delay

/** How often the strip re-reads the state so the parser's idle timeout can hide it. */
internal const val PACKAGE_PROGRESS_TICK_MILLIS = 500L

/**
 * One-row strip over the bottom of the terminal with the visible session's apt/dpkg run. It is an
 * overlay, never a sibling of the terminal: showing it must not resize the pty.
 */
@Composable
internal fun PackageProgressBar(state: PackageProgressState, modifier: Modifier = Modifier) {
    val animationsEnabled = LocalShellAnimationsEnabled.current
    val active = state.active

    // The exit is a fade: AnimatedVisibility recomposes the content with `active` already null, so
    // the last progress is kept for the length of the animation instead of blanking out first.
    var lastShown by remember { mutableStateOf<PackageProgress?>(null) }
    SideEffect { if (active != null) lastShown = active }

    // Polls unconditionally: a run that starts in the session the user is already watching pushes
    // no session change, so this is the only thing that can raise the strip; the same tick is what
    // lets the parser's idle timeout hide it once the output stops.
    LaunchedEffect(state) {
        while (true) {
            state.refresh()
            delay(PACKAGE_PROGRESS_TICK_MILLIS)
        }
    }

    AnimatedVisibility(
        visible = active != null,
        enter = fadeIn(tween(durationMillis = if (animationsEnabled) 150 else 0, easing = ShellEaseOut)),
        exit = fadeOut(tween(durationMillis = if (animationsEnabled) 120 else 0, easing = ShellEaseOut)),
        modifier = modifier,
    ) {
        val progress = lastShown ?: active
        if (progress != null) PackageProgressRow(progress)
    }
}

@Composable
private fun PackageProgressRow(progress: PackageProgress) {
    val phase = phaseLabel(progress.phase)
    val row = buildList {
        add(phase)
        progress.packageName?.let(::add)
        // Counts only exist where dpkg counts: archives fetched and packages configured. An
        // unpack or trigger has no index, and `0/33` there would read as a stuck run.
        if (progress.phase == PackagePhase.DOWNLOAD || progress.phase == PackagePhase.CONFIGURE) {
            progress.total?.let { add("${progress.done}/$it") }
        }
        progress.percent?.let { add("$it%") }
    }.joinToString(" · ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(36.dp)
            .testTag("pkg_progress")
            .semantics {
                liveRegion = LiveRegionMode.Polite
                // The percent changes constantly; a screen reader should hear the phase and package.
                contentDescription = listOfNotNull(phase, progress.packageName).joinToString(" ")
            },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Text(
                text = row,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val percent = progress.percent
            if (percent != null) {
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp))
            }
        }
    }
}

@Composable
private fun phaseLabel(phase: PackagePhase): String = when (phase) {
    PackagePhase.PREPARE -> stringResource(R.string.pkg_progress_preparing)
    PackagePhase.DOWNLOAD -> stringResource(R.string.pkg_progress_downloading)
    PackagePhase.UNPACK -> stringResource(R.string.pkg_progress_unpacking)
    PackagePhase.CONFIGURE -> stringResource(R.string.pkg_progress_configuring)
    PackagePhase.TRIGGERS -> stringResource(R.string.pkg_progress_triggers)
}
