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
        /** Bitmask: [HAS_SCROLL_REGION], [HAS_CURSOR_UP], [HAS_ALTERNATE_SWITCH]. */
        @JvmField val flags: Int,
        /** Start index of an incomplete trailing escape sequence, or -1. */
        @JvmField val pendingStart: Int,
    ) {
        val hasAlternateSwitch: Boolean
            get() = flags and HAS_ALTERNATE_SWITCH != 0
    }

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
                            'h'.code, 'l'.code -> {
                                if (isAlternateScreenParams(bytes, escapeStart + 2, i)) {
                                    flags = flags or HAS_ALTERNATE_SWITCH
                                }
                            }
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
        const val HAS_ALTERNATE_SWITCH = 4
        const val SWITCH_NONE = 0
        const val SWITCH_ENTER = 1
        const val SWITCH_EXIT = 2
        private const val NORMAL = 0
        private const val ESCAPE = 1
        private const val CSI = 2
        private const val ESC = 0x1B
        const val MAX_PENDING_SEQUENCE = 1024

        /** Whether bytes in `[from, to)` are `?`-prefixed mode parameters containing 47, 1047 or 1049. */
        private fun isAlternateScreenParams(bytes: ByteArray, from: Int, to: Int): Boolean {
            if (from >= to || bytes[from] != '?'.code.toByte()) return false
            var i = from + 1
            while (i < to) {
                var value = 0
                var digits = false
                while (i < to) {
                    val b = bytes[i].toInt() and 0xFF
                    if (b !in '0'.code..'9'.code) break
                    digits = true
                    value = value * 10 + (b - '0'.code)
                    i++
                }
                if (digits && (value == 47 || value == 1047 || value == 1049)) return true
                if (i < to && bytes[i] == ';'.code.toByte()) {
                    i++
                    continue
                }
                break
            }
            return false
        }

        /**
         * Classifies a complete CSI segment as entering, leaving, or not switching the alternate
         * screen. Only the private modes 47, 1047 and 1049 change screens.
         */
        fun alternateScreenSwitch(bytes: ByteArray, offset: Int, length: Int): Int {
            if (length < 5 || offset < 0 || offset + length > bytes.size) return SWITCH_NONE
            if (bytes[offset] != ESC.toByte() || bytes[offset + 1] != '['.code.toByte()) return SWITCH_NONE
            val finalByte = bytes[offset + length - 1].toInt() and 0xFF
            if (finalByte != 'h'.code && finalByte != 'l'.code) return SWITCH_NONE
            if (!isAlternateScreenParams(bytes, offset + 2, offset + length - 1)) return SWITCH_NONE
            return if (finalByte == 'h'.code) SWITCH_ENTER else SWITCH_EXIT
        }
    }
}
