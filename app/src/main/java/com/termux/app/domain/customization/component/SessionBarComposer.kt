package com.termux.app.domain.customization.component

import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.paletteBarEnabled

/** Enabled session-bar controls split by slot, ready to render. */
data class SessionBarPlan(
    val leading: List<SessionBarControl>,
    val trailing: List<SessionBarControl>,
)

private const val BUILTIN_COLLAPSE_ID = "builtin.collapse"
private const val BUILTIN_NEW_SESSION_ID = "builtin.new-session"
private const val BUILTIN_FLOAT_ID = "builtin.float"
private const val BUILTIN_PALETTE_ID = "builtin.palette"

private fun legacyControls(layout: LayoutSettings): List<SessionBarControl> = buildList {
    add(SessionBarControl(BUILTIN_COLLAPSE_ID, SessionBarAction.Collapse, SessionBarSlot.LEADING))
    add(SessionBarControl(BUILTIN_NEW_SESSION_ID, SessionBarAction.NewSession, SessionBarSlot.TRAILING))
    layout.visibleSessionActions.forEach { action ->
        val (id, barAction) = when (action) {
            SessionAction.FLOAT -> BUILTIN_FLOAT_ID to SessionBarAction.NewFloat
            SessionAction.PALETTE -> BUILTIN_PALETTE_ID to SessionBarAction.OpenPalette
        }
        add(SessionBarControl(id, barAction, SessionBarSlot.TRAILING))
    }
}

/**
 * Builds the enabled leading/trailing session-bar controls. A null control list seeds the legacy
 * layout from [LayoutSettings.visibleSessionActions]; explicit controls preserve their order,
 * apply the sanitizer's enable caps, and hide palette controls when the bar cannot open the palette.
 */
fun composeSessionBarControls(
    customization: SessionBarCustomization,
    layout: LayoutSettings,
): SessionBarPlan {
    val source = customization.controls ?: legacyControls(layout)
    val clean = SessionBarCustomization(
        style = customization.style,
        controls = source,
    ).sanitized()
    val paletteEnabled = paletteBarEnabled(layout.paletteTrigger)
    val visible = clean.controls.orEmpty().filter { control ->
        control.enabled && (paletteEnabled || control.action != SessionBarAction.OpenPalette)
    }
    return SessionBarPlan(
        leading = visible.filter { it.slot == SessionBarSlot.LEADING },
        trailing = visible.filter { it.slot == SessionBarSlot.TRAILING },
    )
}
