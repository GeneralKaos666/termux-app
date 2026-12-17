package com.termux.app.terminal

import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.snippets.Snippet

/** Result of trying to write a session-bar action to the active session. */
internal sealed interface SessionBarDispatchResult {
    data object Written : SessionBarDispatchResult
    data object MissingSnippet : SessionBarDispatchResult
    data object NoRunningSession : SessionBarDispatchResult
    data object NotCustomAction : SessionBarDispatchResult
}

/**
 * Writes a custom session-bar action to the active session.
 *
 * Built-in actions are dispatched through their existing shell callbacks and return
 * [SessionBarDispatchResult.NotCustomAction]. A snippet reference that no longer exists returns
 * [SessionBarDispatchResult.MissingSnippet] without writing, and every custom write requires a
 * running session so input is never sent to an exited one.
 */
internal fun dispatchSessionBarWrite(
    action: SessionBarAction,
    snippets: List<Snippet>,
    hasRunningSession: Boolean,
    write: (String) -> Unit,
): SessionBarDispatchResult {
    val (text, submit) = when (action) {
        is SessionBarAction.SendText -> action.text to action.submit
        is SessionBarAction.RunCommand -> action.command to true
        is SessionBarAction.InsertSnippet -> {
            val snippet = snippets.firstOrNull { it.id == action.snippetId }
                ?: return SessionBarDispatchResult.MissingSnippet
            snippet.command to action.submit
        }
        SessionBarAction.Collapse,
        SessionBarAction.NewSession,
        SessionBarAction.NewFloat,
        SessionBarAction.OpenPalette,
        -> return SessionBarDispatchResult.NotCustomAction
    }
    if (!hasRunningSession) return SessionBarDispatchResult.NoRunningSession
    write(text + if (submit) "\r" else "")
    return SessionBarDispatchResult.Written
}
