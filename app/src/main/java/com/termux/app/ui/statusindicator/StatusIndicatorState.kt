package com.termux.app.ui.statusindicator

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.customization.statusindicator.StatusIndicatorPayload

/**
 * Compose-observable session status indicator request posted from the activity and rendered by the
 * shell overlay. [sequence] increments on every [show] so a repeated event still restarts the
 * overlay timer and animation.
 */
class StatusIndicatorState {
    var payload: StatusIndicatorPayload? by mutableStateOf(null)
        private set
    var sequence by mutableIntStateOf(0)
        private set

    /** Replaces the visible payload and bumps [sequence]. */
    fun show(payload: StatusIndicatorPayload) {
        this.payload = payload
        sequence++
    }

    /** Removes the payload without resetting [sequence]. */
    fun clear() {
        payload = null
    }
}
