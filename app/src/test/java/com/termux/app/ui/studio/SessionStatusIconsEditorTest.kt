package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.domain.customization.component.SessionStatusCustomization
import com.termux.app.domain.customization.component.SessionStatusGlyph
import com.termux.app.domain.sessions.SessionStatus
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp", fontScale = 1.3f)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionStatusIconsEditorTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `status glyph chips preview every shape and expose selection at 360dp`() {
        var status by mutableStateOf(SessionStatusCustomization())
        compose.setContent {
            TermuxShellTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    SessionStatusIconsEditor(
                        status = status,
                        onStatusChange = { status = it },
                        onPickColor = { _, _ -> },
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.statusRow(SessionStatus.BUSY))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(
            StudioEditorTags.statusGlyphPreview(SessionStatus.BUSY, null),
            useUnmergedTree = true,
        ).assertExists()
        SessionStatusGlyph.entries.forEach { glyph ->
            compose.onNodeWithTag(
                StudioEditorTags.statusGlyphPreview(SessionStatus.BUSY, glyph),
                useUnmergedTree = true,
            ).assertExists()
        }

        compose.onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, SessionStatusGlyph.CHECK))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(SessionStatusGlyph.CHECK, status.busy.glyph)
        compose.onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, SessionStatusGlyph.CHECK))
            .assertIsSelected()

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        SessionStatusGlyph.entries.forEach { glyph ->
            val bounds = compose
                .onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, glyph))
                .getUnclippedBoundsInRoot()
            assertTrue(
                "$glyph chip overflows the 360dp viewport: $bounds / $root",
                bounds.left >= root.left && bounds.right <= root.right,
            )
        }
    }

    @Test
    fun `status glyph picker cell borders use outline not outlineVariant and stay distinct when selected`() {
        listOf(lightColorScheme(), darkColorScheme()).forEach { scheme ->
            val unselected = pickerCellBorderColor(selected = false, scheme)
            assertEquals(scheme.outline, unselected)
            assertNotEquals(scheme.outlineVariant, unselected)
            val selected = pickerCellBorderColor(selected = true, scheme)
            assertEquals(scheme.primary, selected)
            assertNotEquals(unselected, selected)
        }
    }

    @Test
    fun `status glyph picker shows the selected glyph label and updates when selection changes`() {
        var status by mutableStateOf(SessionStatusCustomization())
        compose.setContent {
            TermuxShellTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    SessionStatusIconsEditor(
                        status = status,
                        onStatusChange = { status = it },
                        onPickColor = { _, _ -> },
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(StudioEditorTags.statusRow(SessionStatus.BUSY))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Working: Default glyph", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        compose.onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, SessionStatusGlyph.CHECK))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Working: Check", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Working: Default glyph", useUnmergedTree = true).assertDoesNotExist()

        compose.onNodeWithTag(StudioEditorTags.statusGlyph(SessionStatus.BUSY, SessionStatusGlyph.BELL))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Working: Bell", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Working: Check", useUnmergedTree = true).assertDoesNotExist()
    }
}
