package com.termux.app.domain.help

/** A destination in the Help navigation stack. */
sealed interface HelpRoute {
    data object Home : HelpRoute

    data class Topic(
        val id: HelpTopicId,
        val directEntry: Boolean = false,
    ) : HelpRoute

    data object ManPages : HelpRoute

    data class ManPageReader(val key: ManPageKey) : HelpRoute
}

/** Immutable Help navigation stack; the root entry is never popped by [pop]. */
data class HelpNavState(val stack: List<HelpRoute>) {
    init {
        require(stack.isNotEmpty()) { "Help navigation needs at least one route" }
    }

    val current: HelpRoute get() = stack.last()

    val canPop: Boolean get() = stack.size > 1

    fun push(route: HelpRoute): HelpNavState = copy(stack = stack + route)

    fun pop(): HelpNavState = if (canPop) copy(stack = stack.dropLast(1)) else this

    fun openTopic(id: HelpTopicId): HelpNavState = push(HelpRoute.Topic(id))

    fun openHomeRoot(): HelpNavState = HomeState

    companion object {
        private val HomeState = HelpNavState(listOf(HelpRoute.Home))

        /** Launches to Home for missing/unknown IDs, or a direct-entry page for a known topic. */
        fun forLaunch(rawTopic: String?): HelpNavState =
            HelpTopicId.fromWire(rawTopic)?.let(::forTopic) ?: HomeState

        /** Pushes a direct-entry topic as its own root, so system Back returns to the caller. */
        fun forTopic(id: HelpTopicId): HelpNavState =
            HelpNavState(listOf(HelpRoute.Topic(id, directEntry = true)))
    }
}
