package com.termux.app.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.materialIcon
import com.termux.app.ui.theme.DialogFocusEffect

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
    DialogFocusEffect(visible = true, focusRequester = focusRequester, keyboard = keyboard)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            // Escape belongs to the whole dialog, not just the text field: with focus on a mode
            // toggle or a navigation button the keyboard must still close the search.
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onClose()
                    true
                } else {
                    false
                }
            },
        shape = MaterialTheme.shapes.large,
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
                SearchIconButton(ShellIcons.Close, closeDescription, onClose)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.query.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.search_match_counter,
                            if (state.activeIndex >= 0) state.activeIndex + 1 else 0,
                            state.matches.size,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 12.dp, end = 6.dp)
                            .liveRegionPolite(),
                    )
                }
                ToggleButton(
                    label = stringResource(R.string.search_case_glyph),
                    // The label is "Match case", so checked means case-sensitive, the inverse of
                    // the state's ignoreCase flag.
                    active = !state.ignoreCase,
                    onClick = onToggleCase,
                    description = stringResource(R.string.search_case),
                )
                ToggleButton(
                    label = stringResource(R.string.search_regex_glyph),
                    active = state.useRegex,
                    onClick = onToggleRegex,
                    description = stringResource(R.string.search_regex),
                )
                ToggleButton(
                    label = stringResource(R.string.search_whole_word_glyph),
                    active = state.wholeWord,
                    onClick = onToggleWord,
                    description = stringResource(R.string.search_whole_word),
                )
                SearchIconButton(SearchIcons.Previous, previousDescription, onPrevious)
                SearchIconButton(SearchIcons.Next, nextDescription, onNext)
            }
            state.regexError?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .padding(start = 12.dp, top = 2.dp)
                        .liveRegionPolite(),
                )
            }
        }
    }
}

@Composable
private fun SearchIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ToggleButton(label: String, active: Boolean, onClick: () -> Unit, description: String) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            contentDescription = description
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
    val Previous: ImageVector = materialIcon(
        "ArrowUpward",
        "M4 12l1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z",
    )

    val Next: ImageVector = materialIcon(
        "ArrowDownward",
        "M20 12l-1.41-1.41L13 16.17V4h-2v12.17l-5.58-5.59L4 12l8 8 8-8z",
    )
}
