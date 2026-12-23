package com.termux.app.domain.backup

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SafBackupNameTest {

    private val now = Instant.parse("2026-12-10T07:00:00Z")

    @Test
    fun `safe manifest name is preserved`() {
        assertEquals("termux_backup_1", SafBackupName.destination("termux_backup_1", null, now))
        assertEquals("my-backup.2", SafBackupName.destination("my-backup.2", "2026-01-01T00:00:00Z", now))
    }

    @Test
    fun `missing or unsafe manifest name is synthesized from date or now`() {
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC).format(now)
        assertEquals("termux_backup_20250101_010203", SafBackupName.destination("../x", "2025-01-01T01:02:03Z", now))
        assertEquals("termux_backup_$stamp", SafBackupName.destination(null, "bad", now))
        assertEquals("termux_backup_$stamp", SafBackupName.destination("..", null, now))
        assertEquals("termux_backup_$stamp", SafBackupName.destination("a/b", null, now))
    }

    @Test
    fun `collision appends numeric suffix`() {
        assertEquals("x-2", SafBackupName.collision("x", setOf("x")))
        assertEquals("x-3", SafBackupName.collision("x", setOf("x", "x-2")))
        assertEquals("x", SafBackupName.collision("x", emptySet()))
    }

    @Test
    fun `sanitize reduces unsafe display names`() {
        assertEquals("my-backup", SafBackupName.sanitize(" my//backup "))
    }
}
