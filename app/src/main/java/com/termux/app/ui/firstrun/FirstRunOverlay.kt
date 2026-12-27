package com.termux.app.ui.firstrun

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.splash.TypewriterText
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.theme.TermuxShellTheme

/** Test tags of the first-run onboarding overlay. */
internal object FirstRunOverlayTags {
    const val ROOT = "first_run_overlay"
    const val BACKGROUND_ACTION = "first_run_background_action"
    const val CANCEL_ACTION = "first_run_cancel_action"
    const val CANCEL_CONFIRM = "first_run_cancel_confirm"
    const val CANCEL_STAY = "first_run_cancel_stay"
    const val LEAVE_CONFIRM = "first_run_leave_confirm"
    const val LEAVE_STAY = "first_run_leave_stay"
}

/**
 * The first-run onboarding overlay: a terminal-styled boot panel with the typed welcome, the
 * install log lines for the current [BootstrapStage], and the install action for the ~180 MB
 * bootstrap. Rendered full-screen over the shell while [FirstRunState.visible] is true, including
 * when the user reopens it from the missing-bootstrap banner.
 *
 * The panel scrolls, so a large font or a short landscape viewport cannot hide the Install button.
 * A failed install shows the installer's own reason and a retry. Back and Escape close the overlay
 * instead of dead-ending; Skip opens a failsafe session on a first run and simply closes the panel
 * once a session already exists.
 *
 * The commands that are worth running afterwards are listed as the boot script's next steps; the
 * same commands are the actionable chips on the empty sessions bar once a session exists.
 */
@Composable
fun FirstRunOverlay(
    installing: Boolean,
    stage: BootstrapStage?,
    failed: Boolean,
    onInstall: () -> Unit,
    onSkip: () -> Unit,
    failureReason: String? = null,
    hasSession: Boolean = false,
    onCancelInstall: () -> Unit = {},
) {
    val animationsEnabled = LocalShellAnimationsEnabled.current
    val promptColor = MaterialTheme.colorScheme.primary
    val logStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
    val focusRequester = remember { FocusRequester() }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }

    BackHandler {
        if (installing) confirmLeave = true else onSkip()
    }
    // A state change replaces the buttons, which would drop hardware-key focus; reclaim it so
    // Escape still closes the overlay while installing or after a failure.
    LaunchedEffect(installing, failed) { focusRequester.requestFocus() }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag(FirstRunOverlayTags.ROOT)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    if (installing) confirmLeave = true else onSkip()
                    true
                } else {
                    false
                }
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "$ ", color = promptColor, fontFamily = FontFamily.Monospace)
                    TypewriterText(
                        text = stringResource(R.string.first_run_welcome_title),
                        animationsEnabled = animationsEnabled,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.first_run_install_body),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Start,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val lines = logLineResources(stage)
                if (lines.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    lines.forEach { line ->
                        Text(
                            text = stringResource(line),
                            style = logStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.liveRegionPolite(),
                        )
                    }
                }

                if (failed) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.first_run_install_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.liveRegionPolite(),
                    )
                    if (failureReason != null) {
                        Text(
                            text = failureReason,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.liveRegionPolite(),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                if (installing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.first_run_installing),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.liveRegionPolite(),
                    )
                    if (lines.isEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(stageDescriptionRes(stage)),
                            style = logStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.liveRegionPolite(),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier.testTag(FirstRunOverlayTags.BACKGROUND_ACTION),
                    ) {
                        Text(stringResource(R.string.first_run_install_background))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { confirmCancel = true },
                        modifier = Modifier.testTag(FirstRunOverlayTags.CANCEL_ACTION),
                    ) {
                        Text(stringResource(R.string.first_run_install_cancel))
                    }
                } else {
                    Button(onClick = onInstall) {
                        Text(
                            text = stringResource(
                                if (failed) R.string.first_run_install_retry else R.string.first_run_install_action,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onSkip) {
                        Text(
                            text = stringResource(
                                if (hasSession) {
                                    R.string.first_run_install_close
                                } else {
                                    R.string.first_run_install_skip
                                },
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.first_run_next_steps),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    tipCommands().forEach { command ->
                        Text(
                            text = "$ $command",
                            style = logStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.first_run_install_leave_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.first_run_install_leave_message,
                        stringResource(stageDescriptionRes(stage)),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeave = false
                        onSkip()
                    },
                    modifier = Modifier.testTag(FirstRunOverlayTags.LEAVE_CONFIRM),
                ) {
                    Text(stringResource(R.string.first_run_install_leave_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmLeave = false },
                    modifier = Modifier.testTag(FirstRunOverlayTags.LEAVE_STAY),
                ) {
                    Text(stringResource(R.string.first_run_install_leave_stay))
                }
            },
        )
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text(stringResource(R.string.first_run_install_cancel_title)) },
            text = { Text(stringResource(R.string.first_run_install_cancel_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCancel = false
                        onCancelInstall()
                    },
                    modifier = Modifier.testTag(FirstRunOverlayTags.CANCEL_CONFIRM),
                ) {
                    Text(stringResource(R.string.first_run_install_cancel_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmCancel = false },
                    modifier = Modifier.testTag(FirstRunOverlayTags.CANCEL_STAY),
                ) {
                    Text(stringResource(R.string.first_run_install_cancel_stay))
                }
            },
        )
    }
}

private fun stageDescriptionRes(stage: BootstrapStage?): Int = when (stage) {
    BootstrapStage.DOWNLOADING -> R.string.first_run_stage_downloading
    BootstrapStage.EXTRACTING -> R.string.first_run_stage_extracting
    BootstrapStage.FINISHING -> R.string.first_run_stage_finishing
    null -> R.string.first_run_stage_preparing
}

@Preview(name = "First-run overlay", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun FirstRunOverlayPreview() {
    TermuxShellTheme {
        FirstRunOverlay(installing = false, stage = null, failed = false, onInstall = {}, onSkip = {})
    }
}

@Preview(name = "First-run installing", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun FirstRunInstallingPreview() {
    TermuxShellTheme {
        FirstRunOverlay(
            installing = true,
            stage = BootstrapStage.EXTRACTING,
            failed = false,
            onInstall = {},
            onSkip = {},
        )
    }
}

@Preview(name = "First-run failed", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun FirstRunFailedPreview() {
    TermuxShellTheme {
        FirstRunOverlay(
            installing = false,
            stage = null,
            failed = true,
            failureReason = "Could not reach the package server",
            onInstall = {},
            onSkip = {},
        )
    }
}
