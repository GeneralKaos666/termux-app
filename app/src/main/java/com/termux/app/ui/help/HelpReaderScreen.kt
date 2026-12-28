package com.termux.app.ui.help

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.help.HelpManPageHtml
import com.termux.app.domain.help.ManPageFailure
import com.termux.app.domain.help.ManPageReaderState
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.liveRegionPolite
import kotlinx.coroutines.delay

private enum class ReaderCopyStatus {
    IDLE,
    COPIED,
    FAILED,
}

/** Hosts one rendered local manual page, including loading, failure and retry states. */
@Composable
internal fun HelpReaderScreen(
    title: String,
    state: ManPageReaderState,
    backgroundArgb: Int,
    foregroundArgb: Int,
    accentArgb: Int,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenScaffold(
        title = title,
        onBack = onBack,
        modifier = modifier.testTag(HelpTags.READER),
        backTestTag = HelpTags.READER_BACK,
    ) { bodyModifier ->
        when (state) {
            ManPageReaderState.Idle -> ReaderLoadingBody(
                modifier = bodyModifier,
                message = stringResource(R.string.help_reader_preparing),
            )

            ManPageReaderState.Connecting -> ReaderLoadingBody(
                modifier = bodyModifier,
                message = stringResource(R.string.help_reader_connecting),
            )

            ManPageReaderState.Loading -> ReaderLoadingBody(
                modifier = bodyModifier,
                message = stringResource(R.string.help_reader_loading),
            )

            is ManPageReaderState.Ready -> {
                val wrapped = remember(
                    state.html,
                    backgroundArgb,
                    foregroundArgb,
                    accentArgb,
                ) {
                    HelpManPageHtml.wrap(
                        manPageHtml = state.html,
                        backgroundArgb = backgroundArgb,
                        foregroundArgb = foregroundArgb,
                        accentArgb = accentArgb,
                    )
                }
                var linkBlocked by remember(state.html) { mutableStateOf(false) }
                LaunchedEffect(linkBlocked) {
                    if (linkBlocked) {
                        delay(LINK_BLOCKED_NOTICE_MS)
                        linkBlocked = false
                    }
                }
                Column(modifier = bodyModifier) {
                    ManPageWebView(
                        html = wrapped,
                        title = title,
                        onNavigationBlocked = { linkBlocked = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    if (linkBlocked) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.help_reader_link_blocked),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 12.dp)
                                        .testTag(HelpTags.READER_LINK_BLOCKED)
                                        .liveRegionPolite(),
                                )
                                TextButton(
                                    onClick = { linkBlocked = false },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag(HelpTags.READER_LINK_BLOCKED_DISMISS),
                                ) {
                                    Text(stringResource(R.string.help_reader_link_blocked_dismiss))
                                }
                            }
                        }
                    }
                }
            }

            ManPageReaderState.MissingTool -> ReaderErrorBody(
                bodyModifier = bodyModifier,
                message = stringResource(R.string.help_reader_missing_tool),
                onRetry = onRetry,
                onBack = onBack,
                copyCommand = "pkg install mandoc",
            )

            ManPageReaderState.EmptyIndex -> ReaderErrorBody(
                bodyModifier = bodyModifier,
                message = stringResource(R.string.help_reader_empty_index),
                onRetry = null,
                onBack = onBack,
            )

            is ManPageReaderState.Failed -> ReaderErrorBody(
                bodyModifier = bodyModifier,
                message = failureMessage(state.reason),
                onRetry = onRetry,
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun ReaderLoadingBody(
    modifier: Modifier,
    message: String,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag(HelpTags.READER_CONTENT)
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator()
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .testTag(HelpReaderTags.READER_LOADING)
                .liveRegionPolite(),
        )
    }
}

@Composable
private fun ReaderErrorBody(
    bodyModifier: Modifier,
    message: String,
    onRetry: (() -> Unit)?,
    onBack: () -> Unit,
    copyCommand: String? = null,
) {
    val title = stringResource(R.string.help_reader_error_title)
    val focusRequester = remember { FocusRequester() }
    var copyStatus by remember(copyCommand) { mutableStateOf(ReaderCopyStatus.IDLE) }
    val context = LocalContext.current
    LaunchedEffect(title, message) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = bodyModifier
            .verticalScroll(rememberScrollState())
            .testTag(HelpTags.READER_CONTENT)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .testTag(HelpTags.READER_ERROR_TITLE)
                .focusRequester(focusRequester)
                .focusable()
                .liveRegionPolite(),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(HelpReaderTags.READER_ERROR),
        )
        if (copyCommand != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        copyStatus = if (
                            copyPlainText(context, copyCommand, copyCommand)
                        ) {
                            ReaderCopyStatus.COPIED
                        } else {
                            ReaderCopyStatus.FAILED
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(HelpTags.READER_COPY_INSTALL),
                ) {
                    Text(stringResource(R.string.help_copy_install_command))
                }
                when (copyStatus) {
                    ReaderCopyStatus.COPIED -> Text(
                        text = stringResource(R.string.help_copied),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .testTag(HelpTags.READER_COPIED)
                            .liveRegionPolite(),
                    )

                    ReaderCopyStatus.FAILED -> Text(
                        text = stringResource(R.string.help_copy_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .testTag(HelpTags.READER_COPY_FAILED)
                            .liveRegionPolite(),
                    )

                    ReaderCopyStatus.IDLE -> Unit
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(HelpTags.READER_RETRY),
                ) {
                    Text(stringResource(R.string.help_retry_action))
                }
            }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(HelpTags.READER_BACK_ACTION),
            ) {
                Text(stringResource(R.string.settings_back))
            }
        }
    }
}

@Composable
private fun failureMessage(reason: ManPageFailure): String = stringResource(
    when (reason) {
        ManPageFailure.RENDER_FAILED -> R.string.help_reader_failure_render
        ManPageFailure.TIMED_OUT -> R.string.help_reader_failure_timeout
        ManPageFailure.EMPTY_OUTPUT -> R.string.help_reader_failure_empty
        ManPageFailure.SERVICE_UNAVAILABLE -> R.string.help_reader_failure_service
    },
)

private const val LINK_BLOCKED_NOTICE_MS = 4_000L
