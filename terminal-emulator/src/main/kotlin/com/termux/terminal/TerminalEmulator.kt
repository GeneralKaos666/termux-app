package com.termux.terminal

import com.generalkaos666.terminal.core.CursorShape
import com.generalkaos666.terminal.core.MouseTrackingMode
import com.generalkaos666.terminal.core.TerminalConfig
import com.generalkaos666.terminal.core.TerminalScreenState
import com.generalkaos666.terminal.core.TerminalEmulator as JohNanEmulator
import java.io.ByteArrayOutputStream
import java.lang.reflect.Field

/**
 * Compatibility facade over JohNan's terminal engine. Preserves the public API that
 * `:terminal-view` and `:app` depend on while delegating VT processing to JohNan.
 */
class TerminalEmulator(
    private val session: TerminalOutput,
    columns: Int,
    rows: Int,
    private var cellWidthPixels: Int,
    private var cellHeightPixels: Int,
    transcriptRows: Int?,
    var client: TerminalSessionClient?,
) {
    companion object {
        const val MOUSE_LEFT_BUTTON = 0
        const val MOUSE_LEFT_BUTTON_MOVED = 32
        const val MOUSE_WHEELUP_BUTTON = 64
        const val MOUSE_WHEELDOWN_BUTTON = 65
        const val UNICODE_REPLACEMENT_CHAR = 0xFFFD
        const val TERMINAL_TRANSCRIPT_ROWS_MIN = 100
        const val TERMINAL_TRANSCRIPT_ROWS_MAX = 50000
        const val DEFAULT_TERMINAL_TRANSCRIPT_ROWS = 2000
        const val TERMINAL_CURSOR_STYLE_BLOCK = 0
        const val TERMINAL_CURSOR_STYLE_UNDERLINE = 1
        const val TERMINAL_CURSOR_STYLE_BAR = 2
        const val TERMINAL_CURSOR_STYLE_HOLLOW_BLOCK = 3
        const val TERMINAL_CURSOR_STYLE_DOUBLE_UNDERLINE = 4
        const val TERMINAL_CURSOR_STYLE_HOLLOW_BAR = 5
        const val DEFAULT_TERMINAL_CURSOR_STYLE = TERMINAL_CURSOR_STYLE_BLOCK
        @JvmField
        val TERMINAL_CURSOR_STYLES_LIST = arrayOf(
            TERMINAL_CURSOR_STYLE_BLOCK,
            TERMINAL_CURSOR_STYLE_UNDERLINE,
            TERMINAL_CURSOR_STYLE_BAR,
            TERMINAL_CURSOR_STYLE_HOLLOW_BLOCK,
            TERMINAL_CURSOR_STYLE_DOUBLE_UNDERLINE,
            TERMINAL_CURSOR_STYLE_HOLLOW_BAR,
        )

        /** Preserves the companion getter compiled callers used before the field was restored. */
        fun getTERMINAL_CURSOR_STYLES_LIST(): Array<Int> = TERMINAL_CURSOR_STYLES_LIST

        internal fun normalizeTranscriptRows(value: Int?): Int =
            if (value == null || value !in TERMINAL_TRANSCRIPT_ROWS_MIN..TERMINAL_TRANSCRIPT_ROWS_MAX) {
                DEFAULT_TERMINAL_TRANSCRIPT_ROWS
            } else {
                value
            }

        /** OSC resets for the palette, foreground, background and cursor. */
        private const val COLOR_RESET_SEQUENCE =
            "\u001B]104\u001B\\\u001B]110\u001B\\\u001B]111\u001B\\\u001B]112\u001B\\"
    }

    internal val johNan: JohNanEmulator = JohNanEmulator(
        config = TerminalConfig(
            initialRows = rows,
            initialCols = columns,
            maxScrollback = normalizeTranscriptRows(transcriptRows),
            maxImageMemoryBytes = TerminalImageLimits.maxBytes.toInt(),
        ),
        // OSC 52 asks the host to set the clipboard. The payload is the text to copy, never input
        // for the child: writing it to the PTY would type it into the shell.
        onOsc52WriteRequested = { text, onConfirm ->
            session.onCopyTextToClipboard(text)
            onConfirm()
        },
        logCallback = null,
        onTerminalResponse = { text ->
            val b = text.toByteArray()
            session.write(b, 0, b.size)
        },
    )

    internal val maxScrollbackRows: Int = normalizeTranscriptRows(transcriptRows)
    private val pasteEscapeRegex = Regex("(\u001B|[\\u0080-\\u009F])")
    private val pasteNewlineRegex = Regex("\r?\n")

    /**
     * [reanchorRows] reflects into `ScreenBuffer` fields that terminal-core 1.3.x does not expose.
     * A different engine version may have moved them, so only 1.3.x uses the re-anchor; anything
     * else keeps JohNan's top-anchored resize instead of mutating a layout it does not understand.
     */
    private val reflectionReanchorSupported: Boolean by lazy {
        val supported = JohNanEmulator.TERMINAL_VERSION.startsWith("1.3.")
        if (!supported) {
            client?.logWarn(
                "TerminalEmulator",
                "terminal-core ${JohNanEmulator.TERMINAL_VERSION} is not 1.3.x; " +
                    "bottom-anchored row resize disabled until reanchorRows is re-verified",
            )
        }
        supported
    }

    /** Reflection warnings already logged, keyed by message so each drift is reported once. */
    private val loggedReflectionWarnings =
        java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * Terminal-core 1.3.x keeps its row storage and transcript in fields it does not expose.
     * Resolve them once per screen class: repeated reflection on every IME animation frame is
     * measurable, and a package rename must not retry (and fail) on every resize.
     */
    /**
     * The column count of an engine `TerminalRow`, read reflectively because the type is internal.
     * A row that was created before a column change can still sit in the transcript; re-anchoring
     * it into the live buffer makes the engine's next reflow read past its end.
     */
    internal fun rowColumnsOf(row: Any?): Int? {
        if (row == null) return null
        val rowClass = row.javaClass
        val method = cachedRowColumnsMethod?.takeIf { cachedRowColumnsClass === rowClass }
            ?: try {
                rowClass.getMethod("getCols").also {
                    cachedRowColumnsMethod = it
                    cachedRowColumnsClass = rowClass
                }
            } catch (_: Throwable) {
                return null
            }
        return try {
            method.invoke(row) as? Int
        } catch (_: Throwable) {
            null
        }
    }

    /** Whether [row] is safe to place in a buffer that is [columns] wide. */
    internal fun rowMatchesColumns(row: Any?, columns: Int): Boolean =
        rowColumnsOf(row) == columns

    @Volatile
    private var cachedRowColumnsMethod: java.lang.reflect.Method? = null

    @Volatile
    private var cachedRowColumnsClass: Class<*>? = null

    private class ScreenBufferFields(
        val buffer: Field,
        val scrollback: Field,
        val maxScrollback: Field?,
        val scrollbackVersion: Field?,
        val pendingWrap: Field?,
        val scrollTop: Field?,
        val scrollBottom: Field?,
        val savedCursorRow: Field?,
        val savedCursorCol: Field?,
    ) {
        companion object {
            @Volatile
            private var cached: Pair<Class<*>, ScreenBufferFields>? = null

            /** The first class whose lookup failed, so a drifted engine is not re-probed per resize. */
            @Volatile
            private var cachedFailureClass: Class<*>? = null

            /**
             * Returns the fields for [screenClass], or null when a previous lookup for that same
             * class failed. A first failure throws so the caller can log the cause.
             */
            fun forScreenClass(screenClass: Class<*>): ScreenBufferFields? {
                cached?.let { (cachedClass, fields) ->
                    if (cachedClass === screenClass) return fields
                }
                if (cachedFailureClass === screenClass) return null
                return try {
                    resolve(screenClass).also { cached = screenClass to it }
                } catch (t: Throwable) {
                    cachedFailureClass = screenClass
                    throw t
                }
            }

            private fun resolve(screenClass: Class<*>): ScreenBufferFields = ScreenBufferFields(
                buffer = screenClass.fieldOrNull("buffer")
                    ?: throw NoSuchFieldException("ScreenBuffer.buffer"),
                scrollback = screenClass.fieldOrNull("scrollback")
                    ?: throw NoSuchFieldException("ScreenBuffer.scrollback"),
                maxScrollback = screenClass.fieldOrNull("maxScrollback"),
                scrollbackVersion = screenClass.fieldOrNull("scrollbackVersion"),
                pendingWrap = screenClass.fieldOrNull("pendingWrap"),
                scrollTop = screenClass.fieldOrNull("scrollTop"),
                scrollBottom = screenClass.fieldOrNull("scrollBottom"),
                savedCursorRow = screenClass.fieldOrNull("savedCursorRow"),
                savedCursorCol = screenClass.fieldOrNull("savedCursorCol"),
            )

            private fun Class<*>.fieldOrNull(name: String): Field? =
                try {
                    getDeclaredField(name).apply { isAccessible = true }
                } catch (_: Throwable) {
                    null
                }
        }
    }

    /** Warns once per distinct reason, so a drifted engine cannot flood the log every resize. */
    private fun warnReflectionOnce(reason: String) {
        if (loggedReflectionWarnings.contains(reason)) return
        val currentClient = client ?: return
        currentClient.logWarn("TerminalEmulator", reason)
        loggedReflectionWarnings.add(reason)
    }

    private var mCursorStyle: Int = DEFAULT_TERMINAL_CURSOR_STYLE
    // Stored as the facade int, not CursorShape: an external-enum property on this class crashes
    // lint's Kotlin analysis (KaBasePropertyGetterSymbolPointer pointer already disposed).
    private var lastEngineCursorShape: Int? = null
    private var lastScrollbackVersion: Long = 0
    private var lastScrollbackSize: Int = 0
    private var lastGraphicsVersion: Long = 0
    private var lastWindowTitle: String? = null
    private var lastCursorVisible: Boolean = true
    /** Bells already reported, so a chunk that contains several still rings once. */
    private var lastBellCount: Long = 0
    private var autoScrollDisabled: Boolean = false
    private var cursorBlinkStateValue: Boolean = true
    private var cursorBlinkingEnabled: Boolean = false
    private var topRowValue: Int = 0
    private var scrollCounterValue: Int = 0
    var changeCounter: Long = 0
        private set

    init {
        johNan.setCellDimensionsPx(cellWidthPixels, cellHeightPixels)
        lastScrollbackVersion = johNan.getScreenBuffer().scrollbackVersion
        lastScrollbackSize = johNan.screenState.value.scrollback.size
        lastGraphicsVersion = johNan.getScreenBuffer().graphicsVersion
        lastCursorVisible = johNan.screenState.value.cursorVisible
        setCursorStyle()
    }

    @JvmField
    val mColors: TerminalColors = TerminalColors()

    val screen: TerminalBuffer = TerminalBuffer(this)

    @JvmField
    var mColumns: Int = columns

    @JvmField
    var mRows: Int = rows

    /** Preserves the getter callers compiled against the facade's property. */
    fun getMColumns(): Int = mColumns

    fun getMRows(): Int = mRows

    val cursorRow: Int get() = johNan.screenState.value.cursorRow
    val cursorCol: Int get() = johNan.screenState.value.cursorCol

    val cursorStyle: Int get() = mCursorStyle

    /** Re-applies the cursor style configured by the session client. */
    fun setCursorStyle() {
        setCursorStyle(client?.getTerminalCursorStyle())
    }

    fun setCursorStyle(style: Int?) {
        if (style == null || !TERMINAL_CURSOR_STYLES_LIST.contains(style)) {
            mCursorStyle = DEFAULT_TERMINAL_CURSOR_STYLE
        } else {
            mCursorStyle = style
        }
        // Force the next append to re-derive the shape, so an active engine override wins again.
        lastEngineCursorShape = null
    }

    /** Mirrors a DECSCUSR shape into the style the renderer draws. */
    private fun syncEngineCursorStyle(shape: CursorShape, overridden: Boolean) {
        val style = when (shape) {
            CursorShape.BLOCK -> TERMINAL_CURSOR_STYLE_BLOCK
            CursorShape.UNDERLINE -> TERMINAL_CURSOR_STYLE_UNDERLINE
            CursorShape.BEAM -> TERMINAL_CURSOR_STYLE_BAR
        }
        if (!overridden) {
            if (lastEngineCursorShape != null) {
                lastEngineCursorShape = null
                setCursorStyle()
            }
            return
        }
        if (style == lastEngineCursorShape) return
        lastEngineCursorShape = style
        mCursorStyle = style
    }

    // screen property already provides getScreen() JVM accessor.

    private var pendingColorReset: Boolean = false

    /** Tracks DECSTBM and cursor-up sequences across chunks for scrollback/cursor recovery. */
    private val scrollRegionScanner = ScrollRegionSequenceScanner()

    /**
     * Primary-screen cursor saved when a program enters the alternate screen. terminal-core has
     * one DECSC slot shared by both screens, so an alt-screen save (`CSI s`) would otherwise
     * replace the cursor to restore when the program exits. Kept here until the matching exit.
     */
    private var primaryCursorBeforeAlternate: IntArray? = null

    /** Primary-screen DECSC position to restore into the engine after an alternate-screen exit. */
    private var primarySavedCursorBeforeAlternate: IntArray? = null

    /** Trailing bytes of an escape sequence split across chunks; not fed until it completes. */
    private var pendingSequence = ByteArray(0)

    /** Direct parser access used while recovering scrollback rows from partial scroll regions. */
    private val engineParser: Any? by lazy {
        try {
            johNan.javaClass.getDeclaredField("ansiParser").apply { isAccessible = true }.get(johNan)
        } catch (t: Throwable) {
            warnReflectionOnce("Cannot reach the engine parser for scrollback recovery: $t")
            null
        }
    }

    private val engineProcessBytes: java.lang.reflect.Method? by lazy {
        try {
            engineParser?.javaClass?.getMethod("processBytes", ByteArray::class.java, Int::class.javaPrimitiveType)
        } catch (t: Throwable) {
            warnReflectionOnce("Cannot reach AnsiParser.processBytes for scrollback recovery: $t")
            null
        }
    }

    private var parserScratch = ByteArray(0)

    @Volatile
    private var cachedRowCopyMethod: java.lang.reflect.Method? = null

    @Volatile
    private var cachedRowCopyClass: Class<*>? = null

    private class SegmentSnapshot(
        val buffer: Array<*>,
        val refs: Array<Any?>,
        val copies: Array<Any>,
        val scrollbackVersion: Long,
    )

    /**
     * Feeds output chunks to the engine. A partial scroll region (top 0, bottom above the last
     * row, as `apt` uses for its progress line) scrolls rows out without the engine saving them in
     * scrollback. While such a region is active — or a chunk can enter one — feed the chunk in
     * small segments and copy each row the engine drops into scrollback.
     */
    private fun processOutput(buffer: ByteArray, length: Int) {
        val screen = johNan.getScreenBuffer()
        val fields = try {
            ScreenBufferFields.forScreenClass(screen.javaClass)
        } catch (t: Throwable) {
            warnReflectionOnce("Cannot read the screen buffer for scrollback recovery: $t")
            null
        }
        if (fields == null || length <= 0) {
            if (length > 0) johNan.processOutputSync(buffer, length)
            return
        }
        val input: ByteArray
        val inputLength: Int
        if (pendingSequence.isEmpty()) {
            input = buffer
            inputLength = length
        } else {
            inputLength = pendingSequence.size + length
            input = ByteArray(inputLength)
            System.arraycopy(pendingSequence, 0, input, 0, pendingSequence.size)
            System.arraycopy(buffer, 0, input, pendingSequence.size, length)
        }
        val scan = scrollRegionScanner.scan(input, inputLength)
        var feedLength = inputLength
        if (scan.pendingStart >= 0 &&
            inputLength - scan.pendingStart <= ScrollRegionSequenceScanner.MAX_PENDING_SEQUENCE
        ) {
            pendingSequence = input.copyOfRange(scan.pendingStart, inputLength)
            feedLength = scan.pendingStart
        } else {
            pendingSequence = ByteArray(0)
        }
        if (feedLength <= 0) return
        val partialRegionActive = isPartialTopScrollRegion(screen, fields)
        if (!partialRegionActive && scan.flags == 0 && !scan.hasAlternateSwitch) {
            johNan.processOutputSync(input, feedLength)
            return
        }
        val parser = engineParser
        val processBytes = engineProcessBytes
        val columns = screen.cols.coerceAtLeast(1)
        if (parser == null || processBytes == null || fields.scrollTop == null || fields.scrollBottom == null) {
            if (!scan.hasAlternateSwitch) {
                johNan.processOutputSync(input, feedLength)
                return
            }
            var offset = 0
            while (offset < feedLength) {
                val end = nextOutputSegmentEnd(input, offset, feedLength, columns)
                val segmentLength = end - offset
                val switchKind = ScrollRegionSequenceScanner.alternateScreenSwitch(input, offset, segmentLength)
                capturePrimaryCursorForAlternate(screen, fields, switchKind)
                johNan.processOutputSync(input.copyOfRange(offset, end), segmentLength)
                restorePrimaryCursorAfterAlternate(screen, fields, switchKind)
                offset = end
            }
            if (!johNan.synchronizedOutputEnabled) johNan.snapshotScreenState()
            return
        }
        var offset = 0
        while (offset < feedLength) {
            val end = nextOutputSegmentEnd(input, offset, feedLength, columns)
            val segmentLength = end - offset
            val switchKind = if (scan.hasAlternateSwitch) {
                ScrollRegionSequenceScanner.alternateScreenSwitch(input, offset, segmentLength)
            } else {
                ScrollRegionSequenceScanner.SWITCH_NONE
            }
            capturePrimaryCursorForAlternate(screen, fields, switchKind)
            val snapshotEligible = partialRegionActive || isPartialTopScrollRegion(screen, fields)
            val maxDroppedRows = if (snapshotEligible) {
                maxScrollUpRowsForSegment(input, offset, segmentLength)
            } else {
                0
            }
            val snapshot = if (maxDroppedRows > 0) {
                captureSegmentSnapshot(screen, fields, maxDroppedRows)
            } else {
                null
            }
            if (parserScratch.size < segmentLength + 8) parserScratch = ByteArray(segmentLength + 8)
            System.arraycopy(input, offset, parserScratch, 0, segmentLength)
            val segmentFeedLength = rewriteUpwardCursorMove(parserScratch, segmentLength, screen, fields)
            processBytes.invoke(parser, parserScratch, segmentFeedLength)
            recoverPartialScrollRow(screen, fields, snapshot, input, offset, segmentLength)
            restorePrimaryCursorAfterAlternate(screen, fields, switchKind)
            offset = end
        }
        // Match processOutputSync's state publication: synchronized output defers snapshots.
        if (!johNan.synchronizedOutputEnabled) johNan.snapshotScreenState()
    }

    /** Remembers the primary cursor before an alt-screen switch; the engine's shared DECSC slot clobbers it. */
    private fun capturePrimaryCursorForAlternate(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
        switchKind: Int,
    ) {
        if (switchKind != ScrollRegionSequenceScanner.SWITCH_ENTER) return
        if (screen.isUsingAlternateScreen()) return
        primaryCursorBeforeAlternate = intArrayOf(screen.cursorRow, screen.cursorCol)
        primarySavedCursorBeforeAlternate = readSavedCursor(screen, fields)
    }

    /** Restores the pre-alternate primary cursor and DECSC position after `?47/1047/1049l`. */
    private fun restorePrimaryCursorAfterAlternate(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
        switchKind: Int,
    ) {
        if (switchKind != ScrollRegionSequenceScanner.SWITCH_EXIT) return
        val cursor = primaryCursorBeforeAlternate ?: return
        screen.setCursorPosition(cursor[0], cursor[1], false)
        primarySavedCursorBeforeAlternate?.let { writeSavedCursor(screen, fields, it) }
        primaryCursorBeforeAlternate = null
        primarySavedCursorBeforeAlternate = null
    }

    private fun readSavedCursor(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
    ): IntArray? {
        val rowField = fields.savedCursorRow ?: return null
        val colField = fields.savedCursorCol ?: return null
        return try {
            intArrayOf(rowField.getInt(screen), colField.getInt(screen))
        } catch (_: Throwable) {
            null
        }
    }

    private fun writeSavedCursor(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
        cursor: IntArray,
    ) {
        try {
            fields.savedCursorRow?.setInt(screen, cursor[0])
            fields.savedCursorCol?.setInt(screen, cursor[1])
        } catch (_: Throwable) {
            // The live cursor is already restored; only a later DECRC on primary may differ.
        }
    }

    private fun isPartialTopScrollRegion(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
    ): Boolean {
        if (screen.isUsingAlternateScreen()) return false
        val top = fields.scrollTop ?: return false
        val bottom = fields.scrollBottom ?: return false
        return try {
            top.getInt(screen) == 0 && bottom.getInt(screen) < screen.rows - 1
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Clamps a CUU/CPL/VPB count so the engine never scrolls down at the top margin. terminal-core
     * calls scrollDown() when cursorUp crosses the top margin, which loses the bottom row; VT
     * cursor-up stops at the margin.
     */
    private fun rewriteUpwardCursorMove(
        bytes: ByteArray,
        length: Int,
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
    ): Int {
        if (length < 3 || bytes[0] != 0x1B.toByte() || bytes[1] != '['.code.toByte()) return length
        val final = bytes[length - 1].toInt() and 0xFF
        if (final != 'A'.code && final != 'F'.code && final != 'k'.code) return length
        for (i in 2 until length - 1) {
            val b = bytes[i].toInt() and 0xFF
            if (b !in '0'.code..'9'.code) return length
        }
        val count = if (length == 3) {
            1
        } else {
            var value = 0
            for (i in 2 until length - 1) {
                val digit = (bytes[i].toInt() and 0xFF) - '0'.code
                value = if (value > (Int.MAX_VALUE - digit) / 10) Int.MAX_VALUE else value * 10 + digit
            }
            value
        }
        if (count == 0) return length
        val top = try {
            fields.scrollTop?.getInt(screen)
        } catch (_: Throwable) {
            null
        } ?: return length
        val cursorRow = screen.cursorRow
        if (cursorRow < top) return length
        val maxUp = cursorRow - top
        if (count <= maxUp) return length
        val replacement = "\u001B[$maxUp${final.toChar()}"
        for (i in replacement.indices) bytes[i] = replacement[i].code.toByte()
        return replacement.length
    }

    /** Splits one chunk into pieces that can scroll a partial region at most once per line/control. */
    private fun nextOutputSegmentEnd(bytes: ByteArray, start: Int, length: Int, maxBytes: Int): Int {
        if (bytes[start] == '\n'.code.toByte()) return start + 1
        if (bytes[start] == 0x1B.toByte()) {
            val limit = minOf(length, start + maxOf(maxBytes.coerceAtLeast(1), 64))
            if (start + 1 >= limit) return start + 1
            val kind = bytes[start + 1].toInt() and 0xFF
            if (kind == '['.code || kind == ']'.code || kind == 'P'.code || kind == '^'.code || kind == '_'.code) {
                var i = start + 2
                while (i < limit) {
                    val b = bytes[i].toInt() and 0xFF
                    if (kind == '['.code && b in 0x40..0x7E) return i + 1
                    if (kind == ']'.code && b == 0x07) return i + 1
                    if (kind != '['.code && b == 0x1B && i + 1 < limit && bytes[i + 1] == '\\'.code.toByte()) {
                        return i + 2
                    }
                    i++
                }
                return limit
            }
            return minOf(limit, start + 2)
        }
        val first = bytes[start].toInt() and 0xFF
        if (first < 0x20 || first == 0x7F) return start + 1
        val limit = minOf(length, start + maxBytes.coerceAtLeast(1))
        var end = start
        while (end < limit) {
            val b = bytes[end].toInt() and 0xFF
            if (end > start && (b < 0x20 || b == 0x7F || b == 0x1B)) break
            end++
        }
        return end.coerceAtLeast(start + 1)
    }

    /**
     * Upper bound on rows a segment can drop through a partial-region scrollUp. Used to copy
     * the rows before the engine clears and recycles them; zero means no scrollback row is needed.
     */
    private fun maxScrollUpRowsForSegment(bytes: ByteArray, start: Int, length: Int): Int {
        if (length <= 0) return 0
        val first = bytes[start].toInt() and 0xFF
        if (first == '\n'.code) return 1
        if (first == 0x1B) {
            if (length < 2) return 0
            val kind = bytes[start + 1].toInt() and 0xFF
            if (kind == 'D'.code || kind == 'E'.code) return 1
            if (kind != '['.code || length < 3) return 0
            val final = bytes[start + length - 1].toInt() and 0xFF
            if (final != 'S'.code) return 0
            var value = 0
            var digits = false
            for (i in start + 2 until start + length - 1) {
                val b = bytes[i].toInt() and 0xFF
                if (b !in '0'.code..'9'.code) break
                digits = true
                val digit = b - '0'.code
                value = if (value > (Int.MAX_VALUE - digit) / 10) Int.MAX_VALUE else value * 10 + digit
            }
            if (!digits) return 1
            return if (value <= 0) 1 else value
        }
        if (first < 0x20 || first == 0x7F) return 1
        return 1
    }

    private fun captureSegmentSnapshot(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
        maxDroppedRows: Int,
    ): SegmentSnapshot? {
        if (screen.isUsingAlternateScreen()) return null
        val buffer = try {
            fields.buffer.get(screen) as? Array<*>
        } catch (_: Throwable) {
            null
        } ?: return null
        if (buffer.isEmpty()) return null
        val copyCount = minOf(maxDroppedRows.coerceAtLeast(1), buffer.size)
        val copies = ArrayList<Any>(copyCount)
        for (i in 0 until copyCount) {
            val row = buffer[i] ?: return null
            val copy = copyRow(row) ?: return null
            copies.add(copy)
        }
        val refs = Array(buffer.size) { buffer[it] }
        val version = try {
            fields.scrollbackVersion?.getLong(screen) ?: 0L
        } catch (_: Throwable) {
            0L
        }
        return SegmentSnapshot(buffer, refs, copies.toTypedArray(), version)
    }

    private fun copyRow(row: Any): Any? {
        return try {
            val rowClass = row.javaClass
            val method = if (cachedRowCopyClass === rowClass) {
                cachedRowCopyMethod
            } else {
                rowClass.getMethod("copy").also {
                    cachedRowCopyMethod = it
                    cachedRowCopyClass = rowClass
                }
            } ?: return null
            method.invoke(row)
        } catch (t: Throwable) {
            warnReflectionOnce("Cannot copy an engine row for scrollback: $t")
            null
        }
    }

    /**
     * Pushes the rows a partial-region scrollUp dropped into scrollback. The engine rotates the
     * region's row references and clears the recycled rows, so identity rotation identifies both
     * the scroll count and the region; scrollDown or a full-screen scroll (which already saved
     * its rows) never matches.
     */
    private fun recoverPartialScrollRow(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        fields: ScreenBufferFields,
        snapshot: SegmentSnapshot?,
        chunk: ByteArray,
        segmentOffset: Int,
        segmentLength: Int,
    ) {
        if (snapshot == null || screen.isUsingAlternateScreen()) return
        if (isDeleteLinesSequence(chunk, segmentOffset, segmentLength)) return
        val after = try {
            fields.buffer.get(screen) as? Array<*>
        } catch (_: Throwable) {
            null
        } ?: return
        if (after !== snapshot.buffer) return
        val versionField = fields.scrollbackVersion ?: return
        val version = try {
            versionField.getLong(screen)
        } catch (_: Throwable) {
            return
        }
        if (version != snapshot.scrollbackVersion) return
        val rows = minOf(after.size, snapshot.refs.size)
        val maxShift = minOf(snapshot.copies.size, rows - 1)
        var shift = 0
        search@ for (candidate in 1..maxShift) {
            for (regionRows in candidate + 1..rows) {
                val rotationStart = regionRows - candidate
                if (after[rotationStart] !== snapshot.refs[0]) continue
                var matches = true
                for (i in 0 until rotationStart) {
                    if (after[i] !== snapshot.refs[i + candidate]) {
                        matches = false
                        break
                    }
                }
                if (!matches) continue
                for (j in 1 until candidate) {
                    if (after[rotationStart + j] !== snapshot.refs[j]) {
                        matches = false
                        break
                    }
                }
                if (!matches) continue
                if (regionRows == 2) {
                    // A two-row region rotates to the same references for scrollUp and scrollDown;
                    // the dropped top row is blanked by scrollUp, while scrollDown keeps its text.
                    val topWasBlank = try {
                        isBlankRow(snapshot.copies[0])
                    } catch (_: Throwable) {
                        true
                    }
                    val topNowBlank = try {
                        isBlankRow(after[1]!!)
                    } catch (_: Throwable) {
                        false
                    }
                    if (topWasBlank || !topNowBlank) continue
                }
                shift = candidate
                break@search
            }
        }
        if (shift == 0) return
        @Suppress("UNCHECKED_CAST")
        val scrollback = try {
            fields.scrollback.get(screen) as? ArrayDeque<Any?>
        } catch (_: Throwable) {
            null
        } ?: return
        val maxScrollback = try {
            fields.maxScrollback?.getInt(screen) ?: maxScrollbackRows
        } catch (_: Throwable) {
            maxScrollbackRows
        }
        if (maxScrollback <= 0) return
        for (i in 0 until shift) {
            if (scrollback.size >= maxScrollback) scrollback.removeFirst()
            scrollback.addLast(snapshot.copies[i])
        }
        try {
            versionField.setLong(screen, version + shift)
        } catch (_: Throwable) {
            // The rows are already in scrollback; only the engine's snapshot cache lags.
        }
    }

    private fun isDeleteLinesSequence(bytes: ByteArray, start: Int, length: Int): Boolean {
        if (length < 3 || bytes[start] != 0x1B.toByte() || bytes[start + 1] != '['.code.toByte()) {
            return false
        }
        val last = bytes[start + length - 1]
        if (last != 'M'.code.toByte()) return false
        for (i in start + 2 until start + length - 1) {
            val b = bytes[i].toInt() and 0xFF
            if (b !in 0x20..0x3F && b !in '0'.code..'9'.code && b != ';'.code) return false
        }
        return true
    }

    /**
     * Whether the engine still holds dynamic palette, foreground, background, or cursor
     * overrides. A reset injected while the parser was mid-escape can leave these behind.
     */
    private fun overridesRemain(): Boolean {
        val state = johNan.screenState.value
        return state.dynamicPaletteOverrides.isNotEmpty() ||
            state.dynamicForegroundRgb != null ||
            state.dynamicBackgroundRgb != null ||
            state.dynamicCursorRgb != null
    }

    /**
     * Feeds the OSC reset sequence into the engine parser. Only safe at a parser boundary: if
     * the parser is mid-escape, the bytes can be absorbed or misinterpreted. Returns true once
     * the engine holds no overrides.
     */
    private fun flushColorReset(): Boolean {
        val bytes = COLOR_RESET_SEQUENCE.toByteArray()
        johNan.processOutputSync(bytes, bytes.size)
        return !overridesRemain()
    }

    fun append(buffer: ByteArray, length: Int) {
        if (pendingColorReset && pendingSequence.isEmpty()) flushColorReset()
        processOutput(buffer, length)
        // The chunk may have completed the sequence that swallowed the reload's reset; retry
        // now that the parser is back at a boundary. A reset can still be swallowed if the
        // chunk itself ends mid-escape, in which case the flag stays set for the next chunk.
        if (pendingColorReset && pendingSequence.isEmpty() && flushColorReset()) {
            pendingColorReset = false
        }
        syncWindowTitle()
        syncBell()
        val state = johNan.screenState.value
        syncEngineCursorStyle(state.cursorShape, state.cursorShapeOverridden)
        syncCursorVisibility(state)
        if (syncColors(state)) {
            mColors.bumpChangeCounter()
            session.onColorsChanged()
        }
        syncScrollCounters()
        syncGraphicsVersion()
    }

    /** Compatibility shim: feeds one Unicode code point to the engine through UTF-8 bytes. */
    fun processCodePoint(b: Int) {
        val bytes = String(Character.toChars(b)).toByteArray(Charsets.UTF_8)
        append(bytes, bytes.size)
    }

    /** Compatibility shim: emits the DEC private mode set/reset sequence for [externalBit]. */
    fun doDecSetOrReset(setting: Boolean, externalBit: Int) {
        val sequence = "\u001B[?$externalBit${if (setting) 'h' else 'l'}"
        val bytes = sequence.toByteArray(Charsets.UTF_8)
        append(bytes, bytes.size)
    }

    /** Compatibility no-op: DCS type state now lives inside terminal-core. */
    fun clearDcsTypeVariables() {
        // Kept for legacy callers; the engine clears its DCS state when a sequence ends.
    }

    /** Compatibility no-op: APC type state now lives inside terminal-core. */
    fun clearApcTypeVariables() {
        // Kept for legacy callers; the engine clears its APC state when a sequence ends.
    }

    /** Compatibility no-op: OSC type state now lives inside terminal-core. */
    fun clearOscTypeVariables() {
        // Kept for legacy callers; the engine clears its OSC state when a sequence ends.
    }

    /**
     * Reports a BEL to the session. The engine bumps its counter on every bell it does not ignore,
     * so a counter delta is the only signal available without a coroutine scope of our own.
     */
    private fun syncBell() {
        val count = johNan.bellCount
        if (count == lastBellCount) return
        lastBellCount = count
        session.onBell()
    }

    /**
     * Reports an OSC window title to the session so the tab and window can follow it. Only a real
     * change is reported, and the field is updated first so a re-entrant [append] cannot repeat it.
     */
    private fun syncWindowTitle() {
        val title = johNan.windowTitle.value
        if (title == lastWindowTitle) return
        val oldTitle = lastWindowTitle
        lastWindowTitle = title
        session.titleChanged(oldTitle, title)
    }

    /**
     * A chunk written to the PTY is not a scroll. JohNan bumps `scrollbackVersion` once per line that
     * leaves the screen, so only that delta moves [scrollCounter]; a counter jump forces a full repaint.
     */
    private fun syncScrollCounters() {
        val state = johNan.screenState.value
        val version = johNan.getScreenBuffer().scrollbackVersion
        val size = state.scrollback.size
        val scrolled = version - lastScrollbackVersion
        // CSI 3 J bumps scrollbackVersion while clearing the transcript; the size drops, so that
        // bump must repaint but must not move the viewport or the selection cursors.
        val transcriptCleared = size < lastScrollbackSize
        lastScrollbackVersion = version
        lastScrollbackSize = size
        if (scrolled > 0) {
            if (!transcriptCleared) scrollCounterValue += scrolled.toInt()
            changeCounter++
        }
    }

    /** A placement, image or deletion changes no cell, so its version must force a full repaint. */
    private fun syncGraphicsVersion() {
        val version = johNan.getScreenBuffer().graphicsVersion
        if (version == lastGraphicsVersion) return
        lastGraphicsVersion = version
        changeCounter++
    }

    fun reset() {
        pendingColorReset = false
        pendingSequence = ByteArray(0)
        primaryCursorBeforeAlternate = null
        primarySavedCursorBeforeAlternate = null
        johNan.resetSync()
        mColumns = johNan.getScreenBuffer().cols
        mRows = johNan.getScreenBuffer().rows
        // The engine's resetSync leaves a hidden-cursor flag set; the old engine reset showed the
        // cursor again, so restore it before the color reset snapshots the fresh screen state.
        johNan.getScreenBuffer().cursorVisible = true
        // The engine keeps OSC 4/10/11/12 overrides across resetSync(); clear them through the
        // parser so a program's palette cannot come back with the next output chunk.
        val bytes = COLOR_RESET_SEQUENCE.toByteArray()
        johNan.processOutputSync(bytes, bytes.size)
        mColors.reset()
        mCursorStyle = DEFAULT_TERMINAL_CURSOR_STYLE
        lastEngineCursorShape = null
        setCursorStyle()
        lastScrollbackVersion = johNan.getScreenBuffer().scrollbackVersion
        lastScrollbackSize = johNan.screenState.value.scrollback.size
        lastGraphicsVersion = johNan.getScreenBuffer().graphicsVersion
        syncCursorVisibility(johNan.screenState.value)
        changeCounter++
        session.onColorsChanged()
    }

    /** Reports a cursor show/hide change to the client exactly once per transition. */
    private fun syncCursorVisibility(state: TerminalScreenState) {
        val visible = state.cursorVisible
        if (visible == lastCursorVisible) return
        lastCursorVisible = visible
        client?.onTerminalCursorStateChange(visible)
    }

    /**
     * Re-applies a reloaded color scheme. The engine keeps its own OSC overrides, so they are
     * cleared through its parser first; otherwise the next output chunk would resurrect colors the
     * user just replaced. Notifies exactly once, even if the projection changed nothing.
     */
    fun reloadColorScheme() {
        flushColorReset()
        mColors.reset()
        val state = johNan.screenState.value
        val overridesRemain = overridesRemain()
        if (overridesRemain) {
            // A future engine that stops honoring these OSC codes must not silently re-apply the
            // colors the user just replaced. Keep the scheme and leave the mismatch visible in logs.
            client?.logWarn(
                "TerminalEmulator",
                "Color resets left engine overrides in place; deferring reset to the next parser boundary",
            )
        } else if (syncColors(state)) {
            mColors.bumpChangeCounter()
        }
        pendingColorReset = overridesRemain
        session.onColorsChanged()
    }

    /**
     * Projects engine color state onto [TerminalColors]: an override wins, otherwise the scheme
     * default applies. Unlike the old incremental mirror, this restores defaults when the engine
     * drops an override (`OSC 104/110/111/112`), and it is what lets a scheme change reach every
     * session on its next output chunk. Returns whether any entry changed; callers own the counter
     * and the callback so one output chunk notifies at most once.
     */
    private fun syncColors(state: TerminalScreenState): Boolean {
        var changed = false
        for (i in 0 until TextStyle.COLOR_INDEX_FOREGROUND) {
            val rgb = state.dynamicPaletteOverrides[i]
            val desired = if (rgb != null) {
                0xff000000.toInt() or rgb
            } else {
                TerminalColors.COLOR_SCHEME.mDefaultColors[i]
            }
            if (mColors.mCurrentColors[i] != desired) {
                mColors.mCurrentColors[i] = desired
                changed = true
            }
        }
        changed = applySpecialColor(state.dynamicForegroundRgb, TextStyle.COLOR_INDEX_FOREGROUND) or changed
        changed = applySpecialColor(state.dynamicBackgroundRgb, TextStyle.COLOR_INDEX_BACKGROUND) or changed
        changed = applySpecialColor(state.dynamicCursorRgb, TextStyle.COLOR_INDEX_CURSOR) or changed
        return changed
    }

    private fun applySpecialColor(rgb: Int?, index: Int): Boolean {
        val desired = if (rgb != null) {
            0xff000000.toInt() or rgb
        } else {
            TerminalColors.COLOR_SCHEME.mDefaultColors[index]
        }
        if (mColors.mCurrentColors[index] == desired) return false
        mColors.mCurrentColors[index] = desired
        return true
    }

    fun resize(columns: Int, rows: Int, cellWidthPixels: Int, cellHeightPixels: Int) {
        val oldRows = mRows
        val oldColumns = mColumns
        val oldCursorRow = cursorRow
        val screen = johNan.getScreenBuffer()
        val onAlternateScreen = screen.isUsingAlternateScreen()
        val oldBuffer = if (!onAlternateScreen && rows != oldRows && columns == oldColumns) {
            captureBuffer(screen)
        } else {
            null
        }
        // A column reflow drops the trailing blank cursor row from its logical lines. Detect that
        // case before the engine reshapes the primary buffer so it can be anchored back afterwards.
        val oldCursorBelowContent = !onAlternateScreen && columns != oldColumns &&
            cursorIsBelowContent(captureBuffer(screen), oldCursorRow)
        // The engine resets pendingWrap on every resize. A cursor still at the right margin must
        // keep the pending wrap or the next glyph overwrites the last cell of the row.
        val oldPendingWrap = try {
            ScreenBufferFields.forScreenClass(screen.javaClass)?.pendingWrap?.getBoolean(screen) == true
        } catch (_: Throwable) {
            false
        }
        this.cellWidthPixels = cellWidthPixels
        this.cellHeightPixels = cellHeightPixels
        johNan.resizeSync(rows, columns)
        mColumns = johNan.getScreenBuffer().cols
        mRows = johNan.getScreenBuffer().rows
        johNan.setCellDimensionsPx(cellWidthPixels, cellHeightPixels)
        if (oldBuffer != null && rows != oldRows) {
            reanchorRows(screen, oldBuffer, oldRows, rows, oldCursorRow)
        }
        if (oldCursorBelowContent) {
            fitCursorBelowReflowedContent(screen, rows, columns)
        }
        if (oldPendingWrap && columns > 0 && screen.cursorCol == columns - 1) {
            try {
                ScreenBufferFields.forScreenClass(screen.javaClass)?.pendingWrap?.setBoolean(screen, true)
            } catch (_: Throwable) {
                // The next wrap is only lost on engines without the field; content is still intact.
            }
        }
        // Closing the soft keyboard should leave the live screen visible at the bottom.
        if (rows > oldRows) topRowValue = 0
        // Publish the resized buffer even when synchronized output deferred the redraw.
        johNan.snapshotScreenState()
        // Resize may reshuffle the transcript; never count that as output scrolling.
        lastScrollbackVersion = screen.scrollbackVersion
        lastScrollbackSize = johNan.screenState.value.scrollback.size
        lastGraphicsVersion = screen.graphicsVersion
        changeCounter++
    }

    /** Whether [oldCursorRow] sits below every non-empty row in the pre-resize buffer. */
    private fun cursorIsBelowContent(oldBuffer: Array<Any?>?, oldCursorRow: Int): Boolean {
        if (oldBuffer == null) return false
        for (i in oldBuffer.indices.reversed()) {
            val row = oldBuffer.getOrNull(i) ?: continue
            if (!isBlankRow(row)) return oldCursorRow > i
        }
        return true
    }

    /**
     * JohNan's column reflow lays wrapped content into every row of the new screen and clamps the
     * cursor onto the bottom content row when it was below the content before the resize. Move the
     * top reflowed row into the transcript and clear the bottom row so the cursor keeps its own
     * blank line; otherwise the shell's next prompt overwrites the last output row.
     */
    @Suppress("UNCHECKED_CAST")
    private fun fitCursorBelowReflowedContent(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        rows: Int,
        columns: Int,
    ) {
        if (rows <= 0 || columns <= 0) return
        try {
            val fields = ScreenBufferFields.forScreenClass(screen.javaClass) ?: return
            val buffer = fields.buffer.get(screen) as Array<Any?>
            val cursor = screen.cursorRow
            if (cursor != rows - 1) return
            val bottom = buffer.getOrNull(rows - 1) ?: return
            if (isBlankRow(bottom)) return
            val scrollback = fields.scrollback.get(screen) as ArrayDeque<Any?>
            val maxScrollback = try {
                fields.maxScrollback?.getInt(screen) ?: maxScrollbackRows
            } catch (_: Throwable) {
                maxScrollbackRows
            }
            val top = buffer[0]
            if (rowMatchesColumns(top, columns)) {
                if (maxScrollback > 0) {
                    if (scrollback.size >= maxScrollback) scrollback.removeFirst()
                    scrollback.addLast(top)
                }
            }
            for (i in 0 until rows - 1) buffer[i] = buffer[i + 1]
            buffer[rows - 1] = newBlankRow(bottom, columns)
            screen.setCursorPosition(rows - 1, screen.cursorCol.coerceIn(0, columns - 1))
            try {
                fields.scrollbackVersion?.let { it.setLong(screen, it.getLong(screen) + 1) }
            } catch (_: Throwable) {
            }
            johNan.snapshotScreenState()
        } catch (t: Throwable) {
            warnReflectionOnce(
                "Cannot reserve the cursor row after column reflow on ${screen.javaClass.simpleName}: $t",
            )
        }
    }

    @Volatile
    private var blankRowConstructor: java.lang.reflect.Constructor<*>? = null

    @Volatile
    private var blankRowConstructorClass: Class<*>? = null

    /** Creates an empty `TerminalRow` of [columns] cells using the engine row class. */
    private fun newBlankRow(sample: Any, columns: Int): Any? {
        val rowClass = sample.javaClass
        val constructor = if (blankRowConstructorClass === rowClass) {
            blankRowConstructor
        } else {
            rowClass.getConstructor(Int::class.javaPrimitiveType).also {
                blankRowConstructor = it
                blankRowConstructorClass = rowClass
            }
        } ?: throw NoSuchMethodException("${rowClass.simpleName}(int)")
        return constructor.newInstance(columns)
    }

    @Suppress("UNCHECKED_CAST")
    private fun captureBuffer(screen: com.generalkaos666.terminal.core.ScreenBuffer): Array<Any?>? {
        if (!reflectionReanchorSupported) return null
        return try {
            ScreenBufferFields.forScreenClass(screen.javaClass)?.buffer?.get(screen) as Array<Any?>?
        } catch (t: Throwable) {
            warnReflectionOnce(
                "Cannot read the resize buffer on ${screen.javaClass.simpleName}; " +
                    "falling back to top-anchored resize: $t",
            )
            null
        }
    }

    /**
     * JohNan's `ScreenBuffer.resize` is top-anchored: it keeps the top rows and discards or blanks
     * the rest. The old Termux buffer was bottom-anchored, moving rows between the screen and the
     * transcript so the prompt stayed at the bottom. Mirror that by moving rows across the
     * scrollback boundary after the resize. Reflection is contained here because terminal-core
     * 1.3.x has no public API for this, and the dependency version is pinned.
     */
    private fun reanchorRows(
        screen: com.generalkaos666.terminal.core.ScreenBuffer,
        oldBuffer: Array<Any?>,
        oldRows: Int,
        newRows: Int,
        oldCursorRow: Int,
    ) {
        if (!reflectionReanchorSupported) return
        try {
            val fields = ScreenBufferFields.forScreenClass(screen.javaClass) ?: return
            @Suppress("UNCHECKED_CAST")
            val buffer = fields.buffer.get(screen) as Array<Any?>
            @Suppress("UNCHECKED_CAST")
            val scrollback = fields.scrollback.get(screen) as ArrayDeque<Any?>
            val maxScrollback = try {
                fields.maxScrollback?.getInt(screen) ?: maxScrollbackRows
            } catch (_: Throwable) {
                maxScrollbackRows
            }
            val currentCols = screen.cols

            if (newRows < oldRows) {
                // Drop only the contiguous blank rows at the bottom below the cursor before moving
                // content into the transcript, so the prompt stays visible instead of being scrolled
                // away by empty space. A non-blank row below the cursor must never be discarded,
                // even when blank rows sit above it.
                var shift = oldRows - newRows
                for (i in oldRows - 1 downTo 1) {
                    if (oldCursorRow >= i) break
                    val row = oldBuffer.getOrNull(i) ?: continue
                    // buffer holds TerminalRow instances, not cell arrays: a row is blank when it
                    // has no non-default cells. Casting to Array<TerminalCell> threw here and
                    // silently fell back to the top-anchored resize (the prompt survived, the
                    // motd bar above it did not).
                    if (!isBlankRow(row)) break
                    shift--
                    if (shift == 0) break
                }
                if (maxScrollback > 0) {
                    for (i in 0 until shift) {
                        val row = oldBuffer.getOrNull(i) ?: continue
                        if (!rowMatchesColumns(row, currentCols)) continue
                        if (scrollback.size >= maxScrollback) scrollback.removeFirst()
                        scrollback.addLast(row)
                    }
                }
                for (i in 0 until newRows) {
                    val row = oldBuffer.getOrNull(shift + i)
                    buffer[i] = if (rowMatchesColumns(row, currentCols)) row!! else buffer[i]
                }
                screen.setCursorPosition((oldCursorRow - shift).coerceIn(0, newRows - 1), screen.cursorCol)
            } else {
                val delta = newRows - oldRows
                // Only rows that actually exist in the transcript can be revealed; the rest of the
                // grown area stays blank below the old screen.
                val revealed = revealTranscriptRows(scrollback, delta) { rowMatchesColumns(it, currentCols) }
                val actual = revealed.size
                for (i in 0 until actual) {
                    buffer[i] = revealed[i]
                }
                for (i in 0 until oldRows) {
                    val row = oldBuffer.getOrNull(i)
                    buffer[actual + i] = if (rowMatchesColumns(row, currentCols)) row!! else buffer[actual + i]
                }
                screen.setCursorPosition((oldCursorRow + actual).coerceIn(0, newRows - 1), screen.cursorCol)
            }

            try {
                fields.scrollbackVersion?.let { it.setLong(screen, it.getLong(screen) + 1) }
            } catch (_: Throwable) {
            }
            johNan.snapshotScreenState()
        } catch (t: Throwable) {
            // Never let a package-private layout change break resizing; fall back to JohNan's
            // top-anchored result.
            warnReflectionOnce(
                "Cannot re-anchor the resized rows on ${screen.javaClass.simpleName}; " +
                    "falling back to top-anchored resize: $t",
            )
        }
    }

    @Volatile
    private var blankRowClass: Class<*>? = null

    @Volatile
    private var blankRowMethod: java.lang.reflect.Method? = null

    /**
     * Whether a `ScreenBuffer.buffer` entry holds no cells. `TerminalRow` is internal to
     * terminal-core, so the public `getNonDefaultCells()` getter is resolved reflectively; the
     * lookup is cached per row class because it runs on every IME row resize.
     */
    private fun isBlankRow(row: Any): Boolean {
        val rowClass = row.javaClass
        val method = if (blankRowClass === rowClass) {
            blankRowMethod
        } else {
            rowClass.getMethod("getNonDefaultCells").also {
                blankRowMethod = it
                blankRowClass = rowClass
            }
        } ?: throw NoSuchMethodException("${rowClass.simpleName}.getNonDefaultCells")
        return method.invoke(row) as Int == 0
    }

    fun getTitle(): String? = johNan.windowTitle.value

    fun updateTerminalSessionClient(client: TerminalSessionClient?) {
        this.client = client
        setCursorStyle()
    }

    val isMouseTrackingActive: Boolean
        get() = johNan.screenState.value.mouseTrackingMode != com.generalkaos666.terminal.core.MouseTrackingMode.None

    val isCursorKeysApplicationMode: Boolean get() = johNan.applicationCursorKeysEnabled
    val isKeypadApplicationMode: Boolean get() = johNan.applicationKeypadModeEnabled

    fun sendFocusEvent(focusGained: Boolean) {
        if (!johNan.screenState.value.focusReportingEnabled) return
        val msg = if (focusGained) "\u001B[I" else "\u001B[O"
        val b = msg.toByteArray()
        session.write(b, 0, b.size)
    }

    val isReverseVideo: Boolean get() = johNan.invertScreenColors
    val isCursorEnabled: Boolean get() = johNan.screenState.value.cursorVisible
    fun shouldCursorBeVisible(): Boolean =
        johNan.screenState.value.cursorVisible && (!cursorBlinkingEnabled || cursorBlinkStateValue)

    val isAlternateBufferActive: Boolean get() = johNan.getScreenBuffer().isUsingAlternateScreen()

    val isAutoScrollDisabled: Boolean get() = autoScrollDisabled
    fun toggleAutoScrollDisabled() { autoScrollDisabled = !autoScrollDisabled }

    val topRow: Int get() = topRowValue
    fun setTopRow(value: Int) { topRowValue = value }

    val scrollCounter: Int get() = scrollCounterValue
    fun clearScrollCounter() { scrollCounterValue = 0 }

    fun setCursorBlinkState(state: Boolean) {
        cursorBlinkStateValue = state
    }

    fun setCursorBlinkingEnabled(enabled: Boolean) {
        cursorBlinkingEnabled = enabled
    }

    fun paste(text: String) {
        var t = text.replace(pasteEscapeRegex, "")
        t = t.replace(pasteNewlineRegex, "\r")
        val bracketed = johNan.screenState.value.bracketedPasteModeEnabled
        val out = ByteArrayOutputStream()
        if (bracketed) {
            val prefix = "\u001B[200~".toByteArray()
            out.write(prefix, 0, prefix.size)
        }
        val body = t.toByteArray()
        out.write(body, 0, body.size)
        if (bracketed) {
            val suffix = "\u001B[201~".toByteArray()
            out.write(suffix, 0, suffix.size)
        }
        val bytes = out.toByteArray()
        session.write(bytes, 0, bytes.size)
    }

    fun sendMouseEvent(mouseButton: Int, column: Int, row: Int, pressed: Boolean) {
        val state = johNan.screenState.value
        if (state.mouseTrackingMode == com.generalkaos666.terminal.core.MouseTrackingMode.None) return
        var col = column.coerceIn(1, mColumns)
        var r = row.coerceIn(1, mRows)
        if (mouseButton == MOUSE_LEFT_BUTTON_MOVED &&
            state.mouseTrackingMode == com.generalkaos666.terminal.core.MouseTrackingMode.Click) {
            return
        }
        if (state.sgrMouseModeEnabled) {
            // The button identity must survive the release: a terminal that opens a context menu on
            // right-button release reads the button number, not the fact that it was released.
            val suffix = if (pressed) 'M' else 'm'
            val msg = "\u001B[<${mouseButton};${col};${r}${suffix}"
            val b = msg.toByteArray()
            session.write(b, 0, b.size)
        } else {
            val btn = if (pressed) mouseButton else 3
            if (col > 223 || r > 223) return
            val data = byteArrayOf(27, 91, 77, (32 + btn).toByte(), (32 + col).toByte(), (32 + r).toByte())
            session.write(data, 0, data.size)
        }
    }

    fun getCellWidthPixels(): Int = cellWidthPixels

    fun getCellHeightPixels(): Int = cellHeightPixels

    fun getColumns(): Int = mColumns

    fun getRows(): Int = mRows

    fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int): String = screen.getSelectedText(x1, y1, x2, y2)

    fun search(query: String, ignoreCase: Boolean, useRegex: Boolean, wholeWord: Boolean): List<SearchMatch> =
        screen.search(query, ignoreCase, useRegex, wholeWord)

    override fun toString(): String =
        "TerminalEmulator[size=${mColumns}x${mRows}, margins={0,$mColumns,$mRows,0}]"
}

/**
 * Rows revealed at the top when the screen grows by [delta]: the newest transcript rows that fit
 * [matches], oldest first. A row that does not match (it was written at another column count) is put
 * back where it was instead of being dropped, so a later resize can still reveal it.
 */
internal fun revealTranscriptRows(
    scrollback: ArrayDeque<Any?>,
    delta: Int,
    matches: (Any?) -> Boolean,
): List<Any?> {
    val revealed = ArrayList<Any?>()
    val skipped = ArrayList<Any?>()
    while (revealed.size < delta && scrollback.isNotEmpty()) {
        val row = scrollback.removeLast()
        if (matches(row)) revealed.add(row) else skipped.add(row)
    }
    for (i in skipped.indices.reversed()) scrollback.addLast(skipped[i])
    revealed.reverse()
    return revealed
}
