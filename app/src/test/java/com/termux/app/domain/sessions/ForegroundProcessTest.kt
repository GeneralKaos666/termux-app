package com.termux.app.domain.sessions

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ForegroundProcessTest {

    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun `parses the comm after the last paren`() {
        assertEquals(
            "my (odd) shell",
            parseStatComm("42 (my (odd) shell) S 1 42 42 0 -1"),
        )
    }

    @Test
    fun `parses the foreground process group`() {
        assertEquals(77, parseTpgid("42 (bash) S 1 42 42 0 77"))
        assertEquals(-1, parseTpgid("42 (bash) S 1 42 42 0 -1"))
    }

    @Test
    fun `pid below one is absent`() {
        assertNull(readForegroundCommand(0))
        assertNull(readForegroundCommand(-1))
    }

    @Test
    fun `missing proc entry is absent`() {
        assertNull(readForegroundCommand(424242, temporary.root))
    }

    @Test
    fun `returns the leader of the foreground group`() {
        val pid = 42
        val procRoot = temporary.root
        // state, ppid, pgrp, session, tty, tpgid
        writeFile(procRoot, pid, "stat", "42 (bash) S 1 42 42 0 78")
        writeFile(procRoot, 78, "stat", "78 (npm) S 42 42 42 0 78")

        assertEquals("npm", readForegroundCommand(pid, procRoot))
    }

    @Test
    fun `the shell's own group is not a command`() {
        val pid = 42
        val procRoot = temporary.root
        writeFile(procRoot, pid, "stat", "42 (bash) S 1 42 42 0 42")

        assertNull(readForegroundCommand(pid, procRoot))
    }

    @Test
    fun `a session without a terminal has no foreground group`() {
        val pid = 42
        val procRoot = temporary.root
        writeFile(procRoot, pid, "stat", "42 (bash) S 1 42 42 0 -1")

        assertNull(readForegroundCommand(pid, procRoot))
    }

    @Test
    fun `a vanished group leader is absent`() {
        val pid = 42
        val procRoot = temporary.root
        writeFile(procRoot, pid, "stat", "42 (bash) S 1 42 42 0 78")

        assertNull(readForegroundCommand(pid, procRoot))
    }

    private fun writeFile(root: File, pid: Int, relative: String, content: String) {
        val file = File(root, "$pid/$relative")
        file.parentFile?.mkdirs()
        file.writeText(content)
    }
}
