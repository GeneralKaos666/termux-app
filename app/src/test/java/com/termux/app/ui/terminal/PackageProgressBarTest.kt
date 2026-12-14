package com.termux.app.ui.terminal

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import com.termux.app.domain.pkg.PackagePhase
import com.termux.app.domain.pkg.PackageProgress
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34])
class PackageProgressBarTest {

    @get:Rule
    val compose = createComposeRule()

    private fun render(progress: PackageProgress?) {
        val state = PackageProgressState()
        state.provider { progress }
        state.refresh()
        compose.setContent { TermuxShellTheme { PackageProgressBar(state) } }
    }

    @Test
    fun `the bar renders nothing while hidden`() {
        render(null)

        compose.onAllNodesWithTag("pkg_progress").assertCountEquals(0)
    }

    @Test
    fun `the bar shows phase package count and percent`() {
        render(PackageProgress(PackagePhase.CONFIGURE, "nodejs", 62, 7, 16))

        compose.onNodeWithText("Configuring · nodejs · 7/16 · 62%").assertExists()
    }

    @Test
    fun `an unknown percent and total render without them`() {
        render(PackageProgress(PackagePhase.DOWNLOAD, "ncdu", null, 1, null))

        compose.onNodeWithText("Downloading · ncdu").assertExists()
    }

    @Test
    fun `unpack shows no package count because dpkg counts nothing there`() {
        render(PackageProgress(PackagePhase.UNPACK, "tree-sitter-parsers", null, 0, 33))

        compose.onNodeWithText("Unpacking · tree-sitter-parsers").assertExists()
    }

    @Test
    fun `the strip appears from new output without any session change`() {
        var current: PackageProgress? = null
        val state = PackageProgressState()
        state.provider { current }
        state.refresh()
        compose.setContent { TermuxShellTheme { PackageProgressBar(state) } }
        compose.onAllNodesWithTag("pkg_progress").assertCountEquals(0)

        // A run starts in the session the user is already watching: nothing calls refresh(), only
        // the strip's own ticker can notice it.
        current = PackageProgress(PackagePhase.DOWNLOAD, "ncdu", null, 1, null)
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        compose.onAllNodesWithTag("pkg_progress").assertCountEquals(1)
    }
}
