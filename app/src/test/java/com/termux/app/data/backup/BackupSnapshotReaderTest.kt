package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The file-backed status/list the screen uses instead of a shell session. */
class BackupSnapshotReaderTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var root: File
    private lateinit var config: File

    private fun reader(free: (File) -> Long = { 1024L }) = BackupSnapshotReader(root, config, free)

    private fun setUp() {
        root = temporaryFolder.newFolder("backups")
        config = File(temporaryFolder.newFolder("config"), "config")
    }

    /** A complete backup directory: the SHA256SUMS file and one archive. */
    private fun backup(name: String, archiveBytes: Int = 10, packages: Int = 2): File {
        val dir = File(root, name).apply { mkdirs() }
        File(dir, "SHA256SUMS").writeText("sums")
        File(dir, "home.tar.gz").writeBytes(ByteArray(archiveBytes))
        if (packages > 0) File(dir, "packages.txt").writeText("a\nb\n".take(packages * 2))
        return dir
    }

    @Test
    fun onlyDirectoriesWithSumsAndABackupNameAreListed() {
        setUp()
        backup("termux_backup_20261210_070004")
        File(root, "not-a-backup").apply { mkdirs() }
        File(root, "termux_backup_20261210_070005").apply { mkdirs() } // no SHA256SUMS

        val entries = reader().list().entries

        assertEquals(listOf("termux_backup_20261210_070004"), entries.map { it.name })
    }

    @Test
    fun aSafetyArchiveIsItsOwnKind() {
        setUp()
        backup("safety_pre_restore_20261210_070004")

        assertEquals(BackupKind.SAFETY, reader().list().entries.single().kind)
    }

    @Test
    fun sizeIsTheSumOfTheArchives() {
        setUp()
        val dir = backup("termux_backup_20261210_070004", archiveBytes = 10)
        File(dir, "etc.tar.gz").writeBytes(ByteArray(5))
        File(dir, "SHA256SUMS").writeText("not an archive")

        assertEquals(15L, reader().list().entries.single().sizeBytes)
    }

    @Test
    fun theTimestampComesFromTheName() {
        setUp()
        backup("termux_backup_20261210_070004")

        assertEquals("2026-12-10T07:00:04Z", reader().list().entries.single().createdAt)
    }

    @Test
    fun aHandMadeNameHasNoTimestamp() {
        setUp()
        backup("termux_backup_handmade")

        assertEquals("unknown", reader().list().entries.single().createdAt)
    }

    @Test
    fun packagesAreCountedFromTheList() {
        setUp()
        backup("termux_backup_20261210_070004", packages = 2)

        assertEquals(2, reader().list().entries.single().packages)
    }

    @Test
    fun statusCountsTheBackupsAndReportsTheRoot() {
        setUp()
        backup("termux_backup_20261210_070004")

        val status = reader().status()

        assertEquals(root.path, status.root)
        assertEquals(1, status.backups)
        assertTrue(status.writable)
        assertTrue(status.storageAccess)
    }

    @Test
    fun statusFallsBackToTheCliDefaults() {
        setUp()

        val status = reader().status()

        assertEquals("gz", status.compression)
        assertEquals(5, status.keep)
    }

    @Test
    fun statusReadsTheConfiguredCompressionAndKeep() {
        setUp()
        config.writeText("compression=xz\nkeep=3\n")

        val status = reader().status()

        assertEquals("xz", status.compression)
        assertEquals(3, status.keep)
    }

    @Test
    fun aConfiguredRootWinsOverTheDefault() {
        setUp()
        val other = File(temporaryFolder.newFolder("other"), "termux-backups").apply { mkdirs() }
        config.writeText("root=${other.path}\n")

        assertEquals(other.path, reader().list().root)
    }

    @Test
    fun aMissingRootIsReportedWithoutStorageAccess() {
        setUp()
        root.delete()
        val unreachable = File("/proc/termux-backup-unreachable")
        val reader = BackupSnapshotReader(unreachable, config) { 0L }

        val status = reader.status()

        assertFalse(status.writable)
        assertFalse(status.storageAccess)
        assertEquals(0, status.backups)
    }

    @Test
    fun aFailedFreeSpaceProbeReportsZeroInsteadOfThrowing() {
        setUp()

        val status = BackupSnapshotReader(root, config) { throw IllegalStateException("no statfs") }.status()

        assertEquals(0L, status.freeSpaceBytes)
    }
}
