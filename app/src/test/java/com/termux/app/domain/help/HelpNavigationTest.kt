package com.termux.app.domain.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpNavigationTest {

    @Test
    fun `every topic id round trips through its wire value`() {
        assertEquals(14, HelpTopicId.entries.size)
        for (topic in HelpTopicId.entries) {
            assertEquals(topic, HelpTopicId.fromWire(topic.wire))
        }
    }

    @Test
    fun `unknown and missing wire values are rejected`() {
        assertNull(HelpTopicId.fromWire(null))
        assertNull(HelpTopicId.fromWire(""))
        assertNull(HelpTopicId.fromWire("old-topic"))
        assertNull(HelpTopicId.fromWire("KEYBOARD"))
    }

    @Test
    fun `launch without a known topic opens Home`() {
        for (raw in listOf(null, "", "old-topic")) {
            val state = HelpNavState.forLaunch(raw)
            assertEquals(listOf<HelpRoute>(HelpRoute.Home), state.stack)
            assertEquals(HelpRoute.Home, state.current)
            assertFalse(state.canPop)
        }
    }

    @Test
    fun `launch with a topic opens a direct entry stack that cannot pop`() {
        val state = HelpNavState.forLaunch(HelpTopicId.KEYBOARD.wire)

        assertEquals(listOf<HelpRoute>(HelpRoute.Topic(HelpTopicId.KEYBOARD, directEntry = true)), state.stack)
        assertEquals(HelpRoute.Topic(HelpTopicId.KEYBOARD, directEntry = true), state.current)
        assertFalse(state.canPop)
        assertEquals(state, state.pop())
    }

    @Test
    fun `forTopic builds the same direct entry stack`() {
        assertEquals(
            HelpNavState.forLaunch(HelpTopicId.APPEARANCE.wire),
            HelpNavState.forTopic(HelpTopicId.APPEARANCE),
        )
    }

    @Test
    fun `openTopic pushes a non-direct entry and pop returns Home`() {
        val home = HelpNavState.forLaunch(null)
        val topic = home.openTopic(HelpTopicId.SESSIONS_AND_FLOAT)
        val reader = topic.push(HelpRoute.ManPageReader(ManPageKey("ls", 1)))

        assertTrue(topic.canPop)
        assertEquals(
            HelpRoute.Topic(HelpTopicId.SESSIONS_AND_FLOAT, directEntry = false),
            topic.current,
        )
        assertTrue(reader.canPop)
        assertEquals(topic, reader.pop())
        assertEquals(home, topic.pop())
    }

    @Test
    fun `man pages and reader push and pop in order`() {
        val home = HelpNavState.forLaunch(null)
        val pages = home.push(HelpRoute.ManPages)
        val reader = pages.push(HelpRoute.ManPageReader(ManPageKey("printf", 3)))

        assertEquals(HelpRoute.ManPages, pages.current)
        assertEquals(HelpRoute.ManPageReader(ManPageKey("printf", 3)), reader.current)
        assertTrue(reader.canPop)
        assertEquals(pages, reader.pop())
        assertEquals(home, pages.pop())
    }

    @Test
    fun `openHomeRoot replaces the whole stack`() {
        val deep = HelpNavState.forLaunch(null)
            .openTopic(HelpTopicId.KEYBOARD)
            .push(HelpRoute.ManPages)
            .push(HelpRoute.ManPageReader(ManPageKey("ls", 1)))

        assertEquals(HelpNavState.forLaunch(null), deep.openHomeRoot())
    }

    @Test
    fun `topic models carry typed related topics and external links`() {
        val topic = HelpTopic(
            id = HelpTopicId.GETTING_STARTED,
            title = "Getting started",
            summary = "Summary",
            keywords = listOf("start"),
            blocks = listOf(
                HelpBlock.Heading("Heading"),
                HelpBlock.Paragraph("Paragraph"),
                HelpBlock.Bullets(listOf("One")),
                HelpBlock.Code("pwd"),
                HelpBlock.Note("Note"),
                HelpBlock.RelatedTopics(listOf(HelpTopicId.KEYBOARD)),
                HelpBlock.ExternalLink("Wiki", "https://wiki.termux.com"),
            ),
        )

        assertEquals(HelpTopicId.GETTING_STARTED, topic.id)
        assertEquals(7, topic.blocks.size)
        val related = topic.blocks.filterIsInstance<HelpBlock.RelatedTopics>().single()
        assertNotNull(related.topics.single())
        assertTrue(related.topics.single() == HelpTopicId.KEYBOARD)
    }
}
