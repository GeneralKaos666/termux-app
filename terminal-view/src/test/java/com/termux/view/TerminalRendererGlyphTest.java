package com.termux.view;

import static org.junit.Assert.assertTrue;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalOutput;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Regression gate for non-ASCII glyph rendering: a row mixing a combining cluster, an astral
 * emoji, a wide CJK glyph and a ZWJ sequence must reach the canvas as one contiguous string, with
 * no cluster split across text runs.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class TerminalRendererGlyphTest {

    private static final float CELL_WIDTH = 10f;

    /** e + combining acute, grinning emoji, CJK ideograph, man ZWJ woman. */
    private static final String GLYPHS =
            "e\u0301\uD83D\uDE00\u4E2D\uD83D\uDC68\u200D\uD83D\uDC69";
    private static final String FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69";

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

    private static class GlyphRecordingCanvas extends Canvas {
        final List<String> events = new ArrayList<>();

        @Override public void drawText(char[] text, int index, int count, float x, float y, Paint paint) {
            events.add(new String(text, index, count));
        }

        @Override public void drawTextRun(char[] text, int index, int count, int contextIndex, int contextCount,
                                         float x, float y, boolean isRtl, Paint paint) {
            events.add(new String(text, index, count));
        }

        @Override public void drawRect(float left, float top, float right, float bottom, Paint paint) { }
        @Override public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) { }
        @Override public int save() { return 0; }
        @Override public void restore() { }
        @Override public void scale(float sx, float sy) { }
    }

    private TerminalEmulator mTerminal;
    private RecordingPaint mPaint;
    private GlyphRecordingCanvas mCanvas;

    @Before
    public void setUp() {
        mTerminal = new TerminalEmulator(new StubOutput(), 20, 3, 10, 20, 3, null);
        mPaint = new RecordingPaint();
        mCanvas = new GlyphRecordingCanvas();
    }

    private void enter(String string) {
        byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
        mTerminal.append(bytes, bytes.length);
    }

    private void render(int firstRow, int lastRowExclusive) {
        TerminalRenderer renderer = new TerminalRenderer(14, Typeface.MONOSPACE, true, mPaint, null);
        renderer.render(mTerminal, mCanvas, 0, -1, -1, -1, -1, firstRow, lastRowExclusive,
                0f, 0f, -1f, -1f);
    }

    private String drawnText() {
        StringBuilder builder = new StringBuilder();
        for (String event : mCanvas.events) builder.append(event);
        return builder.toString();
    }

    @Test
    public void rendersAstralAndClusterGlyphs() {
        enter(GLYPHS);
        render(0, 1);

        StringBuilder drawnBuilder = new StringBuilder();
        for (String event : mCanvas.events) drawnBuilder.append(event);
        String drawn = drawnBuilder.toString();

        assertTrue("the row must start with the original glyph sequence, got: " + drawn,
                drawn.startsWith(GLYPHS));
        boolean familyInOneRun = false;
        for (String event : mCanvas.events) {
            if (event.contains(FAMILY)) {
                familyInOneRun = true;
                break;
            }
        }
        assertTrue("the ZWJ family must stay contiguous in one drawn run, got: " + drawn, familyInOneRun);
    }

    /**
     * A row whose first cell base is a zero-width code point used to stall the column walk: the
     * renderer advanced by the cluster width (0) and read past the row it was drawing. The row must
     * still render, and the following cells must not be shifted.
     */
    @Test
    public void rendersRowStartingWithAZeroWidthBase() {
        enter("\u0301x\u0301" + "y".repeat(17));
        render(0, 1);

        StringBuilder drawnBuilder = new StringBuilder();
        for (String event : mCanvas.events) drawnBuilder.append(event);
        String drawn = drawnBuilder.toString();

        assertTrue("the row must keep its text, got: " + drawn, drawn.contains("x"));
        assertTrue("every cell after the zero-width base must stay in order, got: " + drawn,
                drawn.contains("y".repeat(17)));
    }

    @Test
    public void rendersWideAstralSymbolWithoutLocalWidthEntry() {
        String symbol = new String(Character.toChars(0x1F100));
        enter(symbol + "a");
        render(0, 1);

        String drawn = drawnText();
        int symbolIndex = drawn.indexOf(symbol);
        assertTrue("the astral symbol must be drawn, got: " + drawn, symbolIndex >= 0);
        int aIndex = drawn.indexOf('a', symbolIndex + symbol.length());
        assertTrue("the cell after the symbol must still be drawn, got: " + drawn, aIndex > symbolIndex);
    }

    @Test
    public void zwjEndingCellDoesNotConsumeNextCell() {
        String sequence = "\uD83D\uDC68\u200Da";
        enter(sequence);
        render(0, 1);

        String drawn = drawnText();
        assertTrue("the row must keep the ZWJ cluster and following cell, got: " + drawn,
                drawn.contains(sequence));
    }

    /**
     * Same gate on API 34, where `Paint.getTextRunAdvances` exists and the renderer takes the
     * API 29+ shaped-run path instead of drawing each span whole.
     */
    @RunWith(RobolectricTestRunner.class)
    @Config(sdk = 34)
    @ConscryptMode(ConscryptMode.Mode.OFF)
    public static class TerminalRendererGlyphApi34Test extends TerminalRendererGlyphTest {
    }
}
