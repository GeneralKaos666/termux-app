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
        private val SUMMARY = Regex("^(\\d+) upgraded, (\\d+) newly installed")
        private val UNPACKING = Regex("^Unpacking (.+?) \\(")
        private val PREPARING_UNPACK = Regex("^Preparing to unpack ")
        private val SETTING_UP = Regex("^Setting up (.+?) \\(")
        private val TRIGGERS = Regex("^Processing triggers for (.+?) \\(")
        private val DOWNLOAD_COMPLETE = Regex("^Download complete")
    }

    private val tail = StringBuilder()
    private var armed = false
    private var matchedFrames = 0
    private var phase = PackagePhase.PREPARE
    private var packageName: String? = null
    private var percent: Int? = null
    private var done = 0
    private var total: Int? = null
    private var lastMatchAt = 0L
    private var sawDpkgFrame = false
    private var finished = false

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
        if (!armed || finished) return null
        if (clock() - lastMatchAt > IDLE_TIMEOUT_MS) return null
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
        lastMatchAt = 0L
        sawDpkgFrame = false
        finished = false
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
            return matched()
        }
        SUMMARY.find(frame)?.let { match ->
            val upgraded = match.groupValues[1].toIntOrNull() ?: 0
            val installed = match.groupValues[2].toIntOrNull() ?: 0
            if (upgraded + installed > 0) total = upgraded + installed
            return false
        }
        DOWNLOAD_COMPLETE.find(frame)?.let {
            if (!sawDpkgFrame) finished = true
            return false
        }
        if (PREPARING_UNPACK.find(frame) != null) {
            phase = PackagePhase.UNPACK
            percent = null
            sawDpkgFrame = true
            return matched()
        }
        UNPACKING.find(frame)?.let { match ->
            phase = PackagePhase.UNPACK
            packageName = match.groupValues[1]
            percent = null
            sawDpkgFrame = true
            return matched()
        }
        SETTING_UP.find(frame)?.let { match ->
            phase = PackagePhase.CONFIGURE
            packageName = match.groupValues[1]
            percent = null
            done += 1
            sawDpkgFrame = true
            return matched()
        }
        TRIGGERS.find(frame)?.let { match ->
            phase = PackagePhase.TRIGGERS
            packageName = match.groupValues[1]
            percent = null
            sawDpkgFrame = true
            return matched()
        }
        GET_ITEM.find(frame)?.let { match ->
            phase = PackagePhase.DOWNLOAD
            percent = null
            packageName = packageName ?: null
            done = maxOf(done, match.groupValues[1].toIntOrNull() ?: done)
            return matched()
        }
        WORKING.find(frame)?.let { match ->
            phase = PackagePhase.DOWNLOAD
            percent = match.groupValues[1].toIntOrNull()
            return matched()
        }
        DOWNLOAD_ITEM.find(frame)?.let { match ->
            phase = PackagePhase.DOWNLOAD
            packageName = match.groupValues[3]
            percent = match.groupValues[5].toIntOrNull()
            done = maxOf(done, match.groupValues[2].toIntOrNull() ?: done)
            return matched()
        }
        return false
    }

    private fun matched(): Boolean {
        lastMatchAt = clock()
        return true
    }
}
