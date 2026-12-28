package com.termux.app.data.help

import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpCompanion
import com.termux.app.domain.help.HelpSearch
import com.termux.app.domain.help.HelpSearchMatch
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopicId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpCatalogTest {

    private val expectedOrder = listOf(
        HelpTopicId.GETTING_STARTED,
        HelpTopicId.SESSIONS_AND_FLOAT,
        HelpTopicId.KEYBOARD,
        HelpTopicId.TERMINAL_CONTROLS,
        HelpTopicId.APPEARANCE,
        HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE,
        HelpTopicId.BACKUP_RESTORE,
        HelpTopicId.ADVANCED_NOTIFICATIONS,
        HelpTopicId.COMPANION_APPS,
        HelpTopicId.TROUBLESHOOTING_STARTUP,
        HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY,
        HelpTopicId.TROUBLESHOOTING_BACKUP,
        HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE,
        HelpTopicId.TROUBLESHOOTING_MANPAGES,
    )

    private fun HelpCatalog.textFor(id: HelpTopicId): String {
        val topic = requireNotNull(find(id))
        return buildString {
            append(topic.title).append(' ')
            append(topic.summary).append(' ')
            append(topic.keywords.joinToString(" ")).append(' ')
            for (block in topic.blocks) {
                when (block) {
                    is HelpBlock.Heading -> append(block.text)
                    is HelpBlock.Paragraph -> append(block.text)
                    is HelpBlock.Bullets -> append(block.items.joinToString(" "))
                    is HelpBlock.Code -> append(block.text)
                    is HelpBlock.Note -> append(block.text)
                    is HelpBlock.RelatedTopics -> append(block.topics.joinToString(" ") { it.wire })
                    is HelpBlock.ExternalLink -> append(block.label)
                    is HelpBlock.Action -> append(block.label).append(' ').append(block.summary)
                }
                append(' ')
            }
        }
    }

    @Test
    fun `catalog lists the fourteen spec topics in order with unique ids`() {
        assertEquals(expectedOrder, HelpCatalog.topics.map { it.id })
        assertEquals(expectedOrder.size, HelpCatalog.topics.map { it.id }.distinct().size)
        assertEquals(HelpCatalog.topics.first(), HelpCatalog.find(expectedOrder.first()))
        for (topic in HelpCatalog.topics) {
            assertEquals(topic, HelpCatalog.find(topic.id))
        }
    }

    @Test
    fun `every guide has structured non-empty content and valid links`() {
        for (topic in HelpCatalog.topics) {
            assertTrue("${topic.id} title", topic.title.isNotBlank())
            assertTrue("${topic.id} summary", topic.summary.isNotBlank())
            assertTrue("${topic.id} keywords", topic.keywords.isNotEmpty())
            assertTrue("${topic.id} keywords non-blank", topic.keywords.all { it.isNotBlank() })
            assertTrue("${topic.id} blocks", topic.blocks.isNotEmpty())

            assertTrue("${topic.id} heading", topic.blocks.any { it is HelpBlock.Heading })
            assertTrue("${topic.id} paragraph", topic.blocks.any { it is HelpBlock.Paragraph })
            assertTrue("${topic.id} related", topic.blocks.any { it is HelpBlock.RelatedTopics })

            for (block in topic.blocks) {
                when (block) {
                    is HelpBlock.Heading -> assertTrue(block.text.isNotBlank())
                    is HelpBlock.Paragraph -> assertTrue(block.text.isNotBlank())
                    is HelpBlock.Bullets -> {
                        assertTrue(block.items.isNotEmpty())
                        assertTrue(block.items.all { it.isNotBlank() })
                    }
                    is HelpBlock.Code -> assertTrue(block.text.isNotBlank())
                    is HelpBlock.Note -> assertTrue(block.text.isNotBlank())
                    is HelpBlock.RelatedTopics -> {
                        assertTrue(block.topics.isNotEmpty())
                        assertFalse("${topic.id} self link", topic.id in block.topics)
                        assertTrue(block.topics.all { HelpCatalog.find(it) != null })
                    }
                    is HelpBlock.ExternalLink -> {
                        assertTrue(block.label.isNotBlank())
                        assertTrue(block.url.startsWith("https://"))
                    }
                    is HelpBlock.Action -> {
                        assertTrue(block.label.isNotBlank())
                        assertTrue(block.summary.isNotBlank())
                    }
                }
            }
        }
    }

    @Test
    fun `guides cover the fork workflows and describe shipped behaviour`() {
        val sessions = HelpCatalog.textFor(HelpTopicId.SESSIONS_AND_FLOAT).lowercase()
        assertTrue(sessions.contains("session bar"))
        assertTrue(sessions.contains("floating"))
        assertTrue(sessions.contains("rename"))

        val keyboard = HelpCatalog.textFor(HelpTopicId.KEYBOARD).lowercase()
        assertTrue(keyboard.contains("extra keys") || keyboard.contains("extra-keys"))
        assertTrue(keyboard.contains("swipe"))
        assertTrue(keyboard.contains("preset"))

        val controls = HelpCatalog.textFor(HelpTopicId.TERMINAL_CONTROLS).lowercase()
        assertTrue(controls.contains("context menu"))
        assertTrue(controls.contains("copy"))
        assertTrue(controls.contains("paste"))

        val appearance = HelpCatalog.textFor(HelpTopicId.APPEARANCE).lowercase()
        assertTrue(appearance.contains("appearance"))
        assertTrue(appearance.contains("theme"))
        assertTrue(appearance.contains("font"))

        val snippets = HelpCatalog.textFor(HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE).lowercase()
        assertTrue(snippets.contains("snippet"))
        assertTrue(snippets.contains("command palette"))

        val backup = HelpCatalog.textFor(HelpTopicId.BACKUP_RESTORE).lowercase()
        assertTrue(backup.contains("termux-sync"))
        assertTrue(backup.contains("restore"))
        assertTrue(backup.contains("autorun"))

        val advanced = HelpCatalog.textFor(HelpTopicId.ADVANCED_NOTIFICATIONS).lowercase()
        assertTrue(advanced.contains("notification"))
        assertTrue(advanced.contains("logging"))

        val starting = HelpCatalog.textFor(HelpTopicId.GETTING_STARTED).lowercase()
        assertTrue(starting.contains("bootstrap"))
        assertTrue(starting.contains("pkg install"))

        val companions = HelpCatalog.textFor(HelpTopicId.COMPANION_APPS).lowercase()
        for (label in listOf(
            "termux:api",
            "termux:x11",
            "termux:widget",
            "termux:boot",
            "termux:styling",
            "termux:float",
            "termux:tasker",
        )) {
            assertTrue("missing $label", companions.contains(label))
        }
    }

    @Test
    fun `troubleshooting topics offer copy diagnostics and all settings targets`() {
        val troubleshootingIds = listOf(
            HelpTopicId.TROUBLESHOOTING_STARTUP,
            HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY,
            HelpTopicId.TROUBLESHOOTING_BACKUP,
            HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE,
            HelpTopicId.TROUBLESHOOTING_MANPAGES,
        )
        val offered = HashSet<HelpSettingsTarget>()
        for (id in troubleshootingIds) {
            val topic = requireNotNull(HelpCatalog.find(id))
            val actions = topic.blocks.filterIsInstance<HelpBlock.Action>()
            assertTrue("$id should copy diagnostics", actions.any { it.action == HelpAction.CopyDiagnostics })
            val settings = actions.mapNotNull { (it.action as? HelpAction.OpenSettings)?.target }
            assertTrue("$id should open settings", settings.isNotEmpty())
            offered += settings
        }
        assertEquals(HelpSettingsTarget.entries.toSet(), offered)
    }

    @Test
    fun `diagnostics search explains every troubleshooting guide with the copy action`() {
        val results = HelpSearch.search("diagnostics", HelpCatalog.topics, emptyList())
        for (topic in HelpCatalog.topics.filter { it.id.isTroubleshooting }) {
            val match = results.guides.firstOrNull { it.topic.id == topic.id }?.match
            assertEquals(
                "expected visible action context for ${topic.id}",
                HelpSearchMatch.Action("Copy diagnostics"),
                match,
            )
        }
    }

    @Test
    fun `troubleshooting topics describe fork recovery paths and are searchable by action`() {
        val startup = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_STARTUP).lowercase()
        assertTrue(startup.contains("bootstrap"))
        assertTrue(startup.contains("storage"))
        assertTrue(startup.contains("pkg"))

        val input = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY).lowercase()
        assertTrue(input.contains("extra keys"))
        assertTrue(input.contains("keyboard"))
        assertTrue(input.contains("appearance"))
        assertTrue(input.contains("snippet"))

        val backup = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_BACKUP).lowercase()
        assertTrue(backup.contains("termux-sync"))
        assertTrue(backup.contains("python"))
        assertTrue(backup.contains("rich"))
        assertTrue(backup.contains("restore"))

        val companions = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE).lowercase()
        assertTrue(companions.contains("companion"))
        assertTrue(companions.contains("service"))
        assertTrue(companions.contains("logging"))
        assertTrue(companions.contains("session bar"))

        val manpages = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_MANPAGES).lowercase()
        assertTrue(manpages.contains("pkg install mandoc"))
        assertTrue(manpages.contains("apropos"))
        assertTrue(manpages.contains("timeout"))

        val copyMatches = HelpSearch.search("Copy diagnostics", HelpCatalog.topics, emptyList()).guides
        assertTrue(copyMatches.map { it.topic.id }.containsAll(listOf(
            HelpTopicId.TROUBLESHOOTING_STARTUP,
            HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY,
            HelpTopicId.TROUBLESHOOTING_BACKUP,
            HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE,
            HelpTopicId.TROUBLESHOOTING_MANPAGES,
        )))
        assertTrue(HelpSearch.search("Open keyboard settings", HelpCatalog.topics, emptyList()).guides
            .any { it.topic.id == HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY })
        assertTrue(HelpSearch.search("pkg install mandoc", HelpCatalog.topics, emptyList()).guides
            .any { it.topic.id == HelpTopicId.TROUBLESHOOTING_MANPAGES })
    }

    @Test
    fun `troubleshooting guides use visible Appearance tab names`() {
        val input = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY).lowercase()
        assertTrue(input.contains("appearance → controls"))
        assertTrue(input.contains("app theme"))
        assertTrue(input.contains("terminal padding"))
        assertFalse(input.contains("bar & keys"))
        assertFalse(input.contains("interface settings"))

        val companions = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE).lowercase()
        assertTrue(companions.contains("appearance → controls"))
        assertFalse(companions.contains("bar & keys"))
    }

    @Test
    fun `commands and paths cited in guide prose have copyable code blocks`() {
        fun codeText(id: HelpTopicId): String = requireNotNull(HelpCatalog.find(id))
            .blocks
            .filterIsInstance<HelpBlock.Code>()
            .joinToString("\n") { it.text }

        assertTrue(codeText(HelpTopicId.GETTING_STARTED).contains("pkg update"))
        assertTrue(codeText(HelpTopicId.TROUBLESHOOTING_STARTUP).contains("pkg install"))
        assertTrue(codeText(HelpTopicId.TROUBLESHOOTING_STARTUP).contains("~/storage"))
        assertTrue(codeText(HelpTopicId.KEYBOARD).contains("~/.termux/termux.properties"))
        assertTrue(codeText(HelpTopicId.APPEARANCE).contains("~/.termux/colors"))
        assertTrue(codeText(HelpTopicId.BACKUP_RESTORE).contains("~/.config/termux-sync/config.json"))
        assertTrue(
            codeText(HelpTopicId.TROUBLESHOOTING_BACKUP)
                .contains("~/.config/termux-sync/config.json"),
        )
        assertTrue(codeText(HelpTopicId.TROUBLESHOOTING_MANPAGES).contains("pkg install mandoc"))
        assertTrue(codeText(HelpTopicId.TROUBLESHOOTING_MANPAGES).contains("\$PREFIX/share/man"))
    }

    @Test
    fun `content does not promise accounts or sign-in`() {
        for (topic in HelpCatalog.topics) {
            val text = HelpCatalog.textFor(topic.id).lowercase()
            assertFalse("${topic.id} mentions account", text.contains("account"))
            assertFalse("${topic.id} mentions sign-in", text.contains("sign in") || text.contains("sign-in"))
        }
    }

    @Test
    fun `dense guides use headings and wiki links share one canonical url`() {
        val appearance = requireNotNull(HelpCatalog.find(HelpTopicId.APPEARANCE))
        val keyboard = requireNotNull(HelpCatalog.find(HelpTopicId.KEYBOARD))
        assertTrue(appearance.blocks.count { it is HelpBlock.Heading } >= 5)
        assertTrue(keyboard.blocks.count { it is HelpBlock.Heading } >= 4)

        val wikiLinks = HelpCatalog.topics
            .flatMap { it.blocks }
            .filterIsInstance<HelpBlock.ExternalLink>()
            .filter { it.url.contains("wiki.termux") }
        assertTrue(wikiLinks.isNotEmpty())
        assertEquals(setOf(HelpDefaults.wikiUrl), wikiLinks.map { it.url }.toSet())
    }

    @Test
    fun `companion metadata uses Termux companion package names`() {
        val byId = HelpCompanions.apps.associateBy { it.id }
        assertEquals(HelpCompanion.entries.toSet(), byId.keys)
        assertEquals("com.termux.api", byId.getValue(HelpCompanion.API).packageName)
        assertEquals("com.termux.x11", byId.getValue(HelpCompanion.X11).packageName)
        assertEquals("com.termux.widget", byId.getValue(HelpCompanion.WIDGET).packageName)
        assertEquals("com.termux.boot", byId.getValue(HelpCompanion.BOOT).packageName)
        assertEquals("com.termux.styling", byId.getValue(HelpCompanion.STYLING).packageName)
        assertEquals("com.termux.window", byId.getValue(HelpCompanion.FLOAT).packageName)
        assertEquals("com.termux.tasker", byId.getValue(HelpCompanion.TASKER).packageName)
        for (app in HelpCompanions.apps) {
            assertNotNull(app.label.takeIf { it.isNotBlank() })
        }
    }
}
