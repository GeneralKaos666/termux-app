package com.termux.app.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.keys.QuickActionIcons
import androidx.core.graphics.drawable.toDrawable

/** The page colour every secondary screen shares: the scheme background, with cards carrying the lift. */
internal fun secondaryScreenBackdrop(scheme: ColorScheme): Color = scheme.background

/**
 * The common secondary-screen frame.
 *
 * The back control and title live in a fixed row, so they cannot scroll away. Screens provide only
 * their body; dialog hosts stay outside the scaffold.
 */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTestTag: String? = null,
    onHelp: (() -> Unit)? = null,
    showTitle: Boolean = true,
    titleMaxLines: Int = 2,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val backdrop = secondaryScreenBackdrop(MaterialTheme.colorScheme)
    val view = LocalView.current
    DisposableEffect(backdrop) {
        // The window shows through before Compose draws and behind scrolled content. Keyed on
        // backdrop so unrelated recompositions keep the same window drawable.
        (view.context as? Activity)?.window?.setBackgroundDrawable(backdrop.toArgb().toDrawable())
        onDispose {}
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            IconButton(
                onClick = onBack,
                modifier = (if (backTestTag != null) Modifier.testTag(backTestTag) else Modifier)
                    .size(48.dp),
            ) {
                Icon(
                    imageVector = QuickActionIcons.ArrowBack,
                    contentDescription = stringResource(R.string.settings_back),
                )
            }
            if (showTitle) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            if (onHelp != null) {
                IconButton(onClick = onHelp) {
                    Icon(
                        imageVector = ShellIcons.Help,
                        contentDescription = stringResource(R.string.settings_help_summary),
                    )
                }
            }
            actions()
        }
        content(Modifier.weight(1f).fillMaxWidth())
    }
}
