package com.termux.app.domain.customization.component

import com.termux.app.domain.sessions.SessionStatus

/** Resolved status icon: the bundled glyph to draw and its opaque colour. */
data class ResolvedSessionStatusIcon(
    val glyph: SessionStatusGlyph,
    val color: Int,
)

/** Semantic default glyph for each status, used when the user leaves the glyph unset. */
fun defaultSessionStatusGlyph(status: SessionStatus): SessionStatusGlyph = when (status) {
    SessionStatus.IDLE -> SessionStatusGlyph.RING
    SessionStatus.BUSY -> SessionStatusGlyph.DOT
    SessionStatus.UNSEEN -> SessionStatusGlyph.RING_DOT
    SessionStatus.EXITED_SUCCESS -> SessionStatusGlyph.CHECK
    SessionStatus.EXITED_ERROR -> SessionStatusGlyph.CROSS
}

/** The user's override for [status]. */
fun SessionStatusCustomization.appearanceFor(status: SessionStatus): SessionStatusAppearance = when (status) {
    SessionStatus.IDLE -> idle
    SessionStatus.BUSY -> busy
    SessionStatus.UNSEEN -> unseen
    SessionStatus.EXITED_SUCCESS -> exited
    SessionStatus.EXITED_ERROR -> error
}

/** Resolves [status]'s glyph and colour against the customization and theme fallback colour. */
fun resolveSessionStatusIcon(
    status: SessionStatus,
    customization: SessionStatusCustomization,
    defaultColor: Int,
): ResolvedSessionStatusIcon {
    val appearance = customization.appearanceFor(status)
    return ResolvedSessionStatusIcon(
        glyph = appearance.glyph ?: defaultSessionStatusGlyph(status),
        color = (appearance.color ?: defaultColor) or 0xFF000000.toInt(),
    )
}
