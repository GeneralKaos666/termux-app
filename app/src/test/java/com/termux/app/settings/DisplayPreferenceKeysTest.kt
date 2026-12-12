package com.termux.app.settings

import com.termux.app.data.ui.UiPreferenceKeys
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The Display controls moved to Compose; their stored keys are frozen because a backup or an
 * existing install must keep resolving them.
 */
class DisplayPreferenceKeysTest {

    @Test
    fun `the display keys keep their names`() {
        assertEquals("terminal_background", TERMUX_APP.KEY_TERMINAL_BACKGROUND)
        assertEquals("terminal_background_dim", TERMUX_APP.KEY_TERMINAL_BACKGROUND_DIM)
        assertEquals("terminal_background_blur", TERMUX_APP.KEY_TERMINAL_BACKGROUND_BLUR)
        assertEquals("terminal_background_opacity", TERMUX_APP.KEY_TERMINAL_BACKGROUND_OPACITY)
        assertEquals("terminal_background_image", TERMUX_APP.KEY_TERMINAL_BACKGROUND_IMAGE)
        assertEquals("terminal_margin_adjustment", TERMUX_APP.KEY_TERMINAL_MARGIN_ADJUSTMENT)
        assertEquals("interface_transparency", TERMUX_APP.KEY_INTERFACE_TRANSPARENCY)
    }

    @Test
    fun `the link action sheet key keeps its name`() {
        assertEquals("link_action_sheet", UiPreferenceKeys.LINK_ACTION_SHEET)
    }
}
