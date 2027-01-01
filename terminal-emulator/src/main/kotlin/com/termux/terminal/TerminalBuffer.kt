package com.termux.terminal

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.generalkaos666.terminal.core.KittyUnicodePlaceholders
import com.generalkaos666.terminal.core.TerminalCell
import com.generalkaos666.terminal.core.TerminalColor
import com.generalkaos666.terminal.core.TerminalScreenState
import com.generalkaos666.terminal.core.UnderlineStyle as JohNanUnderlineStyle

/**
 * Read adapter over JohNan's screen state. Only the methods consumed by
 * `:terminal-view` and `:app` are implemented.
 *
 * `snapshotRow` is called once per visible row on every redraw, so it indexes
 * the scrollback directly and never concatenates the full transcript list.
 */
class TerminalBuffer(val emulator: TerminalEmulator) {

    companion object {
        /** Same cap the old in-house buffer applied before dropping its link registry. */
        const val LINK_IDS_MAX = 4096

        /** Decoded images kept for redraws; each frame is bounded by [TerminalImageLimits.maxBytes]. */
        const val IMAGE_CACHE_MAX = 32

        /** Codepoint kitty uses for unicode placeholder cells. */
        private const val KITTY_PLACEHOLDER_CODEPOINT = 0x10EEEE
    }

    class RowSnapshot(
        /**
         * Packed row text: every grapheme cluster is contiguous with its continuation code points,
         * and a wide glyph's spacer takes no slot. The renderer walks it with
         * `GraphemeClusters.clusterEnd`/`clusterWidth`, so only the first [spaceUsed] chars are
         * meaningful. May be longer than the column count.
         */
        @JvmField val text: CharArray,
        /** Style per column. */
        @JvmField val styles: LongArray,
        /** Hyperlink id per column. */
        @JvmField val linkIds: IntArray,
        /** Underline colour per column. */
        @JvmField val underlineColors: IntArray,
        /** Resolved kitty image id per column; 0 when the cell is not a unicode placeholder. */
        @JvmField val placeholderImageId: IntArray,
        /** Resolved virtual placement id per column; 0 when not a placeholder or unspecified. */
        @JvmField val placeholderPlacementId: IntArray,
        /** Raw kitty placeholder info per column (row/col indexes and id MSB). */
        @JvmField val placeholderInfo: IntArray,
        /** Chars of [text] the row uses, not the column count. */
        @JvmField val spaceUsed: Int,
    )

    val activeRows: Int get() = emulator.mRows + activeTranscriptRows
    val activeTranscriptRows: Int get() = emulator.johNan.screenState.value.scrollback.size

    val changeCounter: Long get() = emulator.changeCounter

    /**
     * Fingerprint of each visible row at the last draw. [isRowDirty] compares the live row against it,
     * which is what lets `RowInvalidation` repaint only the text band that changed. The view calls
     * [clearDirtyState] once a frame has been drawn, so a cursor-only frame keeps the fingerprints.
     */
    private val rowFingerprints = HashMap<Int, Long>()

    /** Rows the frame being drawn asked about; [clearDirtyState] keeps only these. */
    private val rowsInFrame = HashSet<Int>()

    /** Test seam: number of [rowFingerprint] calls, so tests can pin one hash per drawn row. */
    internal var rowFingerprintComputations: Long = 0
        private set

    fun clearDirtyState() {
        // [isRowDirty] already stored each drawn row's current fingerprint: keep those rows and
        // drop stale entries instead of hashing every drawn row a second time. Re-priming every
        // row ever fingerprinted made a frame O(transcript × columns) after a long scroll, and kept
        // stale rows alive forever.
        rowFingerprints.keys.retainAll(rowsInFrame)
        rowsInFrame.clear()
    }

    fun isRowDirty(row: Int): Boolean {
        rowsInFrame.add(row)
        val fingerprint = rowFingerprint(row)
        val previous = rowFingerprints.put(row, fingerprint)
        return previous == null || previous != fingerprint
    }

