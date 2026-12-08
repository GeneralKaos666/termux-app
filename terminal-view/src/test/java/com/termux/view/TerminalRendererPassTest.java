package com.termux.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalOutput;

import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Call-order tests for the background/glyph split: every row background and cursor rect must be
 * painted before the glyph pass, so under-text images can sit between them.
 */
public class TerminalRendererPassTest {

    private static final float CELL_WIDTH = 10f;

    private static final class StubOutput extends TerminalOutput {
        @Override public void write(byte[] data, int offset, int count) { }
        @Override public void titleChanged(String oldTitle, String newTitle) { }
        @Override public void onCopyTextToClipboard(String text) { }
        @Override public void onPasteTextFromClipboard() { }
        @Override public void onBell() { }
        @Override public void onColorsChanged() { }
    }

    private static class RecordingPaint extends Paint {
        @Override public float getFontSpacing() { return 20f; }
        @Override public float ascent() { return -15f; }
        @Override public float measureText(String text) { return CELL_WIDTH; }
        @Override public float measureText(CharSequence text, int start, int end) { return CELL_WIDTH; }
        @Override public float measureText(char[] text, int index, int count) { return CELL_WIDTH * count; }
    }

    private static class OrderedCanvas extends Canvas {
        final List<String> events = new ArrayList<>();

        @Override public void drawRect(float left, float top, float right, float bottom, Paint paint) {
            events.add("rect:" + top);
        }

        @Override public void drawText(char[] text, int index, int count, float x, float y, Paint paint) {
            events.add("glyph:" + y);
        }

        @Override public void drawTextRun(char[] text, int index, int count, int contextIndex, int contextCount,
                                         float x, float y, boolean isRtl, Paint paint) {
            events.add("glyph:" + y);
        }

        @Override public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
            events.add("line");
        }

        @Override public int save() { return 0; }
        @Override public void restore() { }
        @Override public void scale(float sx, float sy) { }
    }

    private TerminalEmulator mTerminal;
    private RecordingPaint mPaint;
    private OrderedCanvas mCanvas;

    @Before
    public void setUp() {
        mTerminal = new TerminalEmulator(new StubOutput(), 10, 3, 10, 20, 3, null);
        mPaint = new RecordingPaint();
        mCanvas = new OrderedCanvas();
    }

    private void enter(String string) {
        byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
        mTerminal.append(bytes, bytes.length);
    }

    private void render() {
        render(0, 3);
    }

    private void render(int firstRow, int lastRowExclusive) {
        render(firstRow, lastRowExclusive, 0f);
    }

    private void render(int firstRow, int lastRowExclusive, float cursorAlpha) {
        TerminalRenderer renderer = new TerminalRenderer(14, Typeface.MONOSPACE, true, mPaint, null);
        renderer.render(mTerminal, mCanvas, 0, -1, -1, -1, -1, firstRow, lastRowExclusive,
                cursorAlpha, 0f, -1f, -1f);
    }

    private int indexOfFirstPrefix(String prefix) {
        for (int i = 0; i < mCanvas.events.size(); i++) {
            if (mCanvas.events.get(i).startsWith(prefix)) return i;
        }
        return -1;
    }

    private int indexOfLastPrefix(String prefix) {
        for (int i = mCanvas.events.size() - 1; i >= 0; i--) {
            if (mCanvas.events.get(i).startsWith(prefix)) return i;
        }
        return -1;
    }

    private int countPrefix(String prefix) {
        int count = 0;
        for (String event : mCanvas.events) {
            if (event.startsWith(prefix)) count++;
        }
        return count;
    }

    @Test
    public void everyBackgroundPrecedesEveryGlyph() {
        enter("\033[41mA\033[42mB\r\n\033[43mC");
        render();

        int lastRect = indexOfLastPrefix("rect:");
        int firstGlyph = indexOfFirstPrefix("glyph:");
        assertTrue("row backgrounds and the cursor rect must all be painted before the glyph pass",
                lastRect >= 0 && firstGlyph >= 0 && lastRect < firstGlyph);
    }

    @Test
    public void cursorRectOnALaterRowPrecedesTheFirstGlyph() {
        enter("A\r\n\033[41mB");
        render(0, 3, 1f);

        assertTrue("the block-cursor rect belongs to the background pass",
                indexOfFirstPrefix("glyph:") > indexOfLastPrefix("rect:"));
    }

    @Test
    public void partialBandDrawsOnlyItsRows() {
        enter("A\r\n\033[41mB");
        render(1, 2);

        assertEquals(1, countPrefix("rect:"));
        assertTrue("the band row still draws its text", countPrefix("glyph:") > 0);
        for (String event : mCanvas.events) {
            if (event.startsWith("glyph:")) {
                assertEquals("only row 1 is inside the band", "glyph:40.0", event);
            }
        }
    }
}
