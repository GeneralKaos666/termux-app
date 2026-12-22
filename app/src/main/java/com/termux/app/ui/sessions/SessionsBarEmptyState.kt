package com.termux.app.ui.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.sessions.StarterCommand

/**
 * The empty bar: a prompt glyph followed by either a "start session" tap target or one chip per
 * starter command, so a fresh install can open its first session without the palette.
 */
@Composable
internal fun SessionsBarEmptyState(
    starterCommands: List<StarterCommand>,
    onNewSession: () -> Unit,
    onStarterCommand: (String) -> Unit,
    startSessionLabel: String,
    modifier: Modifier = Modifier,
) {
    Row(
        // The three starter chips can exceed a narrow screen; scrolling them keeps the trailing
        // "+" reachable instead of letting the row push it off the edge. The row stays transparent
        // so the parent bar's fill/transparency (and bell flash) show through the middle area.
        modifier = modifier
            .testTag(SessionsBarTags.EMPTY_STATE)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "$",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.clearAndSetSemantics { },
        )
        if (starterCommands.isEmpty()) {
            // A clickable Text rather than a TextButton, but still inside a 48dp box so the empty
            // bar matches the populated bar's touch targets.
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onNewSession)
                    .padding(horizontal = 8.dp)
                    .semantics {
                        contentDescription = startSessionLabel
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.action_start_session),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            starterCommands.forEach { starter ->
                val runLabel = stringResource(R.string.starter_command_run, starterLabel(starter.command))
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable { onStarterCommand(starter.command) }
                        .padding(horizontal = 10.dp)
                        .semantics {
                            contentDescription = runLabel
                            role = Role.Button
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = starterLabel(starter.command),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

/** Display label for a starter command; the command itself is what gets run. */
@Composable
internal fun starterLabel(command: String): String = when (command) {
    "pkg upgrade" -> stringResource(R.string.starter_command_pkg_upgrade)
    "pkg install neofetch" -> stringResource(R.string.starter_command_pkg_install_neofetch)
    "ls" -> stringResource(R.string.starter_command_ls)
    else -> command
}
