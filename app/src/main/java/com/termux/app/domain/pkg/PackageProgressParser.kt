package com.termux.app.domain.pkg

import java.nio.charset.StandardCharsets

/**
 * Follows one apt/dpkg run from the pty byte stream.
 *
 * Frames are what apt writes to the terminal: it redraws a progress line by writing `\r`, the frame,
 * and sometimes SGR colours, so frames are separated by `\r`/`\n` and escapes are dropped before
 * matching. A run opens on the line apt writes before it touches the network or the package database
 * (`Reading package lists...`, a `Get:` item, or the `N upgraded, M newly installed` summary), and
 * nothing is published until a second recognized frame arrives, so a stray `12%` line from another
 * tool can never raise the strip. dpkg frames alone are not a run: `git` prints
 * `Unpacking objects: 47% (17/37)`, which must not look like a package install.
 */
class PackageProgressParser(private val clock: () -> Long = System::currentTimeMillis) {

    companion object {
        /** How long after the last recognized frame the strip stays up. */
        const val IDLE_TIMEOUT_MS = 5_000L

        /**
         * Downloads go quiet for seconds at a time: apt redraws its meter only when it has news, so
         * a slow link can leave a 10 s gap with the transfer still running. Confirmed on device
         * (NX769J): at 150 KB/s the strip dropped out between 18% and the next redraw.
         */
        const val DOWNLOAD_IDLE_TIMEOUT_MS = 15_000L

        /** Unterminated text kept between chunks; a frame is far shorter than this. */
        const val MAX_TAIL_CHARS = 4 * 1024

        private val PREPARE = Regex(
            "^(Reading package lists|Building dependency tree|Reading state information)\\.\\.\\. \\d+%$",
        )
        private val GET_ITEM = Regex("^Get:(\\d+) ")
        private val WORKING = Regex("^(\\d+)% \\[Working\\]$")
        private val DOWNLOAD_ITEM = Regex("^(\\d+)% \\[(\\d+) (\\S+) (.+?) (\\d+)%\\]$")
        private val SUMMARY = Regex("^(\\d+) upgraded, (\\d+) newly installed")
        private val UNPACKING = Regex("^Unpacking (.+?) \\((.+?)\\) over \\(")
        private val PREPARING_UNPACK = Regex("^Preparing to unpack ")
        private val SETTING_UP = Regex("^Setting up (.+?) \\((.+?)\\)")
        private val TRIGGERS = Regex("^Processing triggers for (.+?) \\((.+?)\\)")
        private val DOWNLOAD_COMPLETE = Regex("^Download complete")
    }

    private enum class Escape { NORMAL, INTRODUCER, CSI, OSC, OSC_ESCAPE }

    private val tail = StringBuilder()
    private var escape = Escape.NORMAL

    private var burstOpen = false
    private var matchedFrames = 0
    private var lastMatchAt = 0L
    private var finished = false
    private var sawDpkgFrame = false

    private var phase = PackagePhase.PREPARE
    private var packageName: String? = null
    private var percent: Int? = null

    /** Item index of the archive being fetched, from apt's `Get:`/`[i pkg …]` frames. */
    private var downloadIndex = 0

    /** Packages dpkg has configured, which is a different scale from [downloadIndex]. */
    private var configured = 0

    private var total: Int? = null

    /** Feeds one pty chunk; [length] bounds the readable part of [bytes]. */
    fun feed(bytes: ByteArray, length: Int = bytes.size) {
        val text = String(bytes, 0, length, StandardCharsets.UTF_8)
        for (char in text) consume(char)
    }

    /** The latest snapshot, or null while no run is recognized, the run ended, or it went idle. */
    fun snapshot(): PackageProgress? {
        if (!burstOpen || !armed() || finished) return null
        val timeout = if (phase == PackagePhase.DOWNLOAD) DOWNLOAD_IDLE_TIMEOUT_MS else IDLE_TIMEOUT_MS
        if (clock() - lastMatchAt > timeout) return null
        val done = when (phase) {
            PackagePhase.UNPACK, PackagePhase.CONFIGURE, PackagePhase.TRIGGERS -> configured
            PackagePhase.PREPARE, PackagePhase.DOWNLOAD -> downloadIndex
        }
        return PackageProgress(phase, packageName, percent, done, total)
    }

    /** Forgets the current run, for a closed session or a terminal reset. */
    fun reset() {
        tail.setLength(0)
        escape = Escape.NORMAL
        resetRun()
        burstOpen = false
        matchedFrames = 0
        lastMatchAt = 0L
    }

