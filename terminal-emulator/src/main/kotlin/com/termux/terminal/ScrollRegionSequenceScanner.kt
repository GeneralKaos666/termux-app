package com.termux.terminal

/**
 * Lightweight byte scanner for the control sequences the facade has to compensate for:
 * DECSTBM (`CSI ... r`) and the upward cursor moves (`CSI ... A/F/k`) that scroll the engine down
 * at the top margin instead of stopping at it. [scan] also reports the start of an incomplete
 * trailing escape sequence, so the caller can hold it until the next chunk instead of feeding a
 * split sequence to the parser.
 */
internal class ScrollRegionSequenceScanner {
    class Result(
        /** Bitmask: [HAS_SCROLL_REGION], [HAS_CURSOR_UP]. */
        @JvmField val flags: Int,
        /** Start index of an incomplete trailing escape sequence, or -1. */
        @JvmField val pendingStart: Int,
    )

    fun scan(bytes: ByteArray, length: Int): Result {
        var state = NORMAL
        var flags = 0
        var escapeStart = -1
        for (i in 0 until length) {
            val b = bytes[i].toInt() and 0xFF
            when (state) {
                NORMAL -> if (b == ESC) {
                    state = ESCAPE
                    escapeStart = i
                }
                ESCAPE -> when (b) {
                    '['.code -> state = CSI
                    ESC -> escapeStart = i
                    else -> {
                        state = NORMAL
                        escapeStart = -1
                    }
                }
                CSI -> when {
                    b == ESC -> {
                        state = ESCAPE
                        escapeStart = i
                    }
                    b in 0x40..0x7E -> {
                        when (b) {
                            'r'.code -> flags = flags or HAS_SCROLL_REGION
                            'A'.code, 'F'.code, 'k'.code -> flags = flags or HAS_CURSOR_UP
                        }
                        state = NORMAL
                        escapeStart = -1
                    }
                    else -> {
                        // Parameter and intermediate bytes.
                    }
                }
            }
        }
        val pendingStart = if (state == NORMAL) -1 else escapeStart
        return Result(flags, pendingStart)
    }

    companion object {
        const val HAS_SCROLL_REGION = 1
        const val HAS_CURSOR_UP = 2
        private const val NORMAL = 0
        private const val ESCAPE = 1
        private const val CSI = 2
        private const val ESC = 0x1B
        const val MAX_PENDING_SEQUENCE = 1024
    }
}
