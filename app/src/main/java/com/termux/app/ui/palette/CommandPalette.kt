package com.termux.app.ui.palette

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.palette.PaletteEntry
import com.termux.app.domain.palette.PaletteSection
import com.termux.app.domain.palette.section
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.theme.AnimatedShellDialog
import com.termux.app.ui.theme.DialogFocusEffect
import com.termux.app.ui.theme.FullscreenShellDialogProperties

/**
 * The command palette: a query field and a ranked list of actions, sessions and snippets.
 *
 * Rendered as a real dialog while [state] is visible, so accessibility services focus the palette
 * and cannot reach the terminal or chrome underneath. Keyboard-first: Up/Down move the selection,
 * Enter runs it and Escape dismisses, so it is usable with a hardware keyboard and without leaving
 * the terminal.
 */
@Composable
fun CommandPalette(
    state: PaletteState,
    onChoose: (PaletteEntry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    AnimatedShellDialog(
        visible = state.visible,
        onDismissRequest = onDismiss,
        properties = FullscreenShellDialogProperties,
    ) {
        DialogFocusEffect(
            visible = state.visible,
            focusRequester = focusRequester,
            keyboard = keyboard,
        )
        Box(
            modifier = modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> {
                            state.moveSelection(1)
                            true
                        }
                        Key.DirectionUp -> {
                            state.moveSelection(-1)
                            true
                        }
                        Key.Enter, Key.NumPadEnter -> {
                            state.selected()?.let(onChoose)
                            true
                        }
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        else -> false
                    }
                },
        ) {
            // Transparent tap catcher; the dialog window provides the dim, so the app does not
            // stack a second scrim on top of it.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) },
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent()
                        }
                    },
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    TextField(
                        value = state.query,
                        onValueChange = state::updateQuery,
                        label = { Text(stringResource(R.string.palette_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = { state.selected()?.let(onChoose) },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )

                    if (state.filtered.isEmpty()) {
                        Text(
                            text = stringResource(R.string.palette_no_match),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(16.dp)
                                .liveRegionPolite(),
                        )
                    } else {
                        val listState = rememberLazyListState()
                        LaunchedEffect(
                            state.selectedIndex,
                            state.filtered.size,
                            state.query,
                            state.filtered.firstOrNull()?.id,
                        ) {
                            if (state.filtered.isNotEmpty()) {
                                listState.animateScrollToItem(
                                    state.selectedIndex.coerceIn(0, state.filtered.lastIndex),
                                )
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).selectableGroup(),
                        ) {
                            itemsIndexed(
                                items = state.filtered,
                                key = { _, entry -> entry.id },
                            ) { index, entry ->
                                val section = entry.action.section()
                                if (index == 0 || state.filtered[index - 1].action.section() != section) {
                                    Text(
                                        text = stringResource(section.labelRes()),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                                            .semantics { heading() },
                                    )
                                }
                                val selected = index == state.selectedIndex
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                Color.Transparent
                                            }
                                        )
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = { onChoose(entry) },
                                        )
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = entry.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (entry.hint != null) {
                                        Text(
                                            text = entry.hint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun PaletteSection.labelRes(): Int = when (this) {
    PaletteSection.ACTIONS -> R.string.palette_section_actions
    PaletteSection.SESSIONS -> R.string.palette_section_sessions
    PaletteSection.SNIPPETS -> R.string.palette_section_snippets
}
