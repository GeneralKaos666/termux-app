package com.termux.app.activities

import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.appearance.AppearanceTab
import com.termux.app.ui.studio.StudioActivity
import com.termux.app.ui.studio.StudioTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** Pure decisions the settings activity makes for Appearance, Studio and Donate. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SettingsActivityTargetsTest {

    @Test
    fun `appearance leaf keys pick their tab`() {
        assertEquals(AppearanceTab.INTERFACE, appearanceTabFor("leaf.chrome.mode"))
        assertEquals(AppearanceTab.TERMINAL, appearanceTabFor("leaf.layout.margins"))
        assertEquals(AppearanceTab.TERMINAL, appearanceTabFor("leaf.display.font_size"))
        assertEquals(AppearanceTab.TERMINAL, appearanceTabFor("leaf.display.links"))
        assertEquals(AppearanceTab.LAYOUT, appearanceTabFor("leaf.layout.palette_trigger"))
    }

    @Test
    fun `appearance leaf intent carries tab and target key`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = appearanceIntent(context, "leaf.layout.margins")

        assertEquals(AppearanceActivity::class.java.name, intent.component?.className)
        assertEquals(
            AppearanceTab.TERMINAL.name,
            intent.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB),
        )
        assertEquals(
            "leaf.layout.margins",
            intent.getStringExtra(AppearanceActivity.EXTRA_TARGET_KEY),
        )
    }

    @Test
    fun `studio destinations map to studio tabs`() {
        assertEquals(StudioTab.SESSION_BAR, studioTabFor(SettingsDestination.STUDIO_SESSION_BAR))
        assertEquals(StudioTab.EXTRA_KEYS, studioTabFor(SettingsDestination.STUDIO_EXTRA_KEYS))
        assertNull(studioTabFor(SettingsDestination.APPEARANCE))
    }

    @Test
    fun `studio launch intent carries the tab extra`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = StudioActivity.intent(context, StudioTab.EXTRA_KEYS)
        assertEquals(StudioActivity::class.java.name, intent.component?.className)
        assertEquals(StudioTab.EXTRA_KEYS.name, intent.getStringExtra(StudioActivity.EXTRA_TAB))

        val sessionIntent = StudioActivity.intent(context, StudioTab.SESSION_BAR)
        assertEquals(StudioTab.SESSION_BAR.name, sessionIntent.getStringExtra(StudioActivity.EXTRA_TAB))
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
