package com.termux.app.ui.appearance

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackgroundGalleryRowTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `gallery tile is an obvious button with hint and separate remove action`() {
        val file = File(temp.root, "bg.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        var selected: File? = null
        var removed: File? = null
        compose.setContent {
            BackgroundGalleryRow(
                entries = listOf(file),
                onSelect = { selected = it },
                onRemove = { removed = it },
            )
        }

        compose.onNodeWithText("Tap a picture to use it").assertExists()
        val tile = compose.onNodeWithContentDescription("Use picture bg.jpg")
        tile.assertExists().assertHasClickAction()
        assertTrue(tile.getUnclippedBoundsInRoot().height >= 48.dp)
        tile.performClick()
        assertTrue(selected == file)
        val remove = compose.onNodeWithContentDescription("Remove bg.jpg from gallery")
        remove.assertExists()
        assertTrue(remove.getUnclippedBoundsInRoot().height >= 48.dp)
        remove.performClick()
        assertTrue(removed == file)
    }

    @Test
    fun `each recent picture names itself in its remove action`() {
        val first = File(temp.root, "one.jpg").apply { writeBytes(byteArrayOf(1)) }
        val second = File(temp.root, "two.jpg").apply { writeBytes(byteArrayOf(2)) }
        compose.setContent {
            BackgroundGalleryRow(
                entries = listOf(first, second),
                onSelect = {},
                onRemove = {},
            )
        }

        compose.onNodeWithContentDescription("Remove one.jpg from gallery").assertExists()
        compose.onNodeWithContentDescription("Remove two.jpg from gallery").assertExists()
    }
}
