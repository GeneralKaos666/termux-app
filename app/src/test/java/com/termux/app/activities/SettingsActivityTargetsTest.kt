package com.termux.app.activities

import com.termux.app.ui.appearance.AppearanceTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure decisions the settings activity makes for Appearance and Donate. */
class SettingsActivityTargetsTest {

    @Test
    fun `appearance leaf keys pick their tab`() {
        assertEquals(AppearanceTab.CHROME, appearanceTabFor("leaf.chrome.mode"))
        assertEquals(AppearanceTab.LAYOUT, appearanceTabFor("leaf.layout.margins"))
        assertEquals(AppearanceTab.TERMINAL, appearanceTabFor("leaf.display.font_size"))
    }

    @Test
    fun `donate stays hidden without a signing digest`() {
        assertFalse(shouldShowDonate(null))
    }

    @Test
    fun `donate stays hidden for the Play Store signing certificate`() {
        assertFalse(
            shouldShowDonate(
                com.termux.shared.termux.TermuxConstants
                    .APK_RELEASE_GOOGLE_PLAYSTORE_SIGNING_CERTIFICATE_SHA256_DIGEST,
            ),
        )
    }

    @Test
    fun `donate is shown for a non-Play signing certificate`() {
        assertTrue(
            shouldShowDonate(
                com.termux.shared.termux.TermuxConstants
                    .APK_RELEASE_FDROID_SIGNING_CERTIFICATE_SHA256_DIGEST,
            ),
        )
    }
}
