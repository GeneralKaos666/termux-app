package com.termux.app.ui.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.GZIPInputStream

/** The single-file archive the Share action produces. */
class BackupArchiveTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun theArchiveKeepsTheEntryName() {
        assertEquals("2026-12-09_1200.tar.gz", BackupArchive.archiveName("2026-12-09_1200"))
    }

    @Test
    fun theArchiveNameIsStableForTheSameEntry() {
        assertEquals(BackupArchive.archiveName("b1"), BackupArchive.archiveName("b1"))
    }

    @Test
    fun theArchiveContainsTheEntryDirectoryAndItsFiles() {
        val root = temporaryFolder.newFolder("root")
        val entry = File(root, "b1").apply { mkdirs() }
        File(entry, "home.txt").writeText("payload")

        val target = File(temporaryFolder.root, "b1.tar.gz")
        BackupArchive.write(entry, target)

        val names = tarEntryNames(target)
        assertEquals(listOf("b1/", "b1/home.txt"), names)
        assertTrue(target.length() > 0)
    }

    @Test
    fun theSourceDirectoryIsLeftInPlace() {
        val root = temporaryFolder.newFolder("root")
        val entry = File(root, "b1").apply { mkdirs() }
        File(entry, "home.txt").writeText("payload")

        BackupArchive.write(entry, File(temporaryFolder.root, "b1.tar.gz"))

        assertTrue(File(entry, "home.txt").exists())
    }

    @Test
    fun theArchiveHandlesANameLongerThanTheTarNameField() {
        // SafBackupName allows 120 characters; `<name>/<member>` exceeds the 100-byte ustar name.
        val longName = "b".repeat(120)
        val root = temporaryFolder.newFolder("root")
        val entry = File(root, longName).apply { mkdirs() }
        File(entry, "home.tar.gz").writeText("payload")

        val target = File(temporaryFolder.root, "long.tar.gz")
        BackupArchive.write(entry, target)

        val names = tarEntryNames(target)
        assertEquals(listOf("$longName/", "$longName/home.tar.gz"), names)
    }

    /** The file names in the tar, skipping padding and the two end-of-archive blocks. */
    private fun tarEntryNames(archive: File): List<String> {
        val names = ArrayList<String>()
        GZIPInputStream(archive.inputStream()).use { input ->
            val header = ByteArray(512)
            while (true) {
                var read = 0
                while (read < 512) {
                    val count = input.read(header, read, 512 - read)
                    if (count <= 0) return names
                    read += count
                }
                if (header.all { it.toInt() == 0 }) return names

                val name = String(header, 0, 100, Charsets.UTF_8).trimEnd('\u0000')
                val prefix = String(header, 345, 155, Charsets.UTF_8).trimEnd('\u0000')
                names.add(if (prefix.isEmpty()) name else "$prefix/$name")
                val size = String(header, 124, 11, Charsets.US_ASCII).trim().toLong(8)
                var skip = (size + 511) / 512 * 512
                while (skip > 0) {
                    val count = input.skip(skip)
                    if (count <= 0) return names
                    skip -= count
                }
            }
        }
        return names
    }
}
