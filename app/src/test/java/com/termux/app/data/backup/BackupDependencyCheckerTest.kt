package com.termux.app.data.backup

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupDependencyCheckerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun python(): File = temp.newFile("python3").apply {
        Files.setPosixFilePermissions(toPath(), PosixFilePermissions.fromString("rwx------"))
    }

    @Test
    fun `missing python reports missing python without probing`() {
        var probed = false
        val checker = BackupDependencyChecker(temp.root.resolve("nope")) {
            probed = true
            true
        }

        assertEquals(DependencyStatus.MissingPython, checker.check())
        assertEquals(false, probed)
    }

    @Test
    fun `non executable python reports missing python`() {
        val file = temp.newFile("python3")

        assertEquals(DependencyStatus.MissingPython, BackupDependencyChecker(file) { true }.check())
    }

    @Test
    fun `probe false is missing rich and true is ready`() {
        val python = python()

        assertEquals(DependencyStatus.MissingRich, BackupDependencyChecker(python) { false }.check())
        assertEquals(DependencyStatus.Ready, BackupDependencyChecker(python) { true }.check())
    }

    @Test
    fun `probe exception becomes failed with its message`() {
        val checker = BackupDependencyChecker(python()) { throw IllegalStateException("boom") }

        assertEquals(DependencyStatus.Failed("boom"), checker.check())
    }
}