    private fun armed(): Boolean = matchedFrames >= 2

    private fun resetRun() {
        finished = false
        sawDpkgFrame = false
        phase = PackagePhase.PREPARE
        packageName = null
        percent = null
        downloadIndex = 0
        configured = 0
        total = null
    }

    /** Opens a run, dropping the previous run's counters when it had already finished. */
    private fun openRun() {
        if (finished) resetRun()
        burstOpen = true
    }

    private fun consume(char: Char) {
        when (escape) {
            Escape.NORMAL -> when (char) {
                '\u001b' -> escape = Escape.INTRODUCER
                '\r', '\n' -> flushFrame()
                else -> appendTail(char)
            }
            Escape.INTRODUCER -> escape = when (char) {
                '[' -> Escape.CSI
                ']' -> Escape.OSC
                else -> Escape.NORMAL
            }
            Escape.CSI -> when (char) {
                '\r', '\n' -> {
                    escape = Escape.NORMAL
                    flushFrame()
                }
                in '\u0040'..'\u007e' -> escape = Escape.NORMAL
            }
            Escape.OSC -> when (char) {
                '\u0007', '\r', '\n' -> {
                    // A frame boundary always ends an unterminated OSC: otherwise one stray title
                    // sequence would swallow every later frame of the session.
                    escape = Escape.NORMAL
                    if (char != '\u0007') flushFrame()
                }
                '\u001b' -> escape = Escape.OSC_ESCAPE
            }
            Escape.OSC_ESCAPE -> escape = if (char == '\\') Escape.NORMAL else Escape.OSC
        }
    }

    private fun appendTail(char: Char) {
        tail.append(char)
        if (tail.length > MAX_TAIL_CHARS) tail.delete(0, tail.length - MAX_TAIL_CHARS)
    }

    private fun flushFrame() {
        val frame = tail.toString().trim()
        tail.setLength(0)
        if (frame.isEmpty()) return
        handle(frame)
    }

    /** Applies one frame and tracks whether the burst is still one apt/dpkg run. */
    private fun handle(frame: String) {
        if (PREPARE.matches(frame)) {
            openRun()
            phase = PackagePhase.PREPARE
            percent = null
            matched()
            return
        }
        SUMMARY.find(frame)?.let { match ->
            openRun()
            val upgraded = match.groupValues[1].toIntOrNull() ?: 0
            val installed = match.groupValues[2].toIntOrNull() ?: 0
            if (upgraded + installed > 0) total = upgraded + installed
            return
        }
        DOWNLOAD_COMPLETE.find(frame)?.let {
            // During dpkg the download is already over; only a fetch-only run ends here.
            if (!sawDpkgFrame) finished = true
            return
        }
        GET_ITEM.find(frame)?.let { match ->
            openRun()
            phase = PackagePhase.DOWNLOAD
            percent = null
            downloadIndex = maxOf(downloadIndex, match.groupValues[1].toIntOrNull() ?: downloadIndex)
            matched()
            return
        }
        WORKING.find(frame)?.let { match ->
            if (!burstOpen) return
            phase = PackagePhase.DOWNLOAD
            percent = match.groupValues[1].toIntOrNull()
            matched()
            return
        }
        DOWNLOAD_ITEM.find(frame)?.let { match ->
            if (!burstOpen) return
            phase = PackagePhase.DOWNLOAD
            packageName = match.groupValues[3]
            percent = match.groupValues[5].toIntOrNull()
            downloadIndex = maxOf(downloadIndex, match.groupValues[2].toIntOrNull() ?: downloadIndex)
            matched()
            return
        }
        if (!burstOpen) return
        if (PREPARING_UNPACK.find(frame) != null) {
            phase = PackagePhase.UNPACK
            percent = null
            sawDpkgFrame = true
            matched()
            return
        }
        UNPACKING.find(frame)?.let { match ->
            phase = PackagePhase.UNPACK
            packageName = match.groupValues[1]
            percent = null
            sawDpkgFrame = true
            matched()
            return
        }
        SETTING_UP.find(frame)?.let { match ->
            phase = PackagePhase.CONFIGURE
            packageName = match.groupValues[1]
            percent = null
            configured += 1
            sawDpkgFrame = true
            matched()
            return
        }
        TRIGGERS.find(frame)?.let { match ->
            phase = PackagePhase.TRIGGERS
            packageName = match.groupValues[1]
            percent = null
            sawDpkgFrame = true
            matched()
        }
    }

    private fun matched() {
        lastMatchAt = clock()
        matchedFrames += 1
    }
}
