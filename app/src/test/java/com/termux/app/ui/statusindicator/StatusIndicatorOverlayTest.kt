package com.termux.app.ui.statusindicator

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.statusindicator.StatusIndicatorAnchor
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorPayload
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class StatusIndicatorOverlayTest {

    @get:Rule
    val compose = createComposeRule()

    private val samplePayload = StatusIndicatorPayload(
        index = 2,
        id = 7,
        count = 3,
        name = "bash",
        title = "Termux",
        cwd = "/home",
        event = StatusIndicatorEvent.SWITCH,
        timestampMs = 0L,
    )

    private fun eventPayload(name: String, event: StatusIndicatorEvent = StatusIndicatorEvent.SWITCH) = samplePayload.copy(
        name = name,
        event = event,
    )

    private fun setOverlay(
        state: StatusIndicatorState,
        settings: StatusIndicatorSettings = StatusIndicatorSettings(),
        animationsEnabled: Boolean = false,
        suppressed: () -> Boolean = { false },
        autoDismiss: Boolean = true,
        onUnderClick: (() -> Unit)? = null,
    ) {
        compose.setContent {
            TermuxShellTheme {
                Box(Modifier.size(320.dp, 240.dp)) {
                    if (onUnderClick != null) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag(TAG_UNDER)
                                .clickable(onClick = onUnderClick),
                        )
                    }
                    StatusIndicatorOverlay(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        settings = settings,
                        animationsEnabled = animationsEnabled,
                        suppressed = suppressed,
                        autoDismiss = autoDismiss,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun setOverlayWithSettings(
        state: StatusIndicatorState,
        initialSettings: StatusIndicatorSettings,
        autoDismiss: Boolean = false,
    ): MutableState<StatusIndicatorSettings> {
        val settings = mutableStateOf(initialSettings)
        compose.setContent {
            TermuxShellTheme {
                Box(Modifier.size(320.dp, 240.dp)) {
                    StatusIndicatorOverlay(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        settings = settings.value,
                        animationsEnabled = false,
                        autoDismiss = autoDismiss,
                    )
                }
            }
        }
        compose.waitForIdle()
        return settings
    }

    @Test
    fun `hidden without payload`() {
        setOverlay(state = StatusIndicatorState(), autoDismiss = false)

        compose.onNodeWithTag(StatusIndicatorTags.ROOT).assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `disabled settings hide the overlay`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = StatusIndicatorSettings(enabled = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(StatusIndicatorTags.ROOT).assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `enabling settings after opening disabled shows the existing payload`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = StatusIndicatorSettings(enabled = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()
        settings.value = StatusIndicatorSettings(enabled = true)
        compose.waitForIdle()

        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()
    }

    @Test
    fun `suppressed hides the overlay`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        val suppressed = mutableStateOf(false)
        setOverlay(
            state = state,
            autoDismiss = false,
            suppressed = { suppressed.value },
        )
        compose.onNodeWithTag(StatusIndicatorTags.ROOT).assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()

        suppressed.value = true
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.ROOT).assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()

        suppressed.value = false
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.ROOT).assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()
    }

    @Test
    fun `renders template text and optional icon and event glyph`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        setOverlay(state = state, autoDismiss = false)

        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertIsDisplayed()
        compose.onNodeWithText("[2] bash").assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.ICON).assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.EVENT_GLYPH).assertExists()
    }

    @Test
    fun `showIcon false hides the icon`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = StatusIndicatorSettings(showIcon = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(StatusIndicatorTags.ICON).assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.EVENT_GLYPH).assertExists()
    }

    @Test
    fun `showEventGlyph false hides the event glyph`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = StatusIndicatorSettings(showEventGlyph = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(StatusIndicatorTags.EVENT_GLYPH).assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.ICON).assertExists()
    }

    @Test
    fun `anchor changes card bounds relative to root`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = StatusIndicatorSettings(anchor = StatusIndicatorAnchor.TOP_END),
        )

        val root = compose.onNodeWithTag(StatusIndicatorTags.ROOT).fetchSemanticsNode().boundsInRoot
        val topEnd = compose.onNodeWithTag(StatusIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("top-end card should sit near the right edge: $topEnd in $root", root.right - topEnd.right in 0f..32f)
        assertTrue("top-end card should sit near the top edge: $topEnd in $root", topEnd.top - root.top in 0f..32f)

        settings.value = StatusIndicatorSettings(anchor = StatusIndicatorAnchor.BOTTOM_START)
        compose.waitForIdle()

        val bottomStart = compose.onNodeWithTag(StatusIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("bottom-start card should sit near the left edge: $bottomStart in $root", bottomStart.left - root.left in 0f..32f)
        assertTrue("bottom-start card should sit near the bottom edge: $bottomStart in $root", root.bottom - bottomStart.bottom in 0f..32f)
    }

    @Test
    fun `offsets move the card and clamp inside root`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = StatusIndicatorSettings(anchor = StatusIndicatorAnchor.TOP_START),
        )

        val root = compose.onNodeWithTag(StatusIndicatorTags.ROOT).fetchSemanticsNode().boundsInRoot
        val resting = compose.onNodeWithTag(StatusIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot

        settings.value = StatusIndicatorSettings(anchor = StatusIndicatorAnchor.TOP_START, offsetXdp = 40, offsetYdp = 20)
        compose.waitForIdle()
        val moved = compose.onNodeWithTag(StatusIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("positive offsets should move right: $resting -> $moved", moved.left > resting.left)
        assertTrue("positive offsets should move down: $resting -> $moved", moved.top > resting.top)

        settings.value = StatusIndicatorSettings(anchor = StatusIndicatorAnchor.TOP_START, offsetXdp = -64, offsetYdp = -64)
        compose.waitForIdle()
        val clamped = compose.onNodeWithTag(StatusIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("card escaped left edge: $clamped in $root", clamped.left >= root.left - 0.5f)
        assertTrue("card escaped top edge: $clamped in $root", clamped.top >= root.top - 0.5f)
        assertEquals(root.left, clamped.left, 0.5f)
        assertEquals(root.top, clamped.top, 0.5f)
    }

    @Test
    fun `chrome obstructions keep the card clear of bars`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        var anchor by mutableStateOf(StatusIndicatorAnchor.TOP_CENTER)
        var topObstruction by mutableIntStateOf(0)
        var bottomObstruction by mutableIntStateOf(0)
        compose.setContent {
            TermuxShellTheme {
                Box(Modifier.size(320.dp, 240.dp)) {
                    StatusIndicatorOverlay(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        settings = StatusIndicatorSettings(anchor = anchor),
                        animationsEnabled = false,
                        autoDismiss = false,
                        topObstructionPx = topObstruction,
                        bottomObstructionPx = bottomObstruction,
                    )
                }
            }
        }
        compose.waitForIdle()
        val root = compose.onNodeWithTag(StatusIndicatorTags.ROOT).fetchSemanticsNode().boundsInRoot
        val withTop = topObstruction
        topObstruction = with(compose.density) { 48.dp.roundToPx() }
        compose.waitForIdle()
        val topCard = compose.onNodeWithTag(StatusIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "top-anchored card must stay below the chrome: $topCard in $root",
            topCard.top - root.top >= with(compose.density) { 48.dp.toPx() } - 0.5f,
        )
        assertTrue(withTop == 0)

        anchor = StatusIndicatorAnchor.BOTTOM_CENTER
        topObstruction = 0
        bottomObstruction = with(compose.density) { 48.dp.roundToPx() }
        compose.waitForIdle()
        val bottomCard = compose.onNodeWithTag(StatusIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "bottom-anchored card must stay above the bars: $bottomCard in $root",
            root.bottom - bottomCard.bottom >= with(compose.density) { 48.dp.toPx() } - 0.5f,
        )
    }

    @Test
    fun `auto dismiss hides after duration`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = StatusIndicatorSettings(durationMs = 1000),
            animationsEnabled = false,
            autoDismiss = true,
        )
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(1100)
        compose.waitForIdle()

        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()
        assertEquals(samplePayload, state.payload)
    }

    @Test
    fun `new event restarts the dismiss timer`() {
        val state = StatusIndicatorState().apply { show(eventPayload("first")) }
        setOverlay(
            state = state,
            settings = StatusIndicatorSettings(durationMs = 1000),
            animationsEnabled = false,
            autoDismiss = true,
        )
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()

        compose.runOnIdle { state.show(eventPayload("second", StatusIndicatorEvent.BELL)) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `duration change after dismissal does not replay old payload`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = StatusIndicatorSettings(durationMs = 1000),
            autoDismiss = true,
        )
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(1100)
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()

        settings.value = StatusIndicatorSettings(durationMs = 2500)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()

        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()
        assertEquals(samplePayload, state.payload)
    }

    @Test
    fun `disable then re-enable after dismissal does not replay old payload and a new event shows`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = StatusIndicatorSettings(durationMs = 1000),
            autoDismiss = true,
        )
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(1100)
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()

        settings.value = StatusIndicatorSettings(enabled = false, durationMs = 1000)
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.ROOT).assertDoesNotExist()

        settings.value = StatusIndicatorSettings(enabled = true, durationMs = 1000)
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertDoesNotExist()

        compose.runOnIdle { state.show(eventPayload("fresh", StatusIndicatorEvent.BELL)) }
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()
        compose.onNodeWithText("[2] fresh").assertExists()
    }

    @Test
    fun `autoDismiss false keeps card visible`() {
        val state = StatusIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = StatusIndicatorSettings(durationMs = 1000),
            animationsEnabled = false,
            autoDismiss = false,
        )

        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()

        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()
    }

    @Test
    fun `overlay does not consume clicks on underlying content`() {
        var clicks = 0
        val state = StatusIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            autoDismiss = false,
            onUnderClick = { clicks++ },
        )

        compose.onNodeWithTag(StatusIndicatorTags.CARD).assertExists()
        compose.onNodeWithTag(TAG_UNDER).performTouchInput { click(center) }
        compose.waitForIdle()

        assertEquals(1, clicks)
    }

    private companion object {
        const val TAG_UNDER = "under"
    }
}
