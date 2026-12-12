package com.termux.app.ui.sessions

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.sessions.SessionItem
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

// A phone-width viewport: two fixed-width tabs must both fit on screen to be measured.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionTabTest {

    @get:Rule
    val compose = createComposeRule()

    private fun tab(title: String, subtitle: String? = null, active: Boolean = false) = SessionItem(
        id = title.hashCode(),
        title = title,
        running = true,
        exitCode = 0,
        active = active,
        subtitle = subtitle,
    )

    private fun setContent(vararg items: SessionItem) {
        compose.setContent {
            Row {
                items.forEachIndexed { index, item ->
                    SessionTab(
                        item = item,
                        unseen = false,
                        fromIndex = index,
                        sessionCount = items.size,
                        onSelect = {},
                        onRename = {},
                        onClose = {},
                        onMove = { _, _ -> },
                        onTabBoundsChanged = { _, _ -> },
                        snapshotTabBounds = { emptyList() },
                        animationsEnabled = false,
                        onDragStateChanged = {},
                    )
                }
            }
        }
    }

    @Test
    fun `a live title does not resize the tab`() {
        setContent(
            tab("bash", active = true),
            tab("a terminal title far too long for a single tab, as an agent session produces"),
        )

        compose.onNodeWithContentDescription("bash")
            .assertWidthIsEqualTo(sessionTabWidth(SessionBarDensity.REGULAR, fontScale = 1f))
        compose.onNodeWithContentDescription(
            "a terminal title far too long for a single tab, as an agent session produces",
        ).assertWidthIsEqualTo(sessionTabWidth(SessionBarDensity.REGULAR, fontScale = 1f))
    }

    @Test
    fun `a subtitle appearing does not resize the tab`() {
        setContent(
            tab("bash", subtitle = "~/repos/termux-app", active = true),
            tab("sh"),
        )

        compose.onNodeWithContentDescription("bash")
            .assertWidthIsEqualTo(sessionTabWidth(SessionBarDensity.REGULAR, fontScale = 1f))
        compose.onNodeWithContentDescription("sh")
            .assertWidthIsEqualTo(sessionTabWidth(SessionBarDensity.REGULAR, fontScale = 1f))
    }

    @Test
    fun `tab width grows with the font scale without following the title`() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 2f),
            ) {
                Row {
                    SessionTab(
                        item = tab("bash", active = true),
                        unseen = false,
                        fromIndex = 0,
                        sessionCount = 1,
                        onSelect = {},
                        onRename = {},
                        onClose = {},
                        onMove = { _, _ -> },
                        onTabBoundsChanged = { _, _ -> },
                        snapshotTabBounds = { emptyList() },
                        animationsEnabled = false,
                        onDragStateChanged = {},
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("bash")
            .assertWidthIsEqualTo(sessionTabWidth(SessionBarDensity.REGULAR, fontScale = 2f))
    }
}
