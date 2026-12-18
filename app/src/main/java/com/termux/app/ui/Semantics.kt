package com.termux.app.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/** Marks a live-updating message as a polite live region. */
internal fun Modifier.liveRegionPolite(): Modifier = semantics {
    liveRegion = LiveRegionMode.Polite
}
