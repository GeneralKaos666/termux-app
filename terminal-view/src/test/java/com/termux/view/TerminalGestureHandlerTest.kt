package com.termux.view

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.Scroller
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.time.Duration

private class GestureStubOutput : TerminalOutput() {
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String, newTitle: String) {}
    override fun onCopyTextToClipboard(text: String) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}

private class FakeClient : TerminalViewClient {
    val events = ArrayList<String>()
    var acceptsLongPress = false
    var scale = 1f
    override fun onScale(scale: Float): Float = scale
    override fun onSingleTapUp(e: MotionEvent) { events.add("tap") }
    override fun onLinkClicked(uri: String) { events.add("link:$uri") }
    override fun shouldBackButtonBeMappedToEscape() = false
    override fun shouldEnforceCharBasedInput() = false
    override fun shouldUseCtrlSpaceWorkaround() = false
    override fun isTerminalViewSelected() = true
    override fun copyModeChanged(copyMode: Boolean) {}
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession) = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent) = false
    override fun onLongPress(event: MotionEvent) = !acceptsLongPress
    override fun readControlKey() = false
    override fun readAltKey() = false
    override fun readShiftKey() = false
    override fun readFnKey() = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession) = false
    override fun onEmulatorSet() {}
    override fun logError(tag: String, message: String) {}
    override fun logWarn(tag: String, message: String) {}
    override fun logInfo(tag: String, message: String) {}
    override fun logDebug(tag: String, message: String) {}
    override fun logVerbose(tag: String, message: String) {}
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
    override fun logStackTrace(tag: String, e: Exception) {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TerminalGestureHandlerTest {

    private val context = RuntimeEnvironment.getApplication()
    private val client = FakeClient()
    private val emulator = TerminalEmulator(GestureStubOutput(), 20, 6, 10, 20, 0, null)
    private val events = ArrayList<String>()
    private var selecting = false
    private var link: String? = null
    private var selectionStarts = 0
    private val scroller = Scroller(context)

    private val host = object : TerminalGestureHandler.Host {
        override val emulator: TerminalEmulator get() = this@TerminalGestureHandlerTest.emulator
        override val client: TerminalViewClient get() = this@TerminalGestureHandlerTest.client
        override val cellHeight: Int get() = 20
        override val viewportTopRow: Int get() = 0
        override val scroller: Scroller get() = this@TerminalGestureHandlerTest.scroller
        override var scrollRemainder: Float = 0f
        override var scaleFactor: Float = 1f
        override fun isSelectingText() = selecting
        override fun stopTextSelection() { events.add("stopSelection") }
        override fun startTextSelection(event: MotionEvent) { selectionStarts++ }
        override fun requestViewFocus() = true
        override fun columnAndRow(event: MotionEvent, relativeToScroll: Boolean) = intArrayOf(4, 2)
        override fun linkAt(row: Int, column: Int) = link
        override fun sendMouseEvent(event: MotionEvent, button: Int, pressed: Boolean) {
            events.add("mouse:$button:$pressed")
        }
        override fun scroll(event: MotionEvent, rows: Int) { events.add("scroll:$rows") }
        override fun showContextMenu() { events.add("menu") }
        override fun pasteFromClipboard() { events.add("paste") }
        override fun updateSelectionToolbar(event: MotionEvent) { events.add("toolbar") }
        override fun hapticFeedback() { events.add("haptic") }
        override fun post(action: Runnable) { action.run() }
    }

    private val handler = TerminalGestureHandler(context, host)

    private fun event(action: Int, time: Long, x: Float, y: Float): MotionEvent =
        MotionEvent.obtain(0, time, action, x, y, 0)

    private fun mouseEvent(action: Int, buttonState: Int): MotionEvent {
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            x = 100f
            y = 100f
            pressure = 1f
            size = 1f
        })
        return MotionEvent.obtain(
            0, 0, action, 1, props, coords, 0, buttonState, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0,
        )
    }

    private fun tap() {
        handler.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, 100f, 100f))
        shadowOf(context.mainLooper).idleFor(Duration.ofMillis(200))
        handler.onTouchEvent(event(MotionEvent.ACTION_UP, 200, 100f, 100f))
        shadowOf(context.mainLooper).idleFor(Duration.ofMillis(400))
    }

    @Test
    fun linkTapConsumesTheGesture() {
        link = "https://example.com"
        tap()

        assertEquals(listOf("link:https://example.com"), client.events)
        assertTrue(events.isEmpty())
    }

    @Test
    fun plainTapReachesTheClient() {
        link = null
        tap()

        assertEquals(listOf("tap"), client.events)
    }

    @Test
    fun dragScrollsWholeRowsAndCarriesTheRemainder() {
        val event = event(MotionEvent.ACTION_MOVE, 0, 100f, 100f)
        handler.scrollByPixels(event, 45f)
        assertEquals(listOf("scroll:2"), events)
        assertEquals(5f, host.scrollRemainder, 0.001f)

        handler.scrollByPixels(event, 14f)
        assertEquals(listOf("scroll:2", "scroll:0"), events)
        assertEquals(19f, host.scrollRemainder, 0.001f)

        handler.scrollByPixels(event, 1f)
        assertEquals(listOf("scroll:2", "scroll:0", "scroll:1"), events)
        assertEquals(0f, host.scrollRemainder, 0.001f)
    }

    @Test
    fun mouseTrackingRoutesButtonEventsInsteadOfScrolling() {
        val bytes = "\u001B[?1000h".toByteArray()
        emulator.append(bytes, bytes.size)
        val event = event(MotionEvent.ACTION_MOVE, 0, 100f, 100f)
        event.setSource(android.view.InputDevice.SOURCE_MOUSE)

        handler.scrollByPixels(event, 40f)

        assertTrue(events.single().startsWith("mouse:"))
    }

    @Test
    fun tapWhileSelectingStopsSelection() {
        selecting = true
        tap()

        assertEquals("stopSelection", events.last())
        assertTrue(client.events.isEmpty())
    }

    @Test
    fun tertiaryButtonPastesOnlyOnDown() {
        assertTrue(TerminalGestureHandler.shouldPasteOnTertiaryButton(
            MotionEvent.ACTION_DOWN, MotionEvent.BUTTON_TERTIARY,
        ))
        assertTrue(TerminalGestureHandler.shouldPasteOnTertiaryButton(
            MotionEvent.ACTION_DOWN, MotionEvent.BUTTON_TERTIARY or MotionEvent.BUTTON_PRIMARY,
        ))
        assertFalse(TerminalGestureHandler.shouldPasteOnTertiaryButton(MotionEvent.ACTION_DOWN, 0))
        assertFalse(TerminalGestureHandler.shouldPasteOnTertiaryButton(
            MotionEvent.ACTION_DOWN, MotionEvent.BUTTON_PRIMARY,
        ))
        assertFalse(TerminalGestureHandler.shouldPasteOnTertiaryButton(
            MotionEvent.ACTION_MOVE, MotionEvent.BUTTON_TERTIARY,
        ))
        assertFalse(TerminalGestureHandler.shouldPasteOnTertiaryButton(
            MotionEvent.ACTION_UP, MotionEvent.BUTTON_TERTIARY,
        ))
    }

    @Test
    fun motionWithTertiaryButtonStateDoesNotPaste() {
        val move = mouseEvent(MotionEvent.ACTION_MOVE, MotionEvent.BUTTON_TERTIARY)

        handler.onTouchEvent(move)

        assertFalse(events.contains("paste"))
    }

    @Test
    fun longPressStartsSelectionOnlyWhenTheClientAccepts() {
        client.acceptsLongPress = false
        handler.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, 100f, 100f))
        shadowOf(context.mainLooper).idleFor(Duration.ofMillis(800))
        handler.onTouchEvent(event(MotionEvent.ACTION_UP, 800, 100f, 100f))

        assertEquals(0, selectionStarts)
        assertFalse(events.contains("haptic"))
    }

    @Test
    fun acceptedLongPressStartsSelection() {
        client.acceptsLongPress = true
        handler.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, 100f, 100f))
        shadowOf(context.mainLooper).idleFor(Duration.ofMillis(800))
        handler.onTouchEvent(event(MotionEvent.ACTION_UP, 800, 100f, 100f))

        assertEquals(1, selectionStarts)
        assertTrue(events.contains("haptic"))
    }

}
