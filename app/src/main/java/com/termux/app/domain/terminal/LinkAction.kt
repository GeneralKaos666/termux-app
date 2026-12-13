package com.termux.app.domain.terminal

/** What a tapped link can do. */
enum class LinkAction {
    OPEN,
    COPY,
    SHARE,
}

/**
 * The actions offered for [url], in the order the sheet lists them.
 *
 * Only schemes with a defined external handler may be opened: terminal output is untrusted, so a
 * `file:`, `content:` or app-specific URI would otherwise reach `ACTION_VIEW` after one tap.
 * Everything else is copy-only. Sharing applies to web links; a share intent for `mailto:`/`ssh:`
 * is not useful to the receiving app. A blank URL gets no actions at all.
 */
fun availableLinkActions(url: String): List<LinkAction> {
    if (url.isBlank()) return emptyList()
    val scheme = url.substringBefore(':', "").lowercase()
    val openable = scheme == "http" || scheme == "https" || scheme == "mailto" || scheme == "tel"
    val actions = mutableListOf<LinkAction>()
    if (openable) actions += LinkAction.OPEN
    actions += LinkAction.COPY
    if (scheme == "http" || scheme == "https") actions += LinkAction.SHARE
    return actions
}

/** Whether [url] may be handed to an external app; the same allowlist the action sheet uses. */
fun canOpenLink(url: String): Boolean = availableLinkActions(url).contains(LinkAction.OPEN)
