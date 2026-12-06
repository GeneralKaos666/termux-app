package com.termux.terminal

import android.graphics.Bitmap
import android.graphics.Rect
import com.johnan.terminal.core.TerminalCell

/**
 * Read adapter over JohNan's screen state. Only the methods consumed by
 * `:terminal-view` and `:app` are implemented; the rest of the old
 * `TerminalBuffer` API is gone (moved into JohNan).
 */
class TerminalBuffer(val emulator: TerminalEmulator) {

    val activeRows: Int get() = emulator.mRows

    fun getClient(): TerminalSessionClient? = emulator.client

    fun getColumns(): Int = emulator.mColumns
    val activeTranscriptRows: Int get() = emulator.johNan.screenState.value.scrollback.size

    val changeCounter: Int get() = emulator.changeCounter

    fun clearDirtyState() {
        // JohNan manages dirty state internally.
    }

    fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int): String {
        val state = emulator.johNan.screenState.value
        val allRows = state.scrollback + state.rows
        val sb = StringBuilder()
        for (y in y1..y2) {
            val idx = state.scrollback.size + y
            if (idx < 0 || idx >= allRows.size) continue
            val row = allRows[idx]
            val from = x1.coerceAtLeast(0)
            val to = x2.coerceAtMost(row.size)
            for (x in from until to) {
                if (x < row.size && !row[x].isWideSpacer) {
                    sb.append(row[x].glyphString())
                }
            }
            sb.append('\n')
        }
        // Trim trailing blank lines.
        while (sb.endsWith("\n")) sb.setLength(sb.length - 1)
        return sb.toString()
    }

    fun getLinkIdAt(externalRow: Int, column: Int): Int = 0

    fun getLink(id: Int): String? = null

    val transcriptText: String
        get() {
            val state = emulator.johNan.screenState.value
            val sb = StringBuilder()
            for (row in state.scrollback + state.rows) {
                for (cell in row) {
                    if (!cell.isWideSpacer) sb.append(cell.glyphString())
                }
                sb.append('\n')
            }
            return sb.toString()
        }

    fun getSixelBitmap(style: Int): Bitmap? = null

    fun getSixelRect(style: Int): Rect? = null
}
