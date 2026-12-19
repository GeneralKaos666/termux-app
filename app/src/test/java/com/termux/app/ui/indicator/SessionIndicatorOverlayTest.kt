package com.termux.app.ui.indicator

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.indicator.IndicatorAnchor
import com.termux.app.domain.customization.indicator.IndicatorEvent
import com.termux.app.domain.customization.indicator.IndicatorPayload
import com.termux.app.domain.customization.indicator.IndicatorSettings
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
class SessionIndicatorOverlayTest {

    @get:Rule
    val compose = createComposeRule()

    private val samplePayload = IndicatorPayload(
        index = 2,
        id = 7,
        count = 3,
        name = "bash",
        title = "Termux",
        cwd = "/home",
        event = IndicatorEvent.SWITCH,
        timestampMs = 0L,
    )

    private fun eventPayload(name: String, event: IndicatorEvent = IndicatorEvent.SWITCH) = samplePayload.copy(
        name = name,
        event = event,
    )

    private fun setOverlay(
        state: SessionIndicatorState,
        settings: IndicatorSettings = IndicatorSettings(),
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
                    SessionIndicatorOverlay(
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
        state: SessionIndicatorState,
        initialSettings: IndicatorSettings,
        autoDismiss: Boolean = false,
    ): MutableState<IndicatorSettings> {
        val settings = mutableStateOf(initialSettings)
        compose.setContent {
            TermuxShellTheme {
                Box(Modifier.size(320.dp, 240.dp)) {
                    SessionIndicatorOverlay(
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
        setOverlay(state = SessionIndicatorState(), autoDismiss = false)

        compose.onNodeWithTag(SessionIndicatorTags.ROOT).assertDoesNotExist()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `disabled settings hide the overlay`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = IndicatorSettings(enabled = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(SessionIndicatorTags.ROOT).assertDoesNotExist()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `enabling settings after opening disabled shows the existing payload`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = IndicatorSettings(enabled = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()
        settings.value = IndicatorSettings(enabled = true)
        compose.waitForIdle()

        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()
    }

    @Test
    fun `suppressed hides the overlay`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        val suppressed = mutableStateOf(false)
        setOverlay(
            state = state,
            autoDismiss = false,
            suppressed = { suppressed.value },
        )
        compose.onNodeWithTag(SessionIndicatorTags.ROOT).assertExists()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()

        suppressed.value = true
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.ROOT).assertDoesNotExist()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()

        suppressed.value = false
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.ROOT).assertExists()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()
    }

    @Test
    fun `renders template text and optional icon and event glyph`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        setOverlay(state = state, autoDismiss = false)

        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertIsDisplayed()
        compose.onNodeWithText("[2] bash").assertExists()
        compose.onNodeWithTag(SessionIndicatorTags.ICON).assertExists()
        compose.onNodeWithTag(SessionIndicatorTags.EVENT_GLYPH).assertExists()
    }

    @Test
    fun `showIcon false hides the icon`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = IndicatorSettings(showIcon = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(SessionIndicatorTags.ICON).assertDoesNotExist()
        compose.onNodeWithTag(SessionIndicatorTags.EVENT_GLYPH).assertExists()
    }

    @Test
    fun `showEventGlyph false hides the event glyph`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = IndicatorSettings(showEventGlyph = false),
            autoDismiss = false,
        )

        compose.onNodeWithTag(SessionIndicatorTags.EVENT_GLYPH).assertDoesNotExist()
        compose.onNodeWithTag(SessionIndicatorTags.ICON).assertExists()
    }

    @Test
    fun `anchor changes card bounds relative to root`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = IndicatorSettings(anchor = IndicatorAnchor.TOP_END),
        )

        val root = compose.onNodeWithTag(SessionIndicatorTags.ROOT).fetchSemanticsNode().boundsInRoot
        val topEnd = compose.onNodeWithTag(SessionIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("top-end card should sit near the right edge: $topEnd in $root", root.right - topEnd.right in 0f..32f)
        assertTrue("top-end card should sit near the top edge: $topEnd in $root", topEnd.top - root.top in 0f..32f)

        settings.value = IndicatorSettings(anchor = IndicatorAnchor.BOTTOM_START)
        compose.waitForIdle()

        val bottomStart = compose.onNodeWithTag(SessionIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("bottom-start card should sit near the left edge: $bottomStart in $root", bottomStart.left - root.left in 0f..32f)
        assertTrue("bottom-start card should sit near the bottom edge: $bottomStart in $root", root.bottom - bottomStart.bottom in 0f..32f)
    }

    @Test
    fun `offsets move the card and clamp inside root`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = IndicatorSettings(anchor = IndicatorAnchor.TOP_START),
        )

