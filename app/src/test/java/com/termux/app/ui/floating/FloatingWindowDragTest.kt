package com.termux.app.ui.floating

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FloatingWindowDragTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `cancelled drag and resize persist their geometry`() {
        var dragEnds = 0
        var resizeEnds = 0
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            TermuxShellTheme {
                Box(Modifier.size(360.dp, 640.dp)) {
                    FloatingWindow(
                        terminalView = View(context),
                        onDrag = {},
                        onDragEnd = { dragEnds++ },
                        onResize = {},
                        onResizeEnd = { resizeEnds++ },
                        onCollapse = {},
                        onClose = {},
                        onToggleKeyboard = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Move floating window").performTouchInput {
            down(center)
            moveBy(Offset(20f, 0f))
            cancel()
        }
        compose.waitForIdle()
        assertEquals("cancelled drag must still persist geometry", 1, dragEnds)

        compose.onNodeWithContentDescription("Resize").performTouchInput {
            down(center)
            moveBy(Offset(-20f, -20f))
            cancel()
        }
        compose.waitForIdle()
        assertEquals("cancelled resize must still persist geometry", 1, resizeEnds)
    }
}
