package com.termux.app.data.help

import com.termux.app.domain.help.ManPageKey
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpManPageScannerTest {

    private fun tempPrefix(): File = Files.createTempDirectory("help-man-scan").toFile()

    private fun write(file: File, content: String = ".TH TEST 1"): File {
        file.parentFile?.mkdirs()
        file.writeText(content)
        return file
    }

    private fun cleanUp(prefix: File) {
        // Clear read-only or link entries before recursive delete where needed.
        prefix.deleteRecursively()
    }

    @Test
    fun `scanner returns sorted valid pages without descriptions`() {
        val prefix = tempPrefix()
        try {
            val man = File(prefix, "share/man")
            val foo = write(File(man, "man1/foo.1"))
            val beta = write(File(man, "man1/Beta.1.gz"))
            val alpha = write(File(man, "man1/alpha.1"))
            val bar = write(File(man, "man3/bar.3.gz"))
            val zeta = write(File(man, "man8/zeta.8"))
            write(File(man, "man1/bad.9"))
            write(File(man, "man1/notes.txt"))
            write(File(man, "man1/.hidden.1"))
            File(man, "man1/dir.1").mkdirs()

            val entries = HelpManPageScanner(prefix).scan()

            assertEquals(
                listOf(
                    ManPageKey("alpha", 1),
                    ManPageKey("Beta", 1),
                    ManPageKey("foo", 1),
                    ManPageKey("bar", 3),
                    ManPageKey("zeta", 8),
                ),
                entries.map { it.key },
            )
            assertEquals(alpha.canonicalPath, entries[0].path)
            assertEquals(beta.canonicalPath, entries[1].path)
            assertEquals(foo.canonicalPath, entries[2].path)
            assertEquals(bar.canonicalPath, entries[3].path)
            assertEquals(zeta.canonicalPath, entries[4].path)
            assertTrue(entries.all { it.description == null })
        } finally {
            cleanUp(prefix)
        }
    }

    @Test
    fun `scanner keeps one entry per key when duplicate extensions exist`() {
        val prefix = tempPrefix()
        try {
            val man = File(prefix, "share/man")
            val plain = write(File(man, "man1/tool.1"))
            write(File(man, "man1/tool.1.gz"))

            val entries = HelpManPageScanner(prefix).scan()

            assertEquals(1, entries.size)
            assertEquals(ManPageKey("tool", 1), entries.single().key)
            assertEquals(plain.canonicalPath, entries.single().path)
        } finally {
            cleanUp(prefix)
        }
    }

    @Test
    fun `scanner keeps distinct sections for the same page name`() {
        val prefix = tempPrefix()
        try {
            val man = File(prefix, "share/man")
            val one = write(File(man, "man1/dup.1"))
            val three = write(File(man, "man3/dup.3"))

            val entries = HelpManPageScanner(prefix).scan()

            assertEquals(
                listOf(ManPageKey("dup", 1), ManPageKey("dup", 3)),
                entries.map { it.key },
            )
            assertEquals(one.canonicalPath, entries[0].path)
            assertEquals(three.canonicalPath, entries[1].path)
        } finally {
            cleanUp(prefix)
        }
    }

    @Test
    fun `scanner tolerates missing man directories and non-files`() {
        val prefix = tempPrefix()
        try {
            assertTrue(HelpManPageScanner(prefix).scan().isEmpty())
            File(prefix, "share/man/man1").mkdirs()
            assertTrue(HelpManPageScanner(prefix).scan().isEmpty())
            write(File(prefix, "share/man/man2/readme.txt"))
            assertTrue(HelpManPageScanner(prefix).scan().isEmpty())
        } finally {
            cleanUp(prefix)
        }
    }

    @Test
    fun `scanner rejects symlinks escaping the man root`() {
        val prefix = tempPrefix()
        val outside = tempPrefix()
        try {
            val outsidePage = write(File(outside, "escape.1"))
            val man = File(prefix, "share/man")
            File(man, "man1").mkdirs()
            val link = File(man, "man1/escape.1")
            val symlinkSupported = try {
                Files.createSymbolicLink(link.toPath(), outsidePage.toPath())
                true
            } catch (_: UnsupportedOperationException) {
                false
            } catch (_: java.io.IOException) {
                false
            }

            if (symlinkSupported) {
                assertTrue(HelpManPageScanner(prefix).scan().isEmpty())
            }
        } finally {
            cleanUp(prefix)
            cleanUp(outside)
        }
    }

    @Test
    fun `scanner accepts a symlink whose canonical target stays inside the man root`() {
        val prefix = tempPrefix()
        try {
            val man = File(prefix, "share/man")
            val target = write(File(man, "man1/real.1"))
            val link = File(man, "man1/alias.1")
            val symlinkSupported = try {
                Files.createSymbolicLink(link.toPath(), target.toPath())
                true
            } catch (_: UnsupportedOperationException) {
                false
            } catch (_: java.io.IOException) {
                false
            }

            if (symlinkSupported) {
                val entries = HelpManPageScanner(prefix).scan()
                assertEquals(listOf(ManPageKey("alias", 1)), entries.map { it.key })
                assertEquals(target.canonicalPath, entries.single().path)
            }
        } finally {
            cleanUp(prefix)
        }
    }

    @Test
    fun `scanner does not follow a man directory symlink outside the root`() {
        val prefix = tempPrefix()
        val outside = tempPrefix()
        try {
            val outsideMan = File(outside, "man1")
            write(File(outsideMan, "evil.1"))
            val man = File(prefix, "share/man")
            man.mkdirs()
            val supported = try {
                Files.createSymbolicLink(File(man, "man1").toPath(), outsideMan.toPath())
                true
            } catch (_: UnsupportedOperationException) {
                false
            } catch (_: java.io.IOException) {
                false
            }

            if (supported) {
                assertTrue(HelpManPageScanner(prefix).scan().isEmpty())
            }
        } finally {
            cleanUp(prefix)
            cleanUp(outside)
        }
    }
}