    fun getTranscriptTextWithoutJoinedLines(): String =
        transcriptSelection(joinBackLines = false, joinFullLines = false)

    fun getTranscriptTextWithFullLinesJoined(): String =
        transcriptSelection(joinBackLines = true, joinFullLines = true)

    private fun transcriptSelection(joinBackLines: Boolean, joinFullLines: Boolean): String =
        getSelectedText(
            0,
            -activeTranscriptRows,
            emulator.mColumns,
            emulator.mRows - 1,
            joinBackLines,
            joinFullLines,
        ).trim()

    private fun rowAt(state: TerminalScreenState, externalRow: Int): Array<TerminalCell>? {
        val scrollback = state.scrollback
        val idx = scrollback.size + externalRow
        return when {
            idx < 0 -> null
            idx < scrollback.size -> scrollback[idx]
            else -> state.rows.getOrNull(idx - scrollback.size)
        }
    }

    /** Grid columns the engine gave this cell: a wide cell is followed by its spacer. */
    private fun cellColumnWidth(row: Array<TerminalCell>, index: Int, limit: Int): Int {
        if (row[index].isWideSpacer) return 0
        return if (index + 1 < limit && row[index + 1].isWideSpacer) 2 else 1
    }

    fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int): String =
        getSelectedText(x1, y1, x2, y2, joinBackLines = true)

    fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int, joinBackLines: Boolean): String =
        getSelectedText(x1, y1, x2, y2, joinBackLines, joinFullLines = false)

    /**
     * Old-engine copy contract: [x2] is inclusive, trailing spaces are trimmed unless a soft-wrapped
     * or full-width row must keep its padding, soft wraps join when [joinBackLines], and a full row
     * joins with the next when [joinFullLines].
     */
    fun getSelectedText(
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        joinBackLines: Boolean,
        joinFullLines: Boolean,
    ): String {
        val state = emulator.johNan.screenState.value
        val columns = state.cols.coerceAtLeast(1)
        val firstRow = maxOf(y1, -state.scrollback.size)
        val lastRow = minOf(y2, state.rows.size - 1)
        if (firstRow > lastRow) return ""

        val builder = StringBuilder()
        for (row in firstRow..lastRow) {
            val cells = rowAt(state, row) ?: continue
            // x1 at the column count is past the end: the row contributes nothing (old engine).
            val firstCol = if (row == firstRow) x1.coerceIn(0, columns) else 0
            val lastCol = if (row == lastRow) x2.coerceIn(0, columns - 1) else columns - 1
            // Selecting a wide glyph's continuation cell selects the owning glyph.
            var startCol = firstCol
            while (startCol > 0 && startCol < cells.size && cells[startCol].isWideSpacer) startCol--

            var lastNonSpace = -1
            for (col in startCol..lastCol) {
                if (col !in cells.indices) continue
                val cell = cells[col]
                if (cell.isWideSpacer) continue
                if (cell.char != ' ' || cell.codepoint != ' '.code) lastNonSpace = col
            }

            val wrapped = isRowWrapped(state, row)
            // A wrapped row that the selection takes to the edge keeps its trailing space: that
            // space is content the terminal wrapped, not padding.
            val keepToEdge = wrapped && lastCol == columns - 1
            val endCol = if (keepToEdge) lastCol else lastNonSpace
            if (endCol >= startCol) {
                for (col in startCol..endCol) {
                    if (col !in cells.indices) continue
                    val cell = cells[col]
                    if (cell.isWideSpacer) continue
                    val cluster = cell.extraCluster
                    when {
                        cluster != null -> builder.append(cell.glyphString())
                        cell.codepoint <= 0xFFFF -> builder.append(cell.codepoint.toChar())
                        else -> {
                            val codepoint = cell.codepoint - 0x10000
                            builder.append((((codepoint shr 10) + 0xD800).toChar()))
                            builder.append((((codepoint and 0x3FF) + 0xDC00).toChar()))
                        }
                    }
                }
            }

            val lastDisplayCol = if (lastNonSpace < 0 || lastNonSpace >= cells.size) {
                -1
            } else {
                lastNonSpace + cells[lastNonSpace].width.coerceAtLeast(1) - 1
            }
            val lineFillsWidth = lastCol == columns - 1 && lastDisplayCol >= columns - 1
            val joinsWithNext = row < lastRow &&
                ((joinBackLines && wrapped) || (joinFullLines && lineFillsWidth))
            if (row < lastRow && !joinsWithNext) builder.append('\n')
        }
        // Empty rows at the end of a selection are padding, not content.
        while (builder.endsWith("\n")) builder.setLength(builder.length - 1)
        return builder.toString()
    }

    private fun isRowWrapped(state: TerminalScreenState, externalRow: Int): Boolean =
        emulator.johNan.getScreenBuffer().isLineWrapped(state.scrollback.size + externalRow)

    private val linkUrls = mutableMapOf<Int, String>()
    private val urlToId = mutableMapOf<String, Int>()
    private var nextLinkId = 1

    /** Bounds the registry like the old engine did; links are re-registered lazily on the next snapshot. */
    internal var maxLinkIds: Int = LINK_IDS_MAX

    @Synchronized
    private fun idForUrl(url: String?): Int {
        if (url == null) return 0
        urlToId[url]?.let { return it }
        if (urlToId.size >= maxLinkIds) {
            linkUrls.clear()
            urlToId.clear()
            nextLinkId = 1
        }
        val id = nextLinkId++
        urlToId[url] = id
        linkUrls[id] = url
        return id
    }

    @Synchronized
    fun getLinkIdAt(externalRow: Int, column: Int): Int {
        val state = emulator.johNan.screenState.value
        val row = rowAt(state, externalRow) ?: return 0
        if (column !in row.indices) return 0
        return idForUrl(row[column].hyperlinkUrl)
    }

    /**
     * Returns the word around [column], walking whole grapheme clusters: a combining mark or a ZWJ
     * member belongs to the cluster it extends, so it is selected with its base and never on its own.
     * The word continues across soft-wrapped rows without gaining a space, and URL punctuation is
     * part of the word. A column that resolves to no cluster, or to a cluster whose base is not a
     * word char, yields "". A wide glyph's continuation column selects its owning glyph.
     */
    fun getWordAtLocation(column: Int, row: Int): String {
        val state = emulator.johNan.screenState.value
        val minRow = -state.scrollback.size
        val maxRow = state.rows.size - 1
        if (row < minRow || row > maxRow) return ""
        val snap = snapshotRow(row)
        val index = columnToCharIndex(snap, column)
        if (index < 0 || !isWordCluster(snap.text, index, snap.spaceUsed)) return ""

        var startRow = row
        var startIndex = index
        var startSnap = snap
        while (true) {
            val previous = previousClusterStart(startSnap.text, startIndex, startSnap.spaceUsed)
            if (previous >= 0) {
                if (!isWordCluster(startSnap.text, previous, startSnap.spaceUsed)) break
                startIndex = previous
                continue
            }
            if (startIndex != 0) break
            val previousRow = startRow - 1
            if (previousRow < minRow || !isRowWrapped(state, previousRow)) break
            val previousSnap = snapshotRow(previousRow)
            val last = lastClusterStart(previousSnap.text, previousSnap.spaceUsed)
            if (last < 0 || !isWordCluster(previousSnap.text, last, previousSnap.spaceUsed)) break
            startRow = previousRow
            startSnap = previousSnap
            startIndex = last
        }

        var endRow = row
        var endIndex = index
        var endSnap = snap
        while (true) {
            val next = GraphemeClusters.clusterEnd(endSnap.text, endIndex, endSnap.spaceUsed)
            if (next <= endIndex) break
            if (next < endSnap.spaceUsed) {
                if (!isWordCluster(endSnap.text, next, endSnap.spaceUsed)) break
                endIndex = next
                continue
            }
            val nextRow = endRow + 1
            if (nextRow > maxRow || !isRowWrapped(state, endRow)) break
            val nextSnap = snapshotRow(nextRow)
            if (!isWordCluster(nextSnap.text, 0, nextSnap.spaceUsed)) break
            endRow = nextRow
            endSnap = nextSnap
            endIndex = 0
        }
        val endExclusive = GraphemeClusters.clusterEnd(endSnap.text, endIndex, endSnap.spaceUsed)
        if (startRow == endRow) return String(startSnap.text, startIndex, endExclusive - startIndex)

        val builder = StringBuilder()
        builder.append(startSnap.text, startIndex, startSnap.spaceUsed - startIndex)
        for (midRow in startRow + 1 until endRow) {
            val midSnap = snapshotRow(midRow)
            builder.append(midSnap.text, 0, midSnap.spaceUsed)
        }
        builder.append(endSnap.text, 0, endExclusive)
        return builder.toString()
    }

    /** Start of the cluster before [index], or -1 when [index] does not begin a cluster. */
    private fun previousClusterStart(text: CharArray, index: Int, spaceUsed: Int): Int {
        var previous = -1
        var c = 0
        while (c < index) {
            previous = c
            val next = GraphemeClusters.clusterEnd(text, c, spaceUsed)
            if (next <= c) return -1
            c = next
        }
        return if (c == index) previous else -1
    }

    private fun lastClusterStart(text: CharArray, spaceUsed: Int): Int {
        var last = -1
        var c = 0
        while (c < spaceUsed) {
            last = c
            val next = GraphemeClusters.clusterEnd(text, c, spaceUsed)
            if (next <= c) return -1
            c = next
        }
        return last
    }

    private fun isWordCluster(text: CharArray, index: Int, spaceUsed: Int): Boolean {
        if (index < 0 || index >= spaceUsed) return false
        return isWordChar(text[index])
    }

    /**
     * Maps a column to the index of the packed char that starts its cell, walking clusters the
     * same way `:terminal-view` does. A wide glyph's continuation column maps to the owning
     * cluster; columns past the row map to -1.
     */
    private fun columnToCharIndex(snap: RowSnapshot, column: Int): Int {
        if (column < 0) return -1
        var index = 0
        var col = 0
        while (index < snap.spaceUsed) {
            if (column < col) return -1
            val width = GraphemeClusters.clusterWidth(snap.text, index, snap.spaceUsed).coerceAtLeast(1)
            if (column < col + width) return index
            col += width
            val next = GraphemeClusters.clusterEnd(snap.text, index, snap.spaceUsed)
            if (next <= index) return -1
            index = next
        }
        return -1
    }

    private fun isWordChar(ch: Char): Boolean =
        ch.isLetterOrDigit() || ch in "_-./:~?&=#%!+@,;()"

    @Synchronized
    fun getLink(id: Int): String? = linkUrls[id]

    val transcriptText: String get() = transcriptSelection(joinBackLines = true, joinFullLines = false)

    /**
     * Searches the screen and scrollback. The engine joins soft-wrapped rows into logical lines;
     * returned rows stay absolute and end columns stay exclusive.
     */
    fun search(query: String, ignoreCase: Boolean, useRegex: Boolean, wholeWord: Boolean): List<SearchMatch> {
        val options = com.generalkaos666.terminal.core.SearchOptions(ignoreCase, useRegex, wholeWord)
        return emulator.johNan.getScreenBuffer().search(query, options).map {
            SearchMatch(it.startRow, it.startCol, it.endRow, it.endCol)
        }
    }

    /** Null when the pattern compiles, otherwise the engine's message for the find bar. */
    fun validateSearchRegex(query: String): String? =
        com.generalkaos666.terminal.core.validateSearchRegex(query)

    /** Snapshot of every image placement, virtual ones included, in engine paint order. */
    fun getImagePlacements(): List<ImagePlacementInfo> {
        val state = emulator.johNan.screenState.value
        // The engine anchors alternate-screen placements at the screen row; the renderer works in
        // absolute rows (scrollback retained across ?1049h + screen row), so normalize here.
        val transcriptOffset = if (emulator.isAlternateBufferActive) state.scrollback.size else 0
        return state.imagePlacements
            .map { p ->
                ImagePlacementInfo(
                    imageId = p.imageId,
                    anchorLine = p.anchorLine + transcriptOffset,
                    column = p.col,
                    columns = p.cols,
                    rows = p.rows,
                    srcX = p.srcX,
                    srcY = p.srcY,
                    srcWidth = p.srcWidth,
                    srcHeight = p.srcHeight,
                    cellOffsetX = p.cellOffsetX,
                    cellOffsetY = p.cellOffsetY,
                    zIndex = p.zIndex,
                    placementId = p.placementId,
                    isVirtual = p.isVirtual,
                )
            }
    }

    /** Resolves the image id a kitty unicode placeholder cell references from its foreground. */
    internal fun resolvePlaceholderImageId(foreground: TerminalColor, info: Int): Int =
        KittyUnicodePlaceholders.resolveImageId(foreground, info)

    /** Resolves the virtual placement id a kitty unicode placeholder cell references. */
    internal fun resolvePlaceholderId(underline: TerminalColor): Int =
        KittyUnicodePlaceholders.resolvePlacementId(underline)

    private data class ImageFrameKey(val imageId: Int, val version: Long, val frameIndex: Int)

    /** Bitmaps decoded for redraws, keyed by image id, version and frame. Bounded. */
    private val imageBitmaps = ImageBitmapCache<ImageFrameKey, Bitmap>(maxEntries = IMAGE_CACHE_MAX)

    /** Running and multi-frame images, for the view's animation ticker. */
    fun getAnimatedImages(): List<ImageAnimationInfo> {
        val state = emulator.johNan.screenState.value
        return state.images.values
            .filter {
                it.animationState == com.generalkaos666.terminal.core.KittyAnimationState.RUNNING ||
                    it.totalFrameCount > 1
            }
            .map { image ->
                ImageAnimationInfo(
                    imageId = image.id,
                    version = image.version,
                    frameCount = image.totalFrameCount,
                    currentFrameIndex = image.currentFrameIndex.coerceIn(0, image.totalFrameCount - 1),
                    loopCount = image.loopCount,
                    running = image.animationState == com.generalkaos666.terminal.core.KittyAnimationState.RUNNING,
                    frameGapsMs = List(image.totalFrameCount) { image.getFrameGapMs(it) },
                )
            }
    }

    fun getImageCurrentFrame(imageId: Int): Int =
        emulator.johNan.screenState.value.images[imageId]?.currentFrameIndex ?: 0

    /**
     * Decodes one image frame to an ARGB bitmap, or null when the payload is malformed or too large.
     * Cached by `(imageId, version, frame)` so redraws and animation ticks do not reconvert pixels.
     * Usually called from the UI thread; synchronized because the cache is mutable. Frame 0 can use
     * the native PNG decoder; later frames are raw RGBA.
     */

    @Synchronized
    fun getImageBitmap(imageId: Int): Bitmap? {
        val image = emulator.johNan.screenState.value.images[imageId] ?: return null
        return getImageBitmap(imageId, image.currentFrameIndex)
    }

    /**
     * Decodes one frame to an ARGB bitmap. Frame 0 can use the native PNG decoder; later frames are
     * raw RGBA. Cached by image id, version and frame so the animation clock does not reconvert.
     */
    @Synchronized
    fun getImageBitmap(imageId: Int, frameIndex: Int): Bitmap? {
        val image = emulator.johNan.screenState.value.images[imageId] ?: return null
        val frame = frameIndex.coerceIn(0, image.totalFrameCount - 1)
        val key = ImageFrameKey(imageId, image.version, frame)
        imageBitmaps.get(key)?.let { return it }

        val rgba = image.getFrameRgbaBytes(frame)
        if (!canDecodeImage(image.widthPx, image.heightPx, rgba.size.toLong())) return null

        val decodedBytes = image.widthPx.toLong() * image.heightPx * 4
        val bitmap = try {
            val png = if (frame == 0) image.encodedPngBytes else null
            if (png != null) {
                BitmapFactory.decodeByteArray(png, 0, png.size)
            } else {
                val colors = IntArray(image.widthPx * image.heightPx)
                var byteIndex = 0
                for (i in colors.indices) {
                    val r = rgba[byteIndex++].toInt() and 0xFF
                    val g = rgba[byteIndex++].toInt() and 0xFF
                    val b = rgba[byteIndex++].toInt() and 0xFF
                    val a = rgba[byteIndex++].toInt() and 0xFF
                    colors[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
                Bitmap.createBitmap(colors, image.widthPx, image.heightPx, Bitmap.Config.ARGB_8888)
            }
        } catch (_: Throwable) {
            null
        } ?: return null

        imageBitmaps.put(imageId, image.version, key, decodedBytes, bitmap)
        return bitmap
    }

    fun getClient(): TerminalSessionClient? = emulator.client

    fun getColumns(): Int = emulator.mColumns

    fun snapshotRow(externalRow: Int): RowSnapshot {
        val state = emulator.johNan.screenState.value
        val row = rowAt(state, externalRow)
        val cols = state.cols.coerceAtLeast(1)
        val packed = StringBuilder(cols)
        var coveredColumns = 0
        val styles = LongArray(cols) { TextStyle.NORMAL }
        val linkIds = IntArray(cols)
        val underlineColors = IntArray(cols) { TextStyle.COLOR_INDEX_FOREGROUND }
        val placeholderImageId = IntArray(cols)
        val placeholderPlacementId = IntArray(cols)
        val placeholderInfo = IntArray(cols)
        if (row != null) {
            val limit = minOf(cols, row.size)
            for (c in 0 until limit) {
                val cell = row[c]
                if (!cell.isWideSpacer) {
                    // The renderer walks clusters, so every char of a cell stays together: a
                    // cluster appends all its code points and a wide glyph's spacer takes no slot.
                    // A unicode placeholder draws from its image, never as text, and is one
                    // column wide, so a blank keeps the packed row aligned with the column arrays.
                    val isPlaceholder = cell.codepoint == KITTY_PLACEHOLDER_CODEPOINT
                    packed.append(if (isPlaceholder) ' ' else cell.glyphString())
                    // The renderer advances by the cluster width of the chars packed here. Derive
                    // that width from the engine grid (a wide cell owns the spacer after it), not
                    // from WcWidth: the engine promotes VS16 emoji and demotes VS15 text, so the
                    // packed row must follow the same columns or everything after the glyph shifts.
                    coveredColumns += if (isPlaceholder) 1 else cellColumnWidth(row, c, limit)
                    styles[c] = encodeStyle(cell)
                    val url = cell.hyperlinkUrl
                    if (url != null) linkIds[c] = idForUrl(url)
                    underlineColors[c] = colorToInt(cell.underlineColor, false)
                    if (isPlaceholder) {
                        placeholderImageId[c] =
                            resolvePlaceholderImageId(cell.foregroundColor, cell.kittyPlaceholderInfo)
                        placeholderPlacementId[c] = resolvePlaceholderId(cell.underlineColor)
                        placeholderInfo[c] = cell.kittyPlaceholderInfo
                    }
                }
            }
        }
        // A row read short of the column count still displays blank columns. Pad until the packed
        // text covers every column, not until it has that many chars: a cluster can use several
        // chars for one column, and the renderer reads one char per column boundary.
        while (coveredColumns < cols) {
            packed.append(' ')
            coveredColumns++
        }
        val spaceUsed = packed.length
        val text = CharArray(maxOf(cols, spaceUsed)) { ' ' }
        for (i in 0 until spaceUsed) text[i] = packed[i]
        return RowSnapshot(
            text,
            styles,
            linkIds,
            underlineColors,
            placeholderImageId,
            placeholderPlacementId,
            placeholderInfo,
            spaceUsed,
        )
    }

    /**
     * Hashes the same cell data [snapshotRow] exposes to the renderer, so a change in glyph, style,
     * link or underline colour invalidates the row and nothing else does.
     */
    private fun rowFingerprint(externalRow: Int): Long {
        rowFingerprintComputations++
        val state = emulator.johNan.screenState.value
        val row = rowAt(state, externalRow)
        val cols = state.cols.coerceAtLeast(1)
        var hash = 1125899906842597L
        var packedChars = 0
        var coveredColumns = 0
        if (row != null) {
            val limit = minOf(cols, row.size)
            for (c in 0 until limit) {
                val cell = row[c]
                if (cell.isWideSpacer) continue
                // Hash the whole glyph, not the base char: two emoji share a leading surrogate and a
                // combining mark only lives in the extra cluster, so `char` alone would miss both.
                val isPlaceholder = cell.codepoint == KITTY_PLACEHOLDER_CODEPOINT
                hash = hash * 31 + cell.codepoint
                hash = hash * 31 + (cell.extraCluster?.hashCode() ?: 0)
                hash = hash * 31 + encodeStyle(cell)
                hash = hash * 31 + if (cell.overline) 1L else 0L
                hash = hash * 31 + colorToInt(cell.underlineColor, false)
                // `snapshotRow` gives an empty URL its own link id, so it must not hash like "none".
                hash = hash * 31 + (cell.hyperlinkUrl?.hashCode() ?: 0) + if (cell.hyperlinkUrl != null) 1 else 0
                if (isPlaceholder) {
                    hash = hash * 31 + cell.kittyPlaceholderInfo
                }
                // Mirror snapshotRow's packed char count: a cluster keeps all its code points
                // together and a wide glyph's spacer takes no slot.
                val clusterChars = if (cell.codepoint > 0xFFFF) 2 else 1
                packedChars += if (isPlaceholder) 1 else clusterChars + (cell.extraCluster?.length ?: 0)
                coveredColumns += if (isPlaceholder) 1 else cellColumnWidth(row, c, limit)
            }
        }
        // A short row pads by columns, the same way snapshotRow does.
        while (coveredColumns < cols) {
            packedChars++
            coveredColumns++
        }
        return hash * 31 + packedChars
    }

    private fun colorToInt(tc: TerminalColor, isBg: Boolean): Int {
        return when (tc) {
            is TerminalColor.Default -> if (isBg) TextStyle.COLOR_INDEX_BACKGROUND else TextStyle.COLOR_INDEX_FOREGROUND
            is TerminalColor.Standard -> tc.code
            is TerminalColor.Palette256 -> tc.code
            is TerminalColor.Rgb -> 0xff000000.toInt() or (tc.r shl 16) or (tc.g shl 8) or tc.b
        }
    }

    private fun encodeStyle(cell: TerminalCell): Long {
        val fg = colorToInt(cell.foregroundColor, false)
        val bg = colorToInt(cell.backgroundColor, true)
        var effect = 0
        if (cell.bold) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_BOLD
        if (cell.italic) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_ITALIC
        if (cell.underline) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_UNDERLINE
        if (cell.blink) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_BLINK
        if (cell.reverse) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_INVERSE
        if (cell.conceal) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_INVISIBLE
        if (cell.strikethrough) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_STRIKETHROUGH
        if (cell.dim) effect = effect or TextStyle.CHARACTER_ATTRIBUTE_DIM
        var style = TextStyle.encode(fg, bg, effect)
        val us = when (cell.underlineStyle) {
            JohNanUnderlineStyle.NONE -> TextStyle.UNDERLINE_STYLE_NONE
            JohNanUnderlineStyle.SINGLE -> TextStyle.UNDERLINE_STYLE_SINGLE
            JohNanUnderlineStyle.DOUBLE -> TextStyle.UNDERLINE_STYLE_DOUBLE
            JohNanUnderlineStyle.CURLY -> TextStyle.UNDERLINE_STYLE_CURLY
            JohNanUnderlineStyle.DOTTED -> TextStyle.UNDERLINE_STYLE_DOTTED
            JohNanUnderlineStyle.DASHED -> TextStyle.UNDERLINE_STYLE_DASHED
        }
        style = TextStyle.encodeUnderline(style, us)
        return style
    }
}
