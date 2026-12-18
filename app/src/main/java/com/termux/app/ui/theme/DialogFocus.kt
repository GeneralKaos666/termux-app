package com.termux.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController

/**
 * Requests focus and shows the keyboard once the dialog window owns platform focus; a request made
 * before the window is focused is dropped.
 */
@Composable
internal fun DialogFocusEffect(
    visible: Boolean,
    focusRequester: FocusRequester,
    keyboard: SoftwareKeyboardController?,
) {
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(visible, windowFocused) {
        if (visible && windowFocused) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
}
