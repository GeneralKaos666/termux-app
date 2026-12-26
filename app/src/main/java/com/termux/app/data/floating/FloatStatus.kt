package com.termux.app.data.floating

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-wide snapshot of the in-app floating terminal's runtime state. */
data class FloatStatusSnapshot(
    val windowShown: Boolean = false,
    val bubbleVisible: Boolean = false,
    val sessionRunning: Boolean = false,
)

/**
 * Observable runtime state of the floating terminal for surfaces outside its overlay, such as the
 * Settings hub. In-memory by design: when the process dies the overlay and its session die too.
 */
object FloatStatus {
    private val mutableState = MutableStateFlow(FloatStatusSnapshot())
    val state: StateFlow<FloatStatusSnapshot> = mutableState.asStateFlow()

    fun snapshot(): FloatStatusSnapshot = mutableState.value

    fun update(transform: (FloatStatusSnapshot) -> FloatStatusSnapshot) {
        mutableState.value = transform(mutableState.value)
    }

    internal fun reset() {
        mutableState.value = FloatStatusSnapshot()
    }
}
