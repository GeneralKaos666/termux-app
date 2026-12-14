package com.termux.app.domain.pkg

import java.nio.charset.StandardCharsets

/**
 * Follows one apt/dpkg run from the pty byte stream.
 *
 * Frames are what apt writes to the terminal: it redraws a progress line by writing `\r`, the frame,
 * and sometimes SGR colours, so frames are separated by `\r`/`\n` and escapes are dropped before
 * matching. Nothing is published until two recognized frames have arrived, which keeps a stray
 * `12%` line from any other tool from raising the strip.
 */
class PackageProgressParser(private val clock: () -> Long = System::currentTimeMillis) {

    companion object {
        /** How long after the last recognized frame the strip stays up. */
        const val IDLE_TIMEOUT_MS = 2_000L

        /** Unterminated text kept between chunks; a frame is far shorter than this. */
        const val MAX_TAIL_CHARS = 4 * 1024

        private val PREPARE = Regex(
            "^(Reading package lists|Building dependency tree|Reading state information)\\.\\.\\. \\d+%$",
        )
        private val GET_ITEM = Regex("^Get:(\\d+) ")
        private val WORKING = Regex("^(\\d+)% \\[Working\\]$")
        private val DOWNLOAD_ITEM = Regex("^(\\d+)% \\[(\\d+) (\\S+) (.+?) (\\d+)%\\]$")
    }

    private val tail = StringBuilder()
    private var armed = false
    private var matchedFrames = 0
    private var phase = PackagePhase.PREPARE
    private var packageName: String? = null
    private var percent: Int? = null
    private var done = 0
    private var total: Int? = null

    /** Feeds one pty chunk; [length] bounds the readable part of [bytes]. */
    fun feed(bytes: ByteArray, length: Int = bytes.size) {
        val text = String(bytes, 0, length, StandardCharsets.UTF_8)
        for (char in text) {
            when (char) {
                '\r', '\n' -> {
                    flushFrame()
                }
                '\u001b' -> escapePending = true
                else -> {
                    if (escapePending) {
                        if (char == '[' || char == ']') {
                            escapePending = false
                            escapeSequence = char
                            continue
                        }
                        escapePending = false
                    }
                    when (escapeSequence) {
                        '[' -> if (char in '\u0040'..'\u007e') escapeSequence = null
                        ']' -> if (char == '\u0007') escapeSequence = null
                        else -> appendTail(char)
                    }
                }
            }
        }
    }

    /** The latest snapshot, or null while the run is unrecognized or a frame is not yet due. */
    fun snapshot(): PackageProgress? {
        if (!armed) return null
        return PackageProgress(phase, packageName, percent, done, total)
    }

    /** Forgets the current run, for a closed session or a terminal reset. */
    fun reset() {
        tail.setLength(0)
        escapePending = false
        escapeSequence = null
        armed = false
        matchedFrames = 0
        phase = PackagePhase.PREPARE
        packageName = null
        percent = null
        done = 0
        total = null
    }

    private var escapePending = false
    private var escapeSequence: Char? = null

    private fun appendTail(char: Char) {
        tail.append(char)
        if (tail.length > MAX_TAIL_CHARS) tail.delete(0, tail.length - MAX_TAIL_CHARS)
    }

    private fun flushFrame() {
        val frame = tail.toString().trim()
        tail.setLength(0)
        if (frame.isEmpty()) return
        if (handle(frame)) matchedFrames++
        if (matchedFrames >= 2) armed = true
    }

    /** Applies one frame; returns whether it was an apt/dpkg progress frame. */
    private fun handle(frame: String): Boolean {
        if (PREPARE.matches(frame)) {
            phase = PackagePhase.PREPARE
            percent = null
            return true
        }
        GET_ITEM.find(frame)?.let { match ->
            phase = PackagePhase.DOWNLOAD
            percent = null
            packageName = packageName ?: null
            done = maxOf(done, match.groupValues[1].toIntOrNull() ?: done)
            return true
        }
        WORKING.find(frame)?.let { match ->
            phase = PackagePhase.DOWNLOAD
            percent = match.groupValues[1].toIntOrNull()
            return true
        }
        DOWNLOAD_ITEM.find(frame)?.let { match ->
            phase = PackagePhase.DOWNLOAD
            packageName = match.groupValues[3]
            percent = match.groupValues[5].toIntOrNull()
            done = maxOf(done, match.groupValues[2].toIntOrNull() ?: done)
            return true
        }
        return false
    }
}
