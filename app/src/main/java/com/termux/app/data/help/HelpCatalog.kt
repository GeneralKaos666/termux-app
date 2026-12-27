package com.termux.app.data.help

import com.termux.app.data.help.content.advancedNotificationsGuide
import com.termux.app.data.help.content.appearanceGuide
import com.termux.app.data.help.content.backupRestoreGuide
import com.termux.app.data.help.content.companionAppsGuide
import com.termux.app.data.help.content.gettingStartedGuide
import com.termux.app.data.help.content.keyboardGuide
import com.termux.app.data.help.content.sessionsAndFloatGuide
import com.termux.app.data.help.content.snippetsPaletteGuide
import com.termux.app.data.help.content.terminalControlsGuide
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

/** Built-in offline guide catalog in display order. */
object HelpCatalog {

    val topics: List<HelpTopic> = listOf(
        gettingStartedGuide,
        sessionsAndFloatGuide,
        keyboardGuide,
        terminalControlsGuide,
        appearanceGuide,
        snippetsPaletteGuide,
        backupRestoreGuide,
        advancedNotificationsGuide,
        companionAppsGuide,
    )

    fun find(id: HelpTopicId): HelpTopic? = topics.firstOrNull { it.id == id }
}
