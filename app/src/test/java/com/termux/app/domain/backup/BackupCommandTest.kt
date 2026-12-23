package com.termux.app.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BackupCommandTest {

    @Test
    fun `backup argv is the label and json events only`() {
        assertEquals(
            listOf("backup", "--label", "pre-upgrade", "--json-events"),
            BackupCommand.Backup("pre-upgrade").argv(),
        )
        assertEquals(listOf("backup", "--json-events"), BackupCommand.Backup(null).argv())
        assertEquals(listOf("backup", "--json-events"), BackupCommand.Backup("").argv())
    }

    @Test
    fun `restore argv carries name and never yes`() {
        val argv = BackupCommand.Restore("termux_backup_20260101_000000").argv()
        assertEquals(
            listOf("restore", "--name", "termux_backup_20260101_000000", "--json-events"),
            argv,
        )
        assertEquals(false, "--yes" in argv)
    }

    @Test
    fun `delete requires yes in events mode`() {
        assertEquals(
            listOf("delete", "--name", "x", "--yes", "--json-events"),
            BackupCommand.Delete("x").argv(),
        )
    }

    @Test
    fun `list argv has json events`() {
        assertEquals(listOf("list", "--json-events"), BackupCommand.ListBackups.argv())
    }

    @Test
    fun `subcommand matches each variant`() {
        assertEquals("backup", BackupCommand.Backup("x").subcommand)
        assertEquals("restore", BackupCommand.Restore("x").subcommand)
        assertEquals("delete", BackupCommand.Delete("x").subcommand)
        assertEquals("list", BackupCommand.ListBackups.subcommand)
    }

    @Test
    fun `label validation rejects separators and overlong labels`() {
        assertNull(BackupCommand.labelError("pre-upgrade_2026.1"))
        assertNotNull(BackupCommand.labelError(""))
        assertNotNull(BackupCommand.labelError("bad/label"))
        assertNotNull(BackupCommand.labelError("bad label"))
        assertNotNull(BackupCommand.labelError("a".repeat(49)))
        assertNull(BackupCommand.labelError("a".repeat(48)))
    }
}
