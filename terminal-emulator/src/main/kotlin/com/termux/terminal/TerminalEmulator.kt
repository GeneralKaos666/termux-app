package com.termux.terminal

import com.johnan.terminal.core.MouseTrackingMode
import com.johnan.terminal.core.TerminalConfig
import com.johnan.terminal.core.TerminalEmulator as JohNanEmulator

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
        const val DEFAULT_TERMINAL_CURSOR_STYLE = TERMINAL_CURSOR_STYLE_BLOCK
        val TERMINAL_CURSOR_STYLES_LIST = arrayOf(
            TERMINAL_CURSOR_STYLE_BLOCK,
            TERMINAL_CURSOR_STYLE_UNDERLINE,
            TERMINAL_CURSOR_STYLE_BAR,
        )
    }

    val johNan: JohNanEmulator = JohNanEmulator(
        config = TerminalConfig(
            initialRows = rows,
            initialCols = columns,
            maxScrollback = transcriptRows ?: DEFAULT_TERMINAL_TRANSCRIPT_ROWS,
        ),
        onOsc52WriteRequested = { text, onConfirm ->
            val b = text.toByteArray()
            session.write(b, 0, b.size)
            onConfirm()
        },
        logCallback = null,
        onTerminalResponse = { text ->
            val b = text.toByteArray()
            session.write(b, 0, b.size)
        },
    )

    private var mCursorStyle: Int = DEFAULT_TERMINAL_CURSOR_STYLE
    private var autoScrollDisabled: Boolean = false
    private var cursorBlinkStateValue: Boolean = true
    private var topRowValue: Int = 0
    private var scrollCounterValue: Int = 0
    var changeCounter: Long = 0
        private set

    init {
        johNan.setCellDimensionsPx(cellWidthPixels, cellHeightPixels)
    }

    @JvmField
    val mColors: TerminalColors = TerminalColors()

    val screen: TerminalBuffer = TerminalBuffer(this)

    val mColumns: Int get() = johNan.getScreenBuffer().cols
    val mRows: Int get() = johNan.getScreenBuffer().rows

    val cursorRow: Int get() = johNan.screenState.value.cursorRow
    val cursorCol: Int get() = johNan.screenState.value.cursorCol

    val cursorStyle: Int get() = mCursorStyle

    fun setCursorStyle(style: Int?) {
        if (style == null || !TERMINAL_CURSOR_STYLES_LIST.contains(style)) {
            mCursorStyle = DEFAULT_TERMINAL_CURSOR_STYLE
        } else {
            mCursorStyle = style
        }
    }

    // screen property already provides getScreen() JVM accessor.

    fun append(buffer: ByteArray, length: Int) {
        johNan.processOutputSync(buffer, length)
        syncColors()
        changeCounter++
        scrollCounterValue++
    }

    fun reset() {
        johNan.resetSync()
        mColors.reset()
        changeCounter++
    }

    private fun syncColors() {
        // Mirror JohNan dynamic palette/fg/bg/cursor overrides into TerminalColors.
        val state = johNan.screenState.value
        var changed = false
        val fg = state.dynamicForegroundRgb
        if (fg != null) {
            val c = 0xff000000.toInt() or fg
            if (mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND] != c) {
                mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND] = c
                changed = true
            }
        }
        val bg = state.dynamicBackgroundRgb
        if (bg != null) {
            val c = 0xff000000.toInt() or bg
            if (mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND] != c) {
                mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND] = c
                changed = true
            }
        }
        val cur = state.dynamicCursorRgb
        if (cur != null) {
            val c = 0xff000000.toInt() or cur
            if (mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR] != c) {
                mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR] = c
                changed = true
            }
        }
        for ((idx, rgb) in state.dynamicPaletteOverrides) {
            if (idx in mColors.mCurrentColors.indices) {
                val c = 0xff000000.toInt() or rgb
                if (mColors.mCurrentColors[idx] != c) {
                    mColors.mCurrentColors[idx] = c
                    changed = true
                }
            }
        }
        if (changed) mColors.bumpChangeCounter()
    }

    fun resize(columns: Int, rows: Int, cellWidthPixels: Int, cellHeightPixels: Int) {
        val oldRows = mRows
        val oldColumns = mColumns
        val oldCursorRow = cursorRow
        val screen = johNan.getScreenBuffer()
        // Only the row-only path (soft keyboard) is re-anchored. A column change is a reflow and
        // belongs to JohNan's own resize logic.
        val oldBuffer = if (!screen.isUsingAlternateScreen() && rows != oldRows && columns == oldColumns) {
            captureBuffer(screen)
        } else {
            null
        }
        this.cellWidthPixels = cellWidthPixels
        this.cellHeightPixels = cellHeightPixels
        johNan.resizeSync(rows, columns)
        johNan.setCellDimensionsPx(cellWidthPixels, cellHeightPixels)
        if (oldBuffer != null && rows != oldRows) {
            reanchorRows(screen, oldBuffer, oldRows, rows, oldCursorRow)
        }
        // Closing the soft keyboard should leave the live screen visible at the bottom.
        if (rows > oldRows) topRowValue = 0
    }

    @Suppress("UNCHECKED_CAST")
    private fun captureBuffer(screen: com.johnan.terminal.core.ScreenBuffer): Array<Any?>? =
        try {
            val field = screen.javaClass.getDeclaredField("buffer").apply { isAccessible = true }
            field.get(screen) as Array<Any?>
        } catch (_: Throwable) {
            null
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
        try {
            val bufferField = screen.javaClass.getDeclaredField("buffer").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val buffer = bufferField.get(screen) as Array<Any?>
            val scrollbackField = screen.javaClass.getDeclaredField("scrollback").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val scrollback = scrollbackField.get(screen) as ArrayDeque<Any?>
            val maxScrollback = try {
                val maxField = screen.javaClass.getDeclaredField("maxScrollback").apply { isAccessible = true }
                maxField.getInt(screen)
            } catch (_: Throwable) {
                1000
            }

            if (newRows < oldRows) {
                val delta = oldRows - newRows
                // Push the rows that leave the top of the screen into the transcript.
                for (i in 0 until delta) {
                    val row = oldBuffer.getOrNull(i) ?: continue
                    if (maxScrollback <= 0) continue
                    if (scrollback.size >= maxScrollback) scrollback.removeFirst()
                    scrollback.addLast(row)
                }
                // Keep the bottom of the old screen, which is where the cursor lives.
                for (i in 0 until newRows) {
                    buffer[i] = oldBuffer.getOrNull(delta + i)
                }
                screen.setCursorPosition((oldCursorRow - delta).coerceIn(0, newRows - 1), screen.cursorCol)
            } else {
                val delta = newRows - oldRows
                // The rows appended by resize are blank and can be reused for the revealed top rows.
                val blanks = ArrayList<Any?>()
                for (i in oldRows until newRows) blanks.add(buffer[i])

                for (i in newRows - 1 downTo delta) {
                    buffer[i] = buffer[i - delta]
                }
                // Pull the newest transcript rows out in reverse, then place them top-down.
                val revealed = ArrayList<Any?>()
                repeat(delta) {
                    if (scrollback.isNotEmpty()) revealed.add(scrollback.removeLast())
                }
                revealed.reverse()
                for (i in 0 until delta) {
                    buffer[i] = revealed.getOrNull(i) ?: blanks.getOrNull(i)
                }
                screen.setCursorPosition((oldCursorRow + delta).coerceIn(0, newRows - 1), screen.cursorCol)
            }

            try {
                val versionField = screen.javaClass.getDeclaredField("scrollbackVersion").apply { isAccessible = true }
                versionField.setLong(screen, versionField.getLong(screen) + 1)
            } catch (_: Throwable) {
            }
            johNan.snapshotScreenState()
        } catch (_: Throwable) {
            // Never let a package-private layout change break resizing; fall back to JohNan's
            // top-anchored result.
        }
    }

    fun getTitle(): String? = johNan.windowTitle.value

    fun updateTerminalSessionClient(client: TerminalSessionClient?) {
        this.client = client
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
    val isCursorEnabled: Boolean get() = true
    fun shouldCursorBeVisible(): Boolean = johNan.screenState.value.cursorVisible && cursorBlinkStateValue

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
        cursorBlinkStateValue = enabled
    }

    fun paste(text: String) {
        var t = text.replace(Regex("(\u001B|[\\u0080-\\u009F])"), "")
        t = t.replace(Regex("\r?\n"), "\r")
        val bracketed = johNan.screenState.value.bracketedPasteModeEnabled
        if (bracketed) {
            val b0 = "\u001B[200~".toByteArray()
            session.write(b0, 0, b0.size)
        }
        val b = t.toByteArray()
        session.write(b, 0, b.size)
        if (bracketed) {
            val b1 = "\u001B[201~".toByteArray()
            session.write(b1, 0, b1.size)
        }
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
            val code = if (!pressed && mouseButton != MOUSE_LEFT_BUTTON_MOVED) 0 else mouseButton
            val suffix = if (pressed || mouseButton == MOUSE_LEFT_BUTTON_MOVED) 'M' else 'm'
            val msg = "\u001B[<${code};${col};${r}${suffix}"
            val b = msg.toByteArray()
            session.write(b, 0, b.size)
        } else {
            val btn = if (pressed) mouseButton else 3
            if (col > 223 || r > 223) return
            val data = byteArrayOf(27, 91, 77, (32 + btn).toByte(), (32 + col).toByte(), (32 + r).toByte())
            session.write(data, 0, data.size)
        }
    }

    fun setCursorStyle() {
        // no-op; style stored in mCursorStyle
    }

    fun getCellWidthPixels(): Int = cellWidthPixels

    fun getCellHeightPixels(): Int = cellHeightPixels

    fun getColumns(): Int = mColumns

    fun getRows(): Int = mRows

    fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int): String = screen.getSelectedText(x1, y1, x2, y2)

}
