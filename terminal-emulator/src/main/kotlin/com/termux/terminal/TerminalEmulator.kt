package com.termux.terminal

import com.johnan.terminal.core.CursorShape
import com.johnan.terminal.core.MouseTrackingMode
import com.johnan.terminal.core.TerminalConfig
import com.johnan.terminal.core.TerminalScreenState
import com.johnan.terminal.core.TerminalEmulator as JohNanEmulator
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
     * [reanchorRows] reflects into `ScreenBuffer` fields that terminal-core 1.2.x does not expose.
     * A different engine version may have moved them, so only 1.2.x uses the re-anchor; anything
     * else keeps JohNan's top-anchored resize instead of mutating a layout it does not understand.
     */
    private val reflectionReanchorSupported: Boolean by lazy {
        val supported = JohNanEmulator.TERMINAL_VERSION.startsWith("1.2.")
        if (!supported) {
            client?.logWarn(
                "TerminalEmulator",
                "terminal-core ${JohNanEmulator.TERMINAL_VERSION} is not 1.2.x; " +
                    "bottom-anchored row resize disabled until reanchorRows is re-verified",
            )
        }
        supported
    }

    /** Reflection warnings already logged, keyed by message so each drift is reported once. */
    private val loggedReflectionWarnings =
        java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * Terminal-core 1.2.x keeps its row storage and transcript in fields it does not expose.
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
        if (pendingColorReset) flushColorReset()
        johNan.processOutputSync(buffer, length)
        // The chunk may have completed the sequence that swallowed the reload's reset; retry
        // now that the parser is back at a boundary. A reset can still be swallowed if the
        // chunk itself ends mid-escape, in which case the flag stays set for the next chunk.
        if (pendingColorReset && flushColorReset()) {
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
        screen: com.johnan.terminal.core.ScreenBuffer,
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
    private fun captureBuffer(screen: com.johnan.terminal.core.ScreenBuffer): Array<Any?>? {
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
     * 1.2.x has no public API for this, and the dependency version is pinned.
     */
    private fun reanchorRows(
        screen: com.johnan.terminal.core.ScreenBuffer,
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
        get() = johNan.screenState.value.mouseTrackingMode != com.johnan.terminal.core.MouseTrackingMode.None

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
        if (state.mouseTrackingMode == com.johnan.terminal.core.MouseTrackingMode.None) return
        var col = column.coerceIn(1, mColumns)
        var r = row.coerceIn(1, mRows)
        if (mouseButton == MOUSE_LEFT_BUTTON_MOVED &&
            state.mouseTrackingMode == com.johnan.terminal.core.MouseTrackingMode.Click) {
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
