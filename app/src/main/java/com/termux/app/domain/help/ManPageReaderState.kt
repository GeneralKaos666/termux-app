package com.termux.app.domain.help

/** Observable states for one manpage reader destination. */
sealed interface ManPageReaderState {
    data object Idle : ManPageReaderState

    data object Connecting : ManPageReaderState

    data object Loading : ManPageReaderState

    data class Ready(val html: String) : ManPageReaderState

    data object MissingTool : ManPageReaderState

    data object EmptyIndex : ManPageReaderState

    data class Failed(val reason: ManPageFailure) : ManPageReaderState
}

/** Reason a manpage render could not produce readable HTML. */
enum class ManPageFailure {
    RENDER_FAILED,
    TIMED_OUT,
    EMPTY_OUTPUT,
    SERVICE_UNAVAILABLE,
}

/** Pure state transitions for starting, completing and retrying a manpage render. */
object ManPageReaderTransitions {

    fun start(
        hasPages: Boolean,
        selectedExists: Boolean,
        serviceAvailable: Boolean,
        mandocAvailable: Boolean,
    ): ManPageReaderState = when {
        !hasPages || !selectedExists -> ManPageReaderState.EmptyIndex
        !serviceAvailable -> ManPageReaderState.Failed(ManPageFailure.SERVICE_UNAVAILABLE)
        !mandocAvailable -> ManPageReaderState.MissingTool
        else -> ManPageReaderState.Loading
    }

    fun complete(
        exitStatus: Int?,
        html: String?,
        timedOut: Boolean,
    ): ManPageReaderState = when {
        timedOut -> ManPageReaderState.Failed(ManPageFailure.TIMED_OUT)
        exitStatus != 0 -> ManPageReaderState.Failed(ManPageFailure.RENDER_FAILED)
        html.isNullOrBlank() -> ManPageReaderState.Failed(ManPageFailure.EMPTY_OUTPUT)
        else -> ManPageReaderState.Ready(html)
    }

    fun retry(current: ManPageReaderState): ManPageReaderState = when (current) {
        is ManPageReaderState.MissingTool,
        is ManPageReaderState.EmptyIndex,
        is ManPageReaderState.Failed,
        -> ManPageReaderState.Loading
        is ManPageReaderState.Idle,
        is ManPageReaderState.Connecting,
        is ManPageReaderState.Loading,
        is ManPageReaderState.Ready,
        -> current
    }
}
