package com.termux.app.ui.indicator

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.customization.indicator.IndicatorPayload

/**
 * Compose-observable session indicator request posted from the activity and rendered by the
 * shell overlay. [sequence] increments on every [show] so a repeated event still restarts the
 * overlay timer and animation.
 */
class SessionIndicatorState {
    var payload: IndicatorPayload? by mutableStateOf(null)
        private set
    var sequence by mutableIntStateOf(0)
        private set

    /** Replaces the visible payload and bumps [sequence]. */
    fun show(payload: IndicatorPayload) {
        this.payload = payload
        sequence++
    }

    /** Removes the payload without resetting [sequence]. */
    fun clear() {
        payload = null
    }
}
