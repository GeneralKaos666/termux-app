package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * A zero-content marker that scrolls its parent scroll container to this key when it matches the
 * settings-search target. Setting search passes the leaf key through the Appearance intent.
 */
@Composable
internal fun TargetAnchor(targetKey: String?, key: String) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey == key) {
            delay(60)
            requester.bringIntoView()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .bringIntoViewRequester(requester),
    )
}
