package com.termux.app.domain.backup

import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupProgressTest {

    private fun lines(vararg events: String) = events.joinToString("\n")

    @Test
    fun `backup stages and result parse into terminal success`() {
        val progress = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","name":"termux_backup_1","storage":"local"}""",
                """{"v":2,"event":"stage","id":"packages","label":"Collecting packages","state":"start","index":1,"total":4}""",
                """{"v":2,"event":"progress","stage":"archive","current":10,"total":20,"detail":"Home"}""",
                """{"v":2,"event":"result","ok":true,"name":"termux_backup_1","size":12,"packages":3,"archives":2,"verified":null,"storage":"local"}""",
            ),
        )

        val state = progress.state as BackupRunState.Finished
        assertEquals("backup", state.command)
        assertEquals(0, state.exitCode)
        assertTrue(state.ok)
        assertFalse(state.cancelled)
        assertEquals("termux_backup_1", progress.result?.name)
        assertEquals(12L, progress.result?.sizeBytes)
        assertEquals(3, progress.result?.packages)
        assertEquals(2, progress.result?.archives)
        assertEquals("local", progress.result?.storage)
        assertNull(progress.pendingGate)
    }

    @Test
    fun `stage updates the running phase`() {
        val progress = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","name":"termux_backup_1","storage":"local"}""",
                """{"v":2,"event":"stage","id":"archive","label":"Archiving directories","state":"start","index":2,"total":4}""",
            ),
        )

        val state = progress.state as BackupRunState.Running
        assertEquals("backup", state.command)
        assertEquals(BackupStage.ARCHIVE, state.stage)
        assertEquals("Archiving directories", state.stageLabel)
    }

    @Test
    fun `error event carries message hint and exit code`() {
        val progress = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"delete","target":"x","name":"x","storage":"local"}""",
                """{"v":2,"event":"error","message":"Upload failed","hint":"Check token","exit_code":1}""",
            ),
        )

        val state = progress.state as BackupRunState.Finished
        assertEquals("delete", state.command)
        assertEquals(1, state.exitCode)
        assertFalse(state.ok)
        assertEquals(BackupError("Upload failed", "Check token", 1), progress.error)
    }

    @Test
    fun `cancelled declined exits zero but is cancelled while interrupted exits 130`() {
        val declined = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""",
                """{"v":2,"event":"cancelled","reason":"declined"}""",
            ),
        )
        val declinedState = declined.state as BackupRunState.Finished
        assertEquals(0, declinedState.exitCode)
        assertFalse(declinedState.ok)
        assertTrue(declinedState.cancelled)
        assertEquals("declined", declined.cancelledReason)

        val interrupted = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""",
                """{"v":2,"event":"cancelled","reason":"interrupted"}""",
            ),
        )
        val interruptedState = interrupted.state as BackupRunState.Finished
        assertEquals(130, interruptedState.exitCode)
        assertTrue(interruptedState.cancelled)
    }

    @Test
    fun `restore plan waits for RESTORE and exposes plan fields`() {
        val progress = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","target":"termux_backup_1","name":"termux_backup_1","storage":"local"}""",
                """{"v":2,"event":"plan","name":"termux_backup_1","date":"2026-12-10T04:15:00","label":"pre","storage":"local","versions":{"backup":"1.4.0","current":"1.4.0"},"packages":1947,"to_install":120,"already_installed":1827,"device_only":210,"diff_available":true,"archives":["home.tar.gz","usr_etc.tar.gz"],"size":239,"checksums":"pending"}""",
                """{"v":2,"event":"package_diff","category":"to_install","part":1,"parts":2,"packages":["pkg-a","pkg-b"]}""",
            ),
        )

        assertEquals(ConfirmationGate.RESTORE, progress.pendingGate)
        val plan = progress.plan!!
        assertEquals("termux_backup_1", plan.name)
        assertEquals("2026-12-10T04:15:00", plan.date)
        assertEquals("pre", plan.label)
        assertEquals("local", plan.storage)
        assertEquals(1947, plan.packages)
        assertEquals(120, plan.toInstall)
        assertEquals(1827, plan.alreadyInstalled)
        assertEquals(210, plan.deviceOnly)
        assertTrue(plan.diffAvailable)
        assertEquals(239L, plan.sizeBytes)
        assertEquals("1.4.0", plan.backupVersion)
        assertEquals("1.4.0", plan.currentVersion)
    }

    @Test
    fun `plan without diff leaves diff counts null`() {
        val progress = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""",
                """{"v":2,"event":"plan","name":"x","date":"","label":"","storage":"local","versions":{"backup":"1.4.0","current":"1.4.0"},"packages":0,"diff_available":false,"archives":[],"size":0,"checksums":"pending"}""",
            ),
        )

        val plan = progress.plan!!
        assertFalse(plan.diffAvailable)
        assertNull(plan.toInstall)
        assertNull(plan.alreadyInstalled)
        assertNull(plan.deviceOnly)
        assertEquals(ConfirmationGate.RESTORE, progress.pendingGate)
    }

    @Test
    fun `restore progress stage clears RESTORE and autorun waits for AUTORUN`() {
        val afterRestore = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""",
                """{"v":2,"event":"plan","name":"x","date":"","label":"","storage":"local","versions":{"backup":"1.4.0","current":"1.4.0"},"packages":0,"diff_available":false,"archives":[],"size":0,"checksums":"pending"}""",
                """{"v":2,"event":"stage","id":"verify","label":"Verify","state":"start","index":3,"total":7}""",
            ),
        )
        assertNull(afterRestore.pendingGate)

        val waitingAutorun = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""",
                """{"v":2,"event":"plan","name":"x","date":"","label":"","storage":"local","versions":{"backup":"1.4.0","current":"1.4.0"},"packages":0,"diff_available":false,"archives":[],"size":0,"checksums":"pending"}""",
                """{"v":2,"event":"stage","id":"verify","label":"Verify","state":"start","index":3,"total":7}""",
                """{"v":2,"event":"verify","state":"ok","details":"home.tar.gz abc"}""",
                """{"v":2,"event":"autorun","files":["~/.bashrc","${'$'}PREFIX/etc/profile"]}""",
            ),
        )
        assertEquals(ConfirmationGate.AUTORUN, waitingAutorun.pendingGate)
        assertEquals(listOf("~/.bashrc", "\$PREFIX/etc/profile"), waitingAutorun.autorunFiles)
    }

    @Test
    fun `empty autorun has no second gate and extraction clears AUTORUN`() {
        val empty = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""",
                """{"v":2,"event":"autorun","files":[]}""",
            ),
        )
        assertNull(empty.pendingGate)

        val extracted = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"restore","name":"x","storage":"local"}""",
                """{"v":2,"event":"autorun","files":["~/.bashrc"]}""",
                """{"v":2,"event":"autorun","files":["~/.bashrc"]}""",
                """{"v":2,"event":"stage","id":"extract:home","label":"Home","state":"start","index":4,"total":7}""",
            ),
        )
        assertNull(extracted.pendingGate)
    }

    @Test
    fun `list events parse entries in order`() {
        val progress = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"backup","name":"b2","date":"2026-12-10T04:15:00","label":"new","packages":3,"size":20,"version":"1.4.0","compression":"GZ"}""",
                """{"v":2,"event":"backup","name":"b1","date":"2026-12-09T04:15:00","label":"","packages":2,"size":10,"version":"1.4.0","compression":"xz"}""",
                """{"v":2,"event":"result","ok":true,"count":2}""",
            ),
        )

        assertEquals(2, progress.entries.size)
        assertEquals("b2", progress.entries[0].name)
        assertEquals("new", progress.entries[0].label)
        assertEquals(3, progress.entries[0].packages)
        assertEquals(20L, progress.entries[0].sizeBytes)
        assertEquals("GZ", progress.entries[0].compression)
        assertEquals("1.4.0", progress.entries[0].version)
        assertEquals("b1", progress.entries[1].name)
        assertTrue((progress.state as BackupRunState.Finished).ok)
    }

    @Test
    fun `unknown fields and events are ignored`() {
        val progress = BackupProgressParser.parse(
            lines(
                """{"v":2,"event":"start","command":"backup","extra":{"a":1}}""",
                """{"v":2,"event":"future_thing","payload":true}""",
                """{"v":2,"event":"stage","id":"new-stage","label":"New","state":"start","index":1,"total":1}""",
                """{"v":2,"event":"result","ok":true,"name":"x","future":7}""",
            ),
        )

        assertEquals("backup", (progress.state as BackupRunState.Finished).command)
        assertEquals("x", progress.result?.name)
    }

    @Test
    fun `partial trailing lines and concatenated objects still parse`() {
        val progress = BackupProgressParser.parse(
            """{"v":2,"event":"start","command":"delete","name":"x","storage":"local"}{"v":2,"event":"result","ok":true,"command":"delete","name":"x","storage":"local","deleted":true}""" + "\n" +
                """{"v":2,"event":"error","message":"half"""",
        )

        val state = progress.state as BackupRunState.Finished
        assertEquals("delete", state.command)
        assertEquals(0, state.exitCode)
        assertEquals(true, progress.result?.deleted)
        assertEquals("x", progress.result?.name)
    }

    @Test
    fun `protocol version above two is unsupported`() {
        val progress = BackupProgressParser.parse(
            """{"v":3,"event":"start","command":"backup","future":"field"}""",
        )

        assertEquals(BackupRunState.Unsupported(3), progress.state)
    }

    @Test
    fun `missing file is empty and parse handles blank text`() {
        assertEquals(BackupProgress.EMPTY, BackupProgressParser.parseFile(createTempDirectory("no-events").resolve("events.jsonl").toFile()))
        assertEquals(BackupProgress.EMPTY, BackupProgressParser.parse(""))
    }
}
