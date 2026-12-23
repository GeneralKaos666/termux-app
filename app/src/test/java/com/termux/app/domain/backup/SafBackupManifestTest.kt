package com.termux.app.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SafBackupManifestTest {

    private val hash = "a".repeat(64)

    private fun manifest(
        files: String = """{"home":{"archive":"home.tar.gz","size":10,"checksum":"$hash"}}""",
        packages: String = """["pkg-a"]""",
        extra: String = "",
    ) = """{"name":"termux_backup_1","date":"2026-12-10T07:00:00",$extra"files":$files,"packages":$packages}"""

    @Test
    fun `valid manifest parses name date and archives`() {
        val parsed = SafBackupManifest.parse(manifest())

        assertEquals("termux_backup_1", parsed.name)
        assertEquals("2026-12-10T07:00:00", parsed.createdAt)
        assertEquals(listOf(SafArchiveEntry("home.tar.gz", hash, 10L)), parsed.archives)
    }

    @Test
    fun `unknown keys are allowed`() {
        val parsed = SafBackupManifest.parse(manifest(extra = "\"label\":\"pre\",\"version\":\"1.4.0\","))
        assertEquals("termux_backup_1", parsed.name)
    }

    @Test
    fun `invalid manifest shapes are rejected`() {
        val bad = listOf(
            "not json",
            """{"files":{},"packages":[]}""",
            manifest(files = """{"home":{"archive":"../evil.tar.gz","size":1,"checksum":"$hash"}}"""),
            manifest(files = """{"home":{"archive":"home.tar.gz","size":1,"checksum":"bad"}}"""),
            manifest(files = """{"home":{"archive":"home.tar.gz","size":-1,"checksum":"$hash"}}"""),
            manifest(files = """{"home":{"archive":"home.tar.gz","size":true,"checksum":"$hash"}}"""),
            manifest(packages = """["pkg",1]"""),
        )
        bad.forEach { text ->
            assertThrows(InvalidBackupException::class.java) { SafBackupManifest.parse(text) }
        }
    }
}
