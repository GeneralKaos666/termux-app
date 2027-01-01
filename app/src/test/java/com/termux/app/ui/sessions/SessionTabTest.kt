package com.termux.app.ui.sessions

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

// A phone-width viewport: tabs in these tests must fit on screen to be measured.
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

    private fun setContent(
        vararg items: SessionItem,
        density: SessionBarDensity = SessionBarDensity.REGULAR,
        shellAnimationsEnabled: Boolean = true,
    ) {
        compose.setContent {
            CompositionLocalProvider(
                LocalShellAnimationsEnabled provides shellAnimationsEnabled,
            ) {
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
                            density = density,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `session bar text marquees while shell animations are enabled`() {
        assertEquals(SessionTabTextMotion.Marquee, sessionTabTextMotion(true))
    }

    @Test
    fun `session bar text is static while shell animations are disabled`() {
        assertEquals(SessionTabTextMotion.Static, sessionTabTextMotion(false))
    }

    @Test
    fun `a long title caps at 240dp in regular density`() {
        val title = "x".repeat(400)
        setContent(tab(title, active = true))

        compose.onNodeWithContentDescription(title).assertWidthIsEqualTo(240.dp)
    }

    @Test
    fun `a short title makes a narrower tab than a longer title`() {
        setContent(
            tab("sh"),
            tab("a moderately long session title"),
        )

        val short = compose.onNodeWithContentDescription("sh")
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        val long = compose.onNodeWithContentDescription("a moderately long session title")
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        assertTrue("expected long ($long) wider than short ($short)", long > short)
    }

    @Test
    fun `a subtitle does not widen the tab`() {
        val subtitle = "a very long subtitle that must not affect the tab width"
        setContent(
            tab("bash"),
            tab("bash", subtitle = subtitle),
        )

        val plain = compose.onAllNodesWithContentDescription("bash")[0]
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        val withSubtitle = compose.onAllNodesWithContentDescription("bash")[1]
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        assertEquals(plain, withSubtitle)
    }

    @Test
    fun `a long title caps at 200dp in compact density`() {
        val title = "x".repeat(400)
        setContent(tab(title, active = true), density = SessionBarDensity.COMPACT)

        compose.onNodeWithContentDescription(title).assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun `compact density makes a short-title tab narrower than regular`() {
        compose.setContent {
            Row {
                listOf(SessionBarDensity.REGULAR, SessionBarDensity.COMPACT).forEach { density ->
                    SessionTab(
                        item = tab("bash", active = true),
                        unseen = false,
                        fromIndex = 0,
                        sessionCount = 2,
                        onSelect = {},
                        onRename = {},
                        onClose = {},
                        onMove = { _, _ -> },
                        onTabBoundsChanged = { _, _ -> },
                        snapshotTabBounds = { emptyList() },
                        animationsEnabled = false,
                        onDragStateChanged = {},
                        density = density,
                    )
                }
            }
        }

        val regular = compose.onAllNodesWithContentDescription("bash")[0]
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        val compact = compose.onAllNodesWithContentDescription("bash")[1]
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        assertEquals(8f, (regular - compact).value, 0.01f)
    }

    @Test
    fun `tab size token changes horizontal padding and capsule width`() {
        val item = tab("bash", active = true)
        var padding by mutableStateOf(4f)
        fun style(size: Float) = ResolvedPartStyle(
            fill = 0,
            content = 0,
            outline = 0,
            outlineWidthDp = 0,
            transparencyPercent = 0,
            cornerStyle = CornerStyle.ROUNDED,
            cornerRadiusDp = 0,
            size = size,
        )
        compose.setContent {
            Row {
                SessionTab(
                    item = item,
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
                    activeStyle = style(padding),
                )
            }
        }
        compose.waitForIdle()
        val narrow = compose.onNodeWithContentDescription("bash")
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        compose.runOnIdle { padding = 16f }
        compose.waitForIdle()
        val wide = compose.onNodeWithContentDescription("bash")
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        assertEquals(24f, (wide - narrow).value, 0.01f)
    }

    @Test
    fun `a title update resizes the tab`() {
        var title by mutableStateOf("sh")
        val item = tab("sh")
        compose.setContent {
            Row {
                SessionTab(
                    item = item.copy(title = title),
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

        val before = compose.onNodeWithContentDescription("sh")
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        compose.runOnIdle { title = "a much longer session title" }
        compose.waitForIdle()
        val after = compose.onNodeWithContentDescription("a much longer session title")
            .getUnclippedBoundsInRoot().let { it.right - it.left }
        assertTrue("expected tab to grow from $before to $after", after > before)
    }
}
