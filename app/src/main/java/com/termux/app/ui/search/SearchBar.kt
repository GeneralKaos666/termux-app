package com.termux.app.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.materialIcon

/**
 * Floating find bar. Behavior lives in [SearchSession]; this composable only renders state and
 * forwards input. Enter/Shift+Enter step matches and Escape closes.
 */
@Composable
fun SearchBar(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onToggleRegex: () -> Unit,
    onToggleWord: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val closeDescription = stringResource(R.string.search_close)
    val previousDescription = stringResource(R.string.search_previous)
    val nextDescription = stringResource(R.string.search_next)
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) {
        // Focus only once the dialog window owns platform focus; requesting earlier is dropped.
        if (windowFocused) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when {
                                event.key == Key.Escape -> {
                                    onClose(); true
                                }
                                event.key == Key.Enter && event.isShiftPressed -> {
                                    onPrevious(); true
                                }
                                event.key == Key.Enter -> {
                                    onNext(); true
                                }
                                else -> false
                            }
                        },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                )
                TextButton(
                    onClick = onClose,
                    modifier = Modifier.semantics { contentDescription = closeDescription },
                ) {
                    Icon(
                        imageVector = SearchIcons.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.query.isNotEmpty()) {
                    Text(
                        text = "${if (state.activeIndex >= 0) state.activeIndex + 1 else 0}/${state.matches.size}",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 12.dp, end = 6.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                ToggleButton("Aa", state.ignoreCase, onToggleCase, stringResource(R.string.search_case))
                ToggleButton(".*", state.useRegex, onToggleRegex, stringResource(R.string.search_regex))
                ToggleButton("W", state.wholeWord, onToggleWord, stringResource(R.string.search_whole_word))
                TextButton(
                    onClick = onPrevious,
                    modifier = Modifier.semantics { contentDescription = previousDescription },
                ) {
                    Icon(
                        imageVector = SearchIcons.Previous,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                TextButton(
                    onClick = onNext,
                    modifier = Modifier.semantics { contentDescription = nextDescription },
                ) {
                    Icon(
                        imageVector = SearchIcons.Next,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            state.regexError?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .padding(start = 12.dp, top = 2.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

@Composable
private fun ToggleButton(label: String, active: Boolean, onClick: () -> Unit, description: String) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            contentDescription = description
            selected = active
            role = androidx.compose.ui.semantics.Role.Checkbox
            toggleableState = androidx.compose.ui.state.ToggleableState(active)
        },
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        ),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** Material glyphs for the find bar, matching the icon language used across the shell. */
private object SearchIcons {
    val Close: ImageVector = materialIcon(
        "Close",
        "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z",
    )

    val Previous: ImageVector = materialIcon(
        "ArrowUpward",
        "M4 12l1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z",
    )

    val Next: ImageVector = materialIcon(
        "ArrowDownward",
        "M20 12l-1.41-1.41L13 16.17V4h-2v12.17l-5.58-5.59L4 12l8 8 8-8z",
    )
}
