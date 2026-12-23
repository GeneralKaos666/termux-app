package com.termux.app.data.backup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupSnapshotReaderTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var defaultRoot: File
    private lateinit var config: File
    private lateinit var home: File

    private fun setUp() {
        home = temp.newFolder("home")
        defaultRoot = File(home, "termux-backups").apply { mkdirs() }
        config = File(temp.newFolder("config"), "config.json")
    }

    private fun reader(root: File = defaultRoot, free: (File) -> Long = { 1024L }) =
        BackupSnapshotReader(root, config, home, free)

    private fun backup(name: String, date: String = "2026-12-10T07:00:04", packages: Int = 2): File {
        val dir = File(defaultRoot, name).apply { mkdirs() }
        File(dir, "manifest.json").writeText(
            """{"name":"$name","date":"$date","label":"pre","version":"1.4.0","compression":"gz",""" +
                """"files":{"home":{"archive":"home.tar.gz","size":10,"checksum":"${"a".repeat(64)}"},""" +
                """"usr_etc":{"archive":"usr_etc.tar.gz","size":5,"checksum":"${"b".repeat(64)}"}},""" +
                """"packages":${(1..packages).joinToString(prefix = "[", postfix = "]") { "\"p$it\"" }}}""",
        )
        return dir
    }

    @Test
    fun `missing config uses termux-sync defaults`() {
        setUp()

        val cfg = reader().config()

        assertEquals("local", cfg.storage)
        assertEquals(defaultRoot, cfg.localPath)
        assertEquals("gz", cfg.compression)
        assertEquals(5, cfg.maxBackups)
        assertNull(reader().list()!!.entries.firstOrNull())
    }

    @Test
    fun `invalid config falls back to defaults`() {
        setUp()
        config.writeText("not json")

        val cfg = reader().config()

        assertEquals("local", cfg.storage)
        assertEquals(defaultRoot, cfg.localPath)
        assertEquals("gz", cfg.compression)
        assertEquals(5, cfg.maxBackups)
    }

    @Test
    fun `config expands tilde and reads fields`() {
        setUp()
        config.writeText(
            """{"storage":"github","local_path":"~/other","github_repo":"me/backups","github_branch":"dev","compression":"xz","max_backups":3}""",
        )

        val cfg = reader().config()

        assertEquals("github", cfg.storage)
        assertEquals(File(home, "other"), cfg.localPath)
        assertEquals("me/backups", cfg.githubRepo)
        assertEquals("dev", cfg.githubBranch)
        assertEquals("xz", cfg.compression)
        assertEquals(3, cfg.maxBackups)
    }

    @Test
    fun `local list uses valid manifests matching the directory name`() {
        setUp()
        backup("termux_backup_20261210_070004")
        File(defaultRoot, "not-a-backup").apply { mkdirs() }
        File(defaultRoot, "termux_backup_20261210_070005").mkdirs() // no manifest
        val mismatched = backup("termux_backup_20261210_070006")
        File(mismatched, "manifest.json").writeText(File(mismatched, "manifest.json").readText().replace("termux_backup_20261210_070006", "other"))
        val badShape = File(defaultRoot, "termux_backup_20261210_070007").apply { mkdirs() }
        File(badShape, "manifest.json").writeText("""{"name":"termux_backup_20261210_070007","files":[]}""")

        val list = reader().list()!!

        assertEquals(listOf("termux_backup_20261210_070004"), list.entries.map { it.name })
    }

    @Test
    fun `list is newest-name-first and maps manifest fields`() {
        setUp()
        backup("termux_backup_20261209_070004", packages = 2)
        backup("termux_backup_20261210_070004", packages = 3)

        val entries = reader().list()!!.entries

        assertEquals(listOf("termux_backup_20261210_070004", "termux_backup_20261209_070004"), entries.map { it.name })
        val first = entries.first()
        assertEquals("2026-12-10T07:00:04", first.createdAt)
        assertEquals("pre", first.label)
        assertEquals(15L, first.sizeBytes)
        assertEquals(3, first.packages)
        assertEquals("1.4.0", first.version)
        assertEquals("gz", first.compression)
    }

    @Test
    fun `manifest size ignores negative and boolean sizes`() {
        setUp()
        val dir = File(defaultRoot, "termux_backup_x").apply { mkdirs() }
        File(dir, "manifest.json").writeText(
            """{"name":"termux_backup_x","date":"d","files":{"home":{"archive":"home.tar.gz","size":7,"checksum":"x"},"other":{"archive":"x.tar.gz","size":-3,"checksum":"x"},"bad":{"archive":"b.tar.gz","size":true,"checksum":"x"}},"packages":[]}""",
        )

        val entry = reader().list()!!.entries.single()
        assertEquals(7L, entry.sizeBytes)
        assertEquals("d", entry.createdAt)
    }

    @Test
    fun `local status reports root writable storage and free space`() {
        setUp()
        backup("termux_backup_20261210_070004")

        val status = reader(free = { 4096L }).status(1)

        assertEquals("local", status.backend)
        assertEquals(defaultRoot.path, status.target)
        assertEquals(true, status.writable)
        assertEquals(true, status.storageAccess)
        assertEquals(1, status.backups)
        assertEquals("gz", status.compression)
        assertEquals(5, status.keep)
        assertEquals(4096L, status.freeSpaceBytes)
    }

    @Test
    fun `local status uses configured compression and max backups`() {
        setUp()
        config.writeText("""{"storage":"local","local_path":"${defaultRoot.path}","compression":"bz2","max_backups":2}""")

        val status = reader().status(0)

        assertEquals("bz2", status.compression)
        assertEquals(2, status.keep)
    }

    @Test
    fun `remote backends have null local fields and list returns null`() {
        setUp()
        config.writeText("""{"storage":"github","github_repo":"me/backups","github_branch":"main","compression":"gz","max_backups":4}""")
        val github = reader()
        val githubStatus = github.status(3)
        assertNull(github.list())
        assertEquals("github", githubStatus.backend)
        assertEquals("me/backups (main)", githubStatus.target)
        assertEquals(3, githubStatus.backups)
        assertNull(githubStatus.writable)
        assertNull(githubStatus.storageAccess)
        assertNull(githubStatus.freeSpaceBytes)

        config.writeText("""{"storage":"gdrive","gdrive_folder_id":"folder-1"}""")
        val gdriveStatus = reader().status(0)
        assertEquals("gdrive", gdriveStatus.backend)
        assertEquals("folder-1", gdriveStatus.target)
        assertNull(gdriveStatus.freeSpaceBytes)

        config.writeText("""{"storage":"gdrive","gdrive_folder_id":""}""")
        assertEquals("(root)", reader().status(0).target)
    }

    @Test
    fun `missing root with unwritable parent reports no storage access`() {
        setUp()
        defaultRoot.delete()
        val reachable = BackupSnapshotReader(File("/proc/termux-sync-missing"), config, home) { 0L }
        val status = reachable.status(0)
        assertFalse(status.writable == true)
        assertFalse(status.storageAccess == true)
    }

    @Test
    fun `free space failure falls back to zero`() {
        setUp()
        assertEquals(0L, reader(free = { throw IllegalStateException("statfs") }).status(0).freeSpaceBytes)
    }
}
