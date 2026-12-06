package com.termux.app.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R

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
                ) { Text("✕") }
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
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp),
                    )
                }
                ToggleButton("Aa", state.ignoreCase, onToggleCase, stringResource(R.string.search_case))
                ToggleButton(".*", state.useRegex, onToggleRegex, stringResource(R.string.search_regex))
                ToggleButton("W", state.wholeWord, onToggleWord, stringResource(R.string.search_whole_word))
                TextButton(
                    onClick = onPrevious,
                    modifier = Modifier.semantics { contentDescription = previousDescription },
                ) { Text("↑") }
                TextButton(
                    onClick = onNext,
                    modifier = Modifier.semantics { contentDescription = nextDescription },
                ) { Text("↓") }
            }
            state.regexError?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp),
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
