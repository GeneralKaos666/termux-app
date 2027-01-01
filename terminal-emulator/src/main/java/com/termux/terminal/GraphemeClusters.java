package com.termux.terminal;

import com.generalkaos666.terminal.core.UnicodeWidth;

/**
 * Grapheme cluster awareness for the terminal cell model.
 *
 * A cell holds a base code point followed by the code points that continue it (combining
 * characters, variation selectors, skin tone modifiers, or the members of an emoji ZWJ sequence).
 * The cluster occupies as many columns as its <em>base</em> code point, which is what makes a ZWJ
 * emoji family, a flag or a skin toned emoji a single terminal cell instead of the naive sum of its
 * code points' widths.
 *
 * A code point is a <em>continuation</em> of the preceding one when:
 * <ul>
 *     <li>the preceding code point is {@link #ZWJ} and this one is extended pictographic; or</li>
 *     <li>the preceding code point is a regional indicator and this one is too (a flag); or</li>
 *     <li>this code point is an emoji modifier; or</li>
 *     <li>this code point is a grapheme extend code point; or</li>
 *     <li>this code point has a display width of zero by itself in the engine.</li>
 * </ul>
 *
 * The rules and widths come from the terminal-core engine, so the cursor, the stored cells and
 * the renderer can never disagree about whether a code point advances the cursor.
 *
 * <p>{@link #clusterEnd} and {@link #clusterWidth} are public because the renderer in
 * {@code :terminal-view} must walk a row's cells with the same rules as the write path: advancing
 * per code point draws the members of a ZWJ sequence as separate cells.
 */
public final class GraphemeClusters {

    /** Zero width joiner, glues emoji together into one cluster. */
    static final int ZWJ = 0x200D;
    /** Variation selector-16 (emoji presentation), keeps a cluster in one cell. */
    static final int VS16 = 0xFE0F;
    /** Variation selector-15 (text presentation). */
    static final int VS15 = 0xFE0E;

    private static final UnicodeWidth UNICODE_WIDTH = UnicodeWidth.INSTANCE;

    private GraphemeClusters() {
    }

    /** @return whether the code point is a regional indicator (the two halves of a flag). */
    static boolean isRegionalIndicator(int codePoint) {
        return UNICODE_WIDTH.isRegionalIndicator(codePoint);
    }

    /** @return whether the code point is an emoji skin tone modifier. */
    static boolean isSkinToneModifier(int codePoint) {
        return UNICODE_WIDTH.isEmojiModifier(codePoint);
    }

    /**
     * The display width of the cell a cluster starting with this code point occupies. A lone
     * regional indicator is two columns wide, like the flag it can become.
     */
    static int baseWidth(int codePoint) {
        return isRegionalIndicator(codePoint) ? 2 : UNICODE_WIDTH.wcwidth(codePoint);
    }

    /**
     * @return whether {@code codePoint} continues the cluster of {@code precedingCodePoint} instead
     * of starting a new cell.
     */
    static boolean isContinuation(int precedingCodePoint, int codePoint) {
        if (precedingCodePoint == ZWJ && UNICODE_WIDTH.isExtendedPictographic(codePoint)) return true;
        if (isRegionalIndicator(precedingCodePoint) && isRegionalIndicator(codePoint)) return true;
        if (isSkinToneModifier(codePoint)) return true;
        if (UNICODE_WIDTH.isGraphemeExtend(codePoint)) return true;
        // Combining characters and the other zero width code points (including ZWJ) modify the
        // preceding cell instead of taking a column of their own.
        return UNICODE_WIDTH.wcwidth(codePoint) <= 0;
    }

    /**
     * @return the index just after the cluster starting at {@code index}, which is always greater
     * than {@code index}. The base code point at {@code index} and every continuation code point
     * following it are consumed in one step.
     */
    public static int clusterEnd(char[] text, int index, int spaceUsed) {
        int end = index + charCountAt(text, index, spaceUsed);
        if (end >= spaceUsed) return Math.min(end, spaceUsed);
        int precedingCodePoint = codePointAt(text, index, spaceUsed);
        while (end < spaceUsed) {
            int codePoint = codePointAt(text, end, spaceUsed);
            if (!isContinuation(precedingCodePoint, codePoint)) break;
            precedingCodePoint = codePoint;
            end += Character.charCount(codePoint);
        }
        return end;
    }

    /**
     * @return the display width of the cluster starting at {@code index}: the width of its base code
     * point.
     */
    public static int clusterWidth(char[] text, int index, int spaceUsed) {
        if (index < 0 || index >= spaceUsed) return 0;
        int base = codePointAt(text, index, spaceUsed);
        int width = baseWidth(base);
        int end = clusterEnd(text, index, spaceUsed);
        boolean textPresentation = false;
        boolean emojiPresentation = false;
        for (int i = index; i < end; ) {
            int codePoint = codePointAt(text, i, spaceUsed);
            if (codePoint == VS15) textPresentation = true;
            else if (codePoint == VS16) emojiPresentation = true;
            i += Character.charCount(codePoint);
        }
        // Match the engine's variation-selector rule: VS16 promotes an eligible narrow base to two
        // columns, VS15 demotes an eligible wide base to one. Without this the renderer advances
        // one column over a glyph that draws two (or two over one), shifting the rest of the row.
        if (emojiPresentation && UNICODE_WIDTH.canPromoteWithVs16(base)) return 2;
        if (textPresentation && UNICODE_WIDTH.canDemoteWithVs15(base)) return 1;
        return width;
    }

    private static int charCountAt(char[] text, int index, int spaceUsed) {
        char c = text[index];
        return (Character.isHighSurrogate(c) && index + 1 < spaceUsed) ? 2 : 1;
    }

    private static int codePointAt(char[] text, int index, int spaceUsed) {
        char c = text[index];
        if (!Character.isHighSurrogate(c) || index + 1 >= spaceUsed) return c;
        return Character.toCodePoint(c, text[index + 1]);
    }

}