        val root = compose.onNodeWithTag(SessionIndicatorTags.ROOT).fetchSemanticsNode().boundsInRoot
        val resting = compose.onNodeWithTag(SessionIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot

        settings.value = IndicatorSettings(anchor = IndicatorAnchor.TOP_START, offsetXdp = 40, offsetYdp = 20)
        compose.waitForIdle()
        val moved = compose.onNodeWithTag(SessionIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("positive offsets should move right: $resting -> $moved", moved.left > resting.left)
        assertTrue("positive offsets should move down: $resting -> $moved", moved.top > resting.top)

        settings.value = IndicatorSettings(anchor = IndicatorAnchor.TOP_START, offsetXdp = -64, offsetYdp = -64)
        compose.waitForIdle()
        val clamped = compose.onNodeWithTag(SessionIndicatorTags.CARD).fetchSemanticsNode().boundsInRoot
        assertTrue("card escaped left edge: $clamped in $root", clamped.left >= root.left - 0.5f)
        assertTrue("card escaped top edge: $clamped in $root", clamped.top >= root.top - 0.5f)
        assertEquals(root.left, clamped.left, 0.5f)
        assertEquals(root.top, clamped.top, 0.5f)
    }

    @Test
    fun `auto dismiss hides after duration`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = IndicatorSettings(durationMs = 1000),
            animationsEnabled = false,
            autoDismiss = true,
        )
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(1100)
        compose.waitForIdle()

        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()
        assertEquals(samplePayload, state.payload)
    }

    @Test
    fun `new event restarts the dismiss timer`() {
        val state = SessionIndicatorState().apply { show(eventPayload("first")) }
        setOverlay(
            state = state,
            settings = IndicatorSettings(durationMs = 1000),
            animationsEnabled = false,
            autoDismiss = true,
        )
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()

        compose.runOnIdle { state.show(eventPayload("second", IndicatorEvent.BELL)) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `duration change after dismissal does not replay old payload`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = IndicatorSettings(durationMs = 1000),
            autoDismiss = true,
        )
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(1100)
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()

        settings.value = IndicatorSettings(durationMs = 2500)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()

        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()
        assertEquals(samplePayload, state.payload)
    }

    @Test
    fun `disable then re-enable after dismissal does not replay old payload and a new event shows`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        val settings = setOverlayWithSettings(
            state = state,
            initialSettings = IndicatorSettings(durationMs = 1000),
            autoDismiss = true,
        )
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()

        compose.mainClock.advanceTimeBy(1100)
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()

        settings.value = IndicatorSettings(enabled = false, durationMs = 1000)
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.ROOT).assertDoesNotExist()

        settings.value = IndicatorSettings(enabled = true, durationMs = 1000)
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertDoesNotExist()

        compose.runOnIdle { state.show(eventPayload("fresh", IndicatorEvent.BELL)) }
        compose.waitForIdle()
        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()
        compose.onNodeWithText("[2] fresh").assertExists()
    }

    @Test
    fun `autoDismiss false keeps card visible`() {
        val state = SessionIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            settings = IndicatorSettings(durationMs = 1000),
            animationsEnabled = false,
            autoDismiss = false,
        )

        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()

        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()
    }

    @Test
    fun `overlay does not consume clicks on underlying content`() {
        var clicks = 0
        val state = SessionIndicatorState().apply { show(samplePayload) }
        setOverlay(
            state = state,
            autoDismiss = false,
            onUnderClick = { clicks++ },
        )

        compose.onNodeWithTag(SessionIndicatorTags.CARD).assertExists()
        compose.onNodeWithTag(TAG_UNDER).performTouchInput { click(center) }
        compose.waitForIdle()

        assertEquals(1, clicks)
    }

    private companion object {
        const val TAG_UNDER = "under"
    }
}
