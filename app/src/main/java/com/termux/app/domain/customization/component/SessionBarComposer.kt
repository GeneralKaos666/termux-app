package com.termux.app.domain.customization.component

import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.paletteBarEnabled

/** Enabled session-bar controls split by slot, ready to render. */
data class SessionBarPlan(
    val leading: List<SessionBarControl>,
    val trailing: List<SessionBarControl>,
)

/**
 * The legacy layout-derived controls: collapse leading, new session trailing, then each visible
 * layout action in order. Both the runtime composer and the studio editor use this seed.
 */
fun legacySessionBarControls(layout: LayoutSettings): List<SessionBarControl> = buildList {
    add(SessionBarControl(SessionBarBuiltInIds.COLLAPSE, SessionBarAction.Collapse, SessionBarSlot.LEADING))
    add(SessionBarControl(SessionBarBuiltInIds.NEW_SESSION, SessionBarAction.NewSession, SessionBarSlot.TRAILING))
    layout.visibleSessionActions.forEach { action ->
        val (id, barAction) = when (action) {
            SessionAction.FLOAT -> SessionBarBuiltInIds.NEW_FLOAT to SessionBarAction.NewFloat
            SessionAction.PALETTE -> SessionBarBuiltInIds.OPEN_PALETTE to SessionBarAction.OpenPalette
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
    val source = customization.controls ?: legacySessionBarControls(layout)
    val cleanControls = source.sanitizedControls()
    val paletteEnabled = paletteBarEnabled(layout.paletteTrigger)
    val visible = cleanControls.filter { control ->
        control.enabled && (paletteEnabled || control.action != SessionBarAction.OpenPalette)
    }
    return SessionBarPlan(
        leading = visible.filter { it.slot == SessionBarSlot.LEADING },
        trailing = visible.filter { it.slot == SessionBarSlot.TRAILING },
    )
}
