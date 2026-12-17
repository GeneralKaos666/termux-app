package com.termux.terminal

import java.nio.charset.StandardCharsets

/**
 * Rewrites DECSTBM parameters whose omitted/zero margin defaults are misread by terminal-core
 * 1.2.1. The engine subtracts one from raw `0` and treats the resulting `-1` as invalid, resetting
 * the scroll region instead of using the default margin. apt's `Dpkg::Progress-Fancy` reserves the
 * bottom row with `CSI 0;<rows - 1> r`, so without this rewrite the status line is overwritten by
 * package output.
 *
 * The filter is stateful because a CSI sequence may be split across pty reads. It only touches
 * complete, non-private CSI `r` sequences with numeric or empty parameters; all other bytes,
 * including control-string payloads, pass through unchanged.
 */
internal class DecstbmNormalizer {

    private enum class State { NORMAL, ESCAPE, CSI, STRING, STRING_ESCAPE }

    private var state = State.NORMAL
    private var oscString = false
    private val pending = ByteArray(MAX_SEQUENCE_BYTES)
    private var pendingCount = 0
    private var output = ByteArray(0)
    private var outputSize = 0

    /** Number of valid bytes returned by the last [process] call. */
    val outputLength: Int get() = outputSize

    /**
     * Filters [input] up to [length] and returns the buffer holding the result. The returned array
     * may be [input] itself or an internal reusable buffer valid until the next call.
     */
    fun process(input: ByteArray, length: Int, rows: Int): ByteArray {
        outputSize = 0
        if (state == State.NORMAL && pendingCount == 0 && !hasIntroducer(input, length)) {
            outputSize = length
            return input
        }
        ensureOutputCapacity(length + pendingCount)
        for (i in 0 until length) consume(input[i].toInt() and 0xFF, rows)
        return output
    }

    /** Drops an incomplete sequence; called when the terminal state is reset. */
    fun reset() {
        state = State.NORMAL
        oscString = false
        pendingCount = 0
        outputSize = 0
    }

    private fun consume(byte: Int, rows: Int) {
        when (state) {
            State.NORMAL -> when (byte) {
                ESC -> {
                    pending[0] = ESC.toByte()
                    pendingCount = 1
                    state = State.ESCAPE
                }
                else -> emit(byte)
            }
            State.ESCAPE -> when (byte) {
                '['.code -> {
                    appendPending(byte)
                    state = State.CSI
                }
                ']'.code -> {
                    emit(ESC)
                    emit(byte)
                    pendingCount = 0
                    oscString = true
                    state = State.STRING
                }
                'P'.code, 'X'.code, '^'.code, '_'.code -> {
                    emit(ESC)
                    emit(byte)
                    pendingCount = 0
                    oscString = false
                    state = State.STRING
                }
                else -> {
                    emit(ESC)
                    emit(byte)
                    pendingCount = 0
                    state = State.NORMAL
                }
            }
            State.CSI -> when (byte) {
                in 0x20..0x3F -> {
                    if (!appendPending(byte)) {
                        emitPending()
                        pendingCount = 0
                        emit(byte)
                        state = State.NORMAL
                    }
                }
                in 0x40..0x7E -> {
                    if (!appendPending(byte)) {
                        emitPending()
                        pendingCount = 0
                        emit(byte)
                    } else {
                        if (byte == 'r'.code) emitNormalizedDecstbm(rows) else emitPending()
                        pendingCount = 0
                    }
                    state = State.NORMAL
                }
                else -> {
                    emitPending()
                    pendingCount = 0
                    state = State.NORMAL
                    consume(byte, rows)
                }
            }
            State.STRING -> when {
                byte == BEL && oscString -> {
                    emit(byte)
                    oscString = false
                    state = State.NORMAL
                }
                byte == ESC -> {
                    emit(byte)
                    state = State.STRING_ESCAPE
                }
                else -> emit(byte)
            }
            State.STRING_ESCAPE -> {
                emit(byte)
                state = when {
                    byte == '\\'.code -> {
                        oscString = false
                        State.NORMAL
                    }
                    byte == ESC -> State.STRING_ESCAPE
                    else -> State.STRING
                }
            }
        }
    }

    private fun emitNormalizedDecstbm(rows: Int) {
        val paramsStart = if (pending[0].toInt() == ESC) 2 else 1
        val paramsEnd = pendingCount - 1
        if (paramsEnd <= paramsStart) {
            emitPending()
            return
        }
        var separator = -1
        for (i in paramsStart until paramsEnd) {
            val value = pending[i].toInt() and 0xFF
            when (value) {
                in '0'.code..'9'.code -> Unit
                ';'.code -> if (separator < 0) separator = i else {
                    emitPending()
                    return
                }
                else -> {
                    emitPending()
                    return
                }
            }
        }

        val topStart = paramsStart
        val topEnd = if (separator < 0) paramsEnd else separator
        val bottomStart = if (separator < 0) -1 else separator + 1
        val topDefault = isDefaultParam(pending, topStart, topEnd)
        val bottomDefault = bottomStart >= 0 && isDefaultParam(pending, bottomStart, paramsEnd)
        if (!topDefault && !bottomDefault) {
            emitPending()
            return
        }

        for (i in 0 until paramsStart) emit(pending[i].toInt() and 0xFF)
        if (topDefault) emit('1'.code) else emitRange(topStart, topEnd)
        if (separator >= 0) {
            emit(';'.code)
            if (bottomDefault) emitRange(rows.toString()) else emitRange(bottomStart, paramsEnd)
        }
        emit('r'.code)
    }

    private fun isDefaultParam(bytes: ByteArray, start: Int, end: Int): Boolean {
        if (end <= start) return true
        for (i in start until end) {
            if (bytes[i].toInt() != '0'.code) return false
        }
        return true
    }

    private fun appendPending(byte: Int): Boolean {
        if (pendingCount >= pending.size) return false
        pending[pendingCount++] = byte.toByte()
        return true
    }

    private fun emitPending() {
        for (i in 0 until pendingCount) emit(pending[i].toInt() and 0xFF)
    }

    private fun emitRange(start: Int, end: Int) {
        for (i in start until end) emit(pending[i].toInt() and 0xFF)
    }

    private fun emitRange(text: String) {
        val bytes = text.toByteArray(StandardCharsets.US_ASCII)
        for (byte in bytes) emit(byte.toInt() and 0xFF)
    }

    private fun emit(byte: Int) {
        if (outputSize >= output.size) {
            output = output.copyOf(maxOf(64, output.size * 2, outputSize + 1))
        }
        output[outputSize++] = byte.toByte()
    }

    private fun ensureOutputCapacity(required: Int) {
        if (output.size < required) output = ByteArray(maxOf(64, required))
    }

    private fun hasIntroducer(bytes: ByteArray, length: Int): Boolean {
        for (i in 0 until length) {
            if ((bytes[i].toInt() and 0xFF) == ESC) return true
        }
        return false
    }

    private companion object {
        const val ESC = 0x1B
        const val BEL = 0x07
        const val MAX_SEQUENCE_BYTES = 64
    }
}
