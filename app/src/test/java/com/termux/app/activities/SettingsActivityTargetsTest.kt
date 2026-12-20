package com.termux.app.activities

import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.appearance.AppearanceTab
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
    fun `status indicator leaf key routes to status indicator tab`() {
        assertEquals(AppearanceTab.STATUS_INDICATOR, appearanceTabFor("leaf.appearance.status_indicator"))

        val context = RuntimeEnvironment.getApplication()
        val intent = appearanceIntent(context, "leaf.appearance.status_indicator")
        assertEquals(AppearanceActivity::class.java.name, intent.component?.className)
        assertEquals(
            AppearanceTab.STATUS_INDICATOR.name,
            intent.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB),
        )
        assertEquals(
            "leaf.appearance.status_indicator",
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
    fun `studio destinations route to appearance bar and keys tab`() {
        val context = RuntimeEnvironment.getApplication()
        val session = appearanceStudioIntent(context, StudioTab.SESSION_BAR)
        assertEquals(AppearanceActivity::class.java.name, session.component?.className)
        assertEquals(
            AppearanceTab.BAR_KEYS.name,
            session.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB),
        )
        assertEquals(
            StudioTab.SESSION_BAR.name,
            session.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB),
        )

        val extraKeys = appearanceStudioIntent(context, StudioTab.EXTRA_KEYS)
        assertEquals(AppearanceActivity::class.java.name, extraKeys.component?.className)
        assertEquals(
            AppearanceTab.BAR_KEYS.name,
            extraKeys.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB),
        )
        assertEquals(
            StudioTab.EXTRA_KEYS.name,
            extraKeys.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB),
        )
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
