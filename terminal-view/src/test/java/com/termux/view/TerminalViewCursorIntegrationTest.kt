package com.termux.view

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

private class ViewStubOutput : TerminalOutput() {
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String, newTitle: String) {}
    override fun onCopyTextToClipboard(text: String) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TerminalViewCursorIntegrationTest {

    private fun append(emulator: TerminalEmulator, text: String) {
        val bytes = text.toByteArray()
        emulator.append(bytes, bytes.size)
    }

    @Test
    fun cursorMoveStartsEasingForABarCursor() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        val emulator = TerminalEmulator(ViewStubOutput(), 20, 6, 10, 20, 0, null)
        view.mEmulator = emulator
        view.cursorBlink.emulator = emulator
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE)
        append(emulator, "\u001B[5 q")

        val canvas = Canvas(Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888))
        view.draw(canvas)
        append(emulator, "abc")
        view.draw(canvas)

        assertTrue("a bar cursor move starts the glide", view.cursorBlink.easing)
    }

    private fun styledView(style: Int): Pair<TerminalView, TerminalEmulator> {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        val emulator = TerminalEmulator(ViewStubOutput(), 20, 6, 10, 20, 0, null)
        emulator.setCursorStyle(style)
        view.mEmulator = emulator
        view.cursorBlink.emulator = emulator
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE)
        return view to emulator
    }

    @Test
    fun cursorMoveStartsEasingForDoubleUnderlineAndHollowBar() {
        val canvas = Canvas(Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888))
        for (style in listOf(
            TerminalEmulator.TERMINAL_CURSOR_STYLE_DOUBLE_UNDERLINE,
            TerminalEmulator.TERMINAL_CURSOR_STYLE_HOLLOW_BAR,
        )) {
            val (view, emulator) = styledView(style)
            view.draw(canvas)
            append(emulator, "abc")
            view.draw(canvas)

            assertTrue("cursor style $style should glide", view.cursorBlink.easing)
        }
    }

    @Test
    fun hollowBlockCursorSnapsInsteadOfEasing() {
        val (view, emulator) = styledView(TerminalEmulator.TERMINAL_CURSOR_STYLE_HOLLOW_BLOCK)
        val canvas = Canvas(Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888))
        view.draw(canvas)
        append(emulator, "abc")
        view.draw(canvas)

        assertFalse("a hollow block stays on its cell", view.cursorBlink.easing)
    }

    @Test
    fun cursorOnlyFrameKeepsDirtyRowsForTheNextScreenUpdate() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        val emulator = TerminalEmulator(ViewStubOutput(), 20, 6, 10, 20, 0, null)
        view.mEmulator = emulator
        view.cursorBlink.emulator = emulator
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE)
        val canvas = Canvas(Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888))

        append(emulator, "a")
        view.draw(canvas)
        append(emulator, "b")

        view.cursorBlink.markCursorOnlyFrame()
        view.draw(canvas)
        assertTrue("a cursor-only frame must not clear dirty rows", emulator.screen.isRowDirty(0))

        view.draw(canvas)
        assertFalse("the next full frame clears the dirty state", emulator.screen.isRowDirty(0))
    }

    @Test
    fun fullFrameConsumesNoCursorOnlyFlag() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        val emulator = TerminalEmulator(ViewStubOutput(), 20, 6, 10, 20, 0, null)
        view.mEmulator = emulator
        view.cursorBlink.emulator = emulator
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE)

        view.draw(Canvas(Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888)))

        assertFalse(view.cursorBlink.consumeCursorOnlyFrame())
    }
}
