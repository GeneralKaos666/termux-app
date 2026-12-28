package com.termux.app.ui.help

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.help.HelpNavState
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageKey

/** Saved-state keys for the Help navigation stack and local search fields. */
internal object HelpStateKeys {
    const val STACK_SIZE = "help_state_stack_size"
    const val HOME_QUERY = "help_state_home_query"
    const val MAN_QUERY = "help_state_man_query"
    const val MAN_SECTION = "help_state_man_section"
    const val HOME_SECTION = "help_state_home_section"

    fun kind(index: Int): String = "help_state_kind_$index"

    fun topic(index: Int): String = "help_state_topic_$index"

    fun direct(index: Int): String = "help_state_direct_$index"

    fun manName(index: Int): String = "help_state_man_name_$index"

    fun manSection(index: Int): String = "help_state_man_section_$index"
}

/**
 * Observable Help navigation and filter state. Saves only route identities, flags, queries and the
 * section filter; no manpage paths or rendered HTML are persisted.
 */
internal class HelpStateHolder(
    savedState: Bundle?,
    initialNavigation: HelpNavState = HelpNavState.forLaunch(null),
) {
    var navigation: HelpNavState by mutableStateOf(restoreNavigation(savedState, initialNavigation))
        private set

    var homeQuery: String by mutableStateOf(savedState?.getString(HelpStateKeys.HOME_QUERY).orEmpty())

    var manPageQuery: String by mutableStateOf(savedState?.getString(HelpStateKeys.MAN_QUERY).orEmpty())

    var manPageSection: Int? by mutableStateOf(restoreSection(savedState))

    var homeSection: HomeSection by mutableStateOf(restoreHomeSection(savedState))

    fun openTopic(id: HelpTopicId) {
        navigation = navigation.openTopic(id)
    }

    fun openManPages() {
        navigation = navigation.push(HelpRoute.ManPages)
    }

    fun openManPage(key: ManPageKey) {
        navigation = navigation.push(HelpRoute.ManPageReader(key))
    }

    fun openHomeRoot() {
        navigation = navigation.openHomeRoot()
    }

    fun back(): Boolean {
        if (!navigation.canPop) return false
        navigation = navigation.pop()
        return true
    }

    fun save(outState: Bundle) {
        val stack = navigation.stack
        outState.putInt(HelpStateKeys.STACK_SIZE, stack.size)
        stack.forEachIndexed { index, route ->
            when (route) {
                HelpRoute.Home -> outState.putString(HelpStateKeys.kind(index), "home")
                is HelpRoute.Topic -> {
                    outState.putString(HelpStateKeys.kind(index), "topic")
                    outState.putString(HelpStateKeys.topic(index), route.id.wire)
                    outState.putBoolean(HelpStateKeys.direct(index), route.directEntry)
                }
                HelpRoute.ManPages -> outState.putString(HelpStateKeys.kind(index), "manpages")
                is HelpRoute.ManPageReader -> {
                    outState.putString(HelpStateKeys.kind(index), "reader")
                    outState.putString(HelpStateKeys.manName(index), route.key.name)
                    outState.putInt(HelpStateKeys.manSection(index), route.key.section)
                }
            }
        }
        outState.putString(HelpStateKeys.HOME_QUERY, homeQuery)
        outState.putString(HelpStateKeys.MAN_QUERY, manPageQuery)
        outState.putInt(HelpStateKeys.MAN_SECTION, manPageSection ?: -1)
        outState.putString(HelpStateKeys.HOME_SECTION, homeSection.name)
    }

    private companion object {
        fun restoreSection(savedState: Bundle?): Int? =
            savedState?.getInt(HelpStateKeys.MAN_SECTION, -1)?.takeIf { it in 1..8 }

        fun restoreHomeSection(savedState: Bundle?): HomeSection =
            savedState?.getString(HelpStateKeys.HOME_SECTION)?.let { name ->
                HomeSection.entries.firstOrNull { it.name == name }
            } ?: HomeSection.GUIDES

        fun restoreNavigation(savedState: Bundle?, initial: HelpNavState): HelpNavState {
            if (savedState == null) return initial
            val size = savedState.getInt(HelpStateKeys.STACK_SIZE, 0)
            if (size <= 0) return HelpNavState.forLaunch(null)
            val routes = ArrayList<HelpRoute>(size)
            for (index in 0 until size) {
                val route = when (savedState.getString(HelpStateKeys.kind(index))) {
                    "home" -> HelpRoute.Home
                    "topic" -> {
                        val id = HelpTopicId.fromWire(savedState.getString(HelpStateKeys.topic(index)))
                            ?: return HelpNavState.forLaunch(null)
                        HelpRoute.Topic(id, savedState.getBoolean(HelpStateKeys.direct(index), false))
                    }
                    "manpages" -> HelpRoute.ManPages
                    "reader" -> {
                        val name = savedState.getString(HelpStateKeys.manName(index))
                        val section = savedState.getInt(HelpStateKeys.manSection(index), -1)
                        if (name.isNullOrBlank() || section !in 1..8) {
                            return HelpNavState.forLaunch(null)
                        }
                        HelpRoute.ManPageReader(ManPageKey(name, section))
                    }
                    else -> return HelpNavState.forLaunch(null)
                }
                routes += route
            }
            return runCatching { HelpNavState(routes) }.getOrElse { HelpNavState.forLaunch(null) }
        }
    }
}
