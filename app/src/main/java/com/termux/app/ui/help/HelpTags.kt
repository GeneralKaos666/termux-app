package com.termux.app.ui.help

import com.termux.app.domain.help.HelpCompanion
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageKey

/** Semantic tags shared by the Help screens and their tests. */
internal object HelpTags {
    const val HOME = "help_home"
    const val HOME_CONTENT = "help_home_content"
    const val HOME_SEARCH = "help_home_search"
    const val HOME_SEARCH_CLEAR = "help_home_search_clear"
    const val HOME_OVERFLOW = "help_home_overflow"
    const val HOME_OVERFLOW_WIKI = "help_home_overflow_wiki"
    const val HOME_MANPAGES_ENTRY = "help_home_manpages_entry"
    const val HOME_MANPAGES_COUNT = "help_home_manpages_count"
    const val HOME_MANPAGES_LOADING = "help_home_manpages_loading"
    const val HOME_MANPAGES_RETRY = "help_home_manpages_retry"
    const val HOME_MANPAGES_SCAN_FAILED = "help_home_manpages_scan_failed"
    const val HOME_MANPAGES_MORE = "help_home_manpages_more"
    const val HOME_GUIDES_GROUP = "help_home_guides_group"
    const val HOME_MANPAGES_GROUP = "help_home_manpages_group"
    const val HOME_BLANK_GUIDES_GROUP = "help_home_blank_guides_group"
    const val HOME_BLANK_TROUBLESHOOTING_GROUP = "help_home_blank_troubleshooting_group"
    const val HOME_BLANK_MANPAGES_GROUP = "help_home_blank_manpages_group"
    const val HOME_NO_RESULTS = "help_home_no_results"
    const val HOME_NO_RESULTS_CLEAR = "help_home_no_results_clear"
    const val HOME_BACK = "help_home_back"

    const val TOPIC = "help_topic"
    const val TOPIC_CONTENT = "help_topic_content"
    const val TOPIC_BACK = "help_topic_back"
    const val TOPIC_BROWSE_ALL = "help_topic_browse_all"
    const val ACTIONS_GROUP = "help_topic_actions_group"

    const val MANPAGES = "help_manpages"
    const val MANPAGES_CONTENT = "help_manpages_content"
    const val MANPAGES_BACK = "help_manpages_back"
    const val MANPAGES_COUNT = "help_manpages_count"
    const val MANPAGES_SEARCH = "help_manpages_search"
    const val MANPAGES_SEARCH_CLEAR = "help_manpages_search_clear"
    const val MANPAGES_SECTION_PICKER = "help_manpages_section_picker"
    const val MANPAGES_SECTION_ALL = "help_manpages_section_all"
    const val MANPAGES_EMPTY = "help_manpages_empty"
    const val MANPAGES_LOADING = "help_manpages_loading"
    const val MANPAGES_SCAN_FAILED = "help_manpages_scan_failed"
    const val MANPAGES_RETRY = "help_manpages_retry"
    const val MANPAGES_SERVICE_UNAVAILABLE = "help_manpages_service_unavailable"
    const val MANPAGES_SERVICE_CONNECTING = "help_manpages_service_connecting"
    const val MANPAGES_SERVICE_CONNECT_FAILED = "help_manpages_service_connect_failed"
    const val MANPAGES_RECONNECT = "help_manpages_reconnect"
    const val MANPAGES_NO_MATCH = "help_manpages_no_match"
    const val MANPAGES_NO_MATCH_CLEAR = "help_manpages_no_match_clear"

    const val READER = "help_reader"
    const val READER_CONTENT = "help_reader_content"
    const val READER_BACK = "help_reader_back"
    const val READER_BACK_ACTION = "help_reader_back_action"
    const val READER_RETRY = "help_reader_retry"
    const val READER_COPY_INSTALL = "help_reader_copy_install"
    const val READER_COPIED = "help_reader_copied"
    const val READER_COPY_FAILED = "help_reader_copy_failed"
    const val READER_LINK_BLOCKED = "help_reader_link_blocked"
    const val READER_LINK_BLOCKED_DISMISS = "help_reader_link_blocked_dismiss"
    const val READER_ERROR_TITLE = "help_reader_error_title"

    fun guideCard(id: HelpTopicId): String = "help_guide_card_${id.wire}"

    fun guideResult(id: HelpTopicId): String = "help_guide_result_${id.wire}"

    fun manPageResult(key: ManPageKey): String = "help_manpage_result_${key.name}_${key.section}"

    fun block(index: Int): String = "help_topic_block_$index"

    fun codeCopy(index: Int): String = "help_topic_block_copy_$index"

    fun action(index: Int): String = "help_topic_action_$index"

    fun codeCopied(index: Int): String = "help_topic_block_copied_$index"

    fun codeCopyFailed(index: Int): String = "help_topic_block_copy_failed_$index"

    fun related(id: HelpTopicId): String = "help_topic_related_${id.wire}"

    fun externalLink(index: Int): String = "help_topic_external_$index"

    fun companion(id: HelpCompanion): String = "help_topic_companion_${id.name.lowercase()}"

    fun sectionFilter(section: Int): String = "help_manpages_section_$section"

    fun manPage(key: ManPageKey): String = "help_manpage_${key.name}_${key.section}"
}

/** Tags used by the sandboxed manpage reader control. */
internal object HelpReaderTags {
    const val READER_WEBVIEW = "help_reader_webview"
    const val READER_LOADING = "help_reader_loading"
    const val READER_ERROR = "help_reader_error"
}
