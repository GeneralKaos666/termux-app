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
        changeCounter++
        scrollCounterValue++
    }

    fun resize(columns: Int, rows: Int, cellWidthPixels: Int, cellHeightPixels: Int) {
        this.cellWidthPixels = cellWidthPixels
        this.cellHeightPixels = cellHeightPixels
        johNan.resizeSync(rows, columns)
        johNan.setCellDimensionsPx(cellWidthPixels, cellHeightPixels)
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
        // JohNan handles focus reporting internally; no-op here.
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
        // Bracketed paste handled by app layer; delegate raw text.
        val b = text.toByteArray()
        session.write(b, 0, b.size)
    }

    fun sendMouseEvent(mouseButton: Int, column: Int, row: Int, pressed: Boolean) {
        // Mouse encoding is handled in TerminalView; no-op here for facade.
    }

    fun setCursorStyle() {
        // no-op; style stored in mCursorStyle
    }

    fun getCellWidthPixels(): Int = cellWidthPixels

    fun getCellHeightPixels(): Int = cellHeightPixels

    fun getColumns(): Int = mColumns

    fun getRows(): Int = mRows

    fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int): String = screen.getSelectedText(x1, y1, x2, y2)

    fun reset() {
        johNan.resetSync()
    }
}
