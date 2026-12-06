package com.termux.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import com.termux.terminal.TerminalColors;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalOutput;
import com.termux.terminal.TextStyle;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Pins how the renderer turns a {@link TextStyle} into drawn colours: bold-bright, dim, inverse,
 * 24-bit, colored underline and the default-background fast path. The facade now supplies these
 * styles from JohNan's cells, so a regression here changes what the user sees even when the cell
 * data is right.
 */
public class TerminalRendererColorTest {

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
        int lastColor = 0;

        @Override public float getFontSpacing() { return 20f; }
        @Override public float ascent() { return -15f; }
        @Override public float measureText(String text) { return CELL_WIDTH; }
        @Override public float measureText(CharSequence text, int start, int end) { return CELL_WIDTH; }
        @Override public float measureText(char[] text, int index, int count) { return CELL_WIDTH * count; }

        @Override public void setColor(int color) { lastColor = color; }
        @Override public void setShadowLayer(float radius, float dx, float dy, int color) { }
        @Override public void clearShadowLayer() { }
    }

    private static final class RecordingCanvas extends Canvas {
        final List<float[]> rects = new ArrayList<>();
        final List<float[]> glyphs = new ArrayList<>();
        final List<float[]> lines = new ArrayList<>();

        @Override public void drawRect(float left, float top, float right, float bottom, Paint paint) {
            rects.add(new float[]{left, top, right, bottom, ((RecordingPaint) paint).lastColor});
        }

        @Override public void drawText(char[] text, int index, int count, float x, float y, Paint paint) {
            glyphs.add(new float[]{x, ((RecordingPaint) paint).lastColor});
        }

        @Override public void drawTextRun(char[] text, int index, int count, int contextIndex, int contextCount,
                                         float x, float y, boolean isRtl, Paint paint) {
            glyphs.add(new float[]{x, ((RecordingPaint) paint).lastColor});
        }

        @Override public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
            lines.add(new float[]{startX, startY, stopX, stopY, ((RecordingPaint) paint).lastColor});
        }

        @Override public int save() { return 0; }
        @Override public void restore() { }
        @Override public void scale(float sx, float sy) { }
    }

    private TerminalEmulator mTerminal;
    private RecordingPaint mPaint;
    private RecordingCanvas mCanvas;

    @Before
    public void setUp() {
        TerminalColors.COLOR_SCHEME.updateWith(new Properties());
        mTerminal = new TerminalEmulator(new StubOutput(), 10, 3, 10, 20, 3, null);
        mPaint = new RecordingPaint();
        mCanvas = new RecordingCanvas();
    }

    @After
    public void restoreScheme() {
        TerminalColors.COLOR_SCHEME.updateWith(new Properties());
    }

    private void enter(String string) {
        byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
        mTerminal.append(bytes, bytes.length);
    }

    private void render() {
        TerminalRenderer renderer = new TerminalRenderer(14, Typeface.MONOSPACE, true, mPaint, null);
        renderer.render(mTerminal, mCanvas, 0, -1, -1, -1, -1, 0, 1, 0f, 0f, -1f, -1f);
    }

    private int glyphColorAtX(float x) {
        for (float[] glyph : mCanvas.glyphs) {
            if (Math.abs(glyph[0] - x) < 0.01f) return (int) glyph[1];
        }
        throw new AssertionError("no glyph drawn at x=" + x);
    }

    private float[] rectAtX(float x) {
        for (float[] rect : mCanvas.rects) {
            if (Math.abs(rect[0] - x) < 0.01f) return rect;
        }
        throw new AssertionError("no rect drawn at x=" + x);
    }

    @Test
    public void boldForegroundUsesBrightPaletteEntry() {
        enter("\033[1;31mX");
        render();
        assertTrue("fixture must distinguish dim and bright red",
            mTerminal.mColors.mCurrentColors[1] != mTerminal.mColors.mCurrentColors[9]);
        assertEquals("bold red resolves to the bright palette entry",
            mTerminal.mColors.mCurrentColors[9], glyphColorAtX(0f));
    }

    @Test
    public void dimForegroundBlendsToTwoThirds() {
        enter("\033[2;37mX");
        render();
        int resolved = mTerminal.mColors.mCurrentColors[7];
        int expected = 0xFF000000
            | ((((resolved >> 16) & 0xFF) * 2 / 3) << 16)
            | ((((resolved >> 8) & 0xFF) * 2 / 3) << 8)
            | (((resolved & 0xFF) * 2 / 3));
        assertEquals("dim scales the resolved foreground by two thirds", expected, glyphColorAtX(0f));
    }

    @Test
    public void inverseSwapsForegroundAndBackground() {
        enter("\033[7;31mX");
        render();
        assertEquals("an inverse cell's glyph uses the background colour",
            mTerminal.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND], glyphColorAtX(0f));
        assertEquals("an inverse cell paints its background with the foreground colour",
            mTerminal.mColors.mCurrentColors[1], (int) rectAtX(0f)[4]);
    }

    @Test
    public void truecolorForegroundBypassesPalette() {
        enter("\033[1;38;2;10;20;30mX");
        render();
        assertEquals("24-bit colour must win over bold palette brightening",
            0xff0a141e, glyphColorAtX(0f));
    }

    @Test
    public void coloredUnderlineUsesUnderlineColor() {
        enter("\033[4;58;2;200;100;50mX");
        render();
        assertTrue("a colored underline must stroke a decoration line", !mCanvas.lines.isEmpty());
        assertEquals("the underline is stroked with its own colour",
            0xffc86432, (int) mCanvas.lines.get(0)[4]);
    }

    @Test
    public void defaultBackgroundDrawsNoRect() {
        enter("X");
        render();
        assertTrue("a default-background cell must not paint a background rect", mCanvas.rects.isEmpty());
    }
}
