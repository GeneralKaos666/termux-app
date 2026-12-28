package com.termux.app.ui.help

import android.os.Bundle
import com.termux.app.domain.help.HelpNavState
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpStateHolderTest {

    @Test
    fun `starts at home root and cannot go back`() {
        val holder = HelpStateHolder(null)

        assertEquals(HelpNavState.forLaunch(null), holder.navigation)
        assertEquals(HelpRoute.Home, holder.navigation.current)
        assertEquals("", holder.homeQuery)
        assertEquals("", holder.manPageQuery)
        assertNull(holder.manPageSection)
        assertFalse(holder.back())
        assertEquals(HelpRoute.Home, holder.navigation.current)
    }

    @Test
    fun `navigation methods push and pop the stack and browse all resets to home`() {
        val holder = HelpStateHolder(null)

        holder.openTopic(HelpTopicId.KEYBOARD)
        assertEquals(HelpRoute.Topic(HelpTopicId.KEYBOARD), holder.navigation.current)
        assertTrue(holder.navigation.canPop)

        holder.openManPages()
        assertEquals(HelpRoute.ManPages, holder.navigation.current)

        val key = ManPageKey("git", 1)
        holder.openManPage(key)
        assertEquals(HelpRoute.ManPageReader(key), holder.navigation.current)

        holder.homeQuery = "git"
        holder.manPageQuery = "ls"
        holder.manPageSection = 1
        assertTrue(holder.back())
        assertEquals(HelpRoute.ManPages, holder.navigation.current)
        assertTrue(holder.back())
        assertEquals(HelpRoute.Topic(HelpTopicId.KEYBOARD), holder.navigation.current)
        assertTrue(holder.back())
        assertEquals(HelpRoute.Home, holder.navigation.current)
        assertFalse(holder.back())
        assertEquals("git", holder.homeQuery)
        assertEquals("ls", holder.manPageQuery)
        assertEquals(1, holder.manPageSection)

        holder.openTopic(HelpTopicId.APPEARANCE)
        holder.openHomeRoot()
        assertEquals(HelpNavState.forLaunch(null), holder.navigation)
    }

    @Test
    fun `save and restore keep stack queries section and reader key without paths or html`() {
        val holder = HelpStateHolder(null)
        holder.homeQuery = "git"
        holder.homeSection = HomeSection.TROUBLESHOOTING
        holder.manPageQuery = "ls"
        holder.manPageSection = 3
        holder.openTopic(HelpTopicId.COMPANION_APPS)
        holder.openManPages()
        val key = ManPageKey("git", 1)
        holder.openManPage(key)

        val saved = Bundle()
        holder.save(saved)
        assertFalse(saved.toString().contains("/man/"))
        assertFalse(saved.keySet().any { it.contains("path", ignoreCase = true) })
        assertFalse(saved.keySet().any { it.contains("html", ignoreCase = true) })
        assertFalse(saved.toString().contains("<html"))

        val restored = HelpStateHolder(saved)
        assertEquals(holder.navigation, restored.navigation)
        assertEquals("git", restored.homeQuery)
        assertEquals(HomeSection.TROUBLESHOOTING, restored.homeSection)
        assertEquals("ls", restored.manPageQuery)
        assertEquals(3, restored.manPageSection)
        assertEquals(HelpRoute.ManPageReader(key), restored.navigation.current)
    }

    @Test
    fun `malformed saved routes fall back to home while valid queries survive`() {
        val bogusKind = Bundle().apply {
            putInt(HelpStateKeys.STACK_SIZE, 1)
            putString(HelpStateKeys.kind(0), "bogus")
            putString(HelpStateKeys.HOME_QUERY, "appearance")
            putInt(HelpStateKeys.MAN_SECTION, 99)
        }
        val bogusKindHolder = HelpStateHolder(bogusKind)
        assertEquals(HelpRoute.Home, bogusKindHolder.navigation.current)
        assertEquals("appearance", bogusKindHolder.homeQuery)
        assertNull(bogusKindHolder.manPageSection)

        val unknownTopic = Bundle().apply {
            putInt(HelpStateKeys.STACK_SIZE, 1)
            putString(HelpStateKeys.kind(0), "topic")
            putString(HelpStateKeys.topic(0), "does-not-exist")
        }
        assertEquals(HelpRoute.Home, HelpStateHolder(unknownTopic).navigation.current)

        val badReader = Bundle().apply {
            putInt(HelpStateKeys.STACK_SIZE, 1)
            putString(HelpStateKeys.kind(0), "reader")
            putString(HelpStateKeys.manName(0), "git")
            putInt(HelpStateKeys.manSection(0), 0)
        }
        assertEquals(HelpRoute.Home, HelpStateHolder(badReader).navigation.current)

        val emptyStack = Bundle().apply { putInt(HelpStateKeys.STACK_SIZE, 0) }
        assertEquals(HelpRoute.Home, HelpStateHolder(emptyStack).navigation.current)
    }

    @Test
    fun `saved direct topic root stays a single entry stack`() {
        val holder = HelpStateHolder(null, HelpNavState.forLaunch(HelpTopicId.KEYBOARD.wire))
        assertEquals(
            HelpRoute.Topic(HelpTopicId.KEYBOARD, directEntry = true),
            holder.navigation.current,
        )
        assertFalse(holder.navigation.canPop)
        assertFalse(holder.back())

        val saved = Bundle()
        holder.save(saved)
        val restored = HelpStateHolder(saved)
        assertEquals(holder.navigation, restored.navigation)
        assertFalse(restored.back())
    }
}
