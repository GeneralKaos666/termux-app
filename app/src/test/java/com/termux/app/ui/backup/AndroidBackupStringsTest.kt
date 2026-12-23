package com.termux.app.ui.backup

import androidx.test.core.app.ApplicationProvider
import com.termux.app.domain.backup.BackupStage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AndroidBackupStringsTest {

    private val strings = AndroidBackupStrings(
        ApplicationProvider.getApplicationContext<android.content.Context>().resources,
    )

    @Test
    fun everyStageHasItsOwnName() {
        val labels = BackupStage.entries.map { strings.phase(it) }

        assertEquals(BackupStage.entries.size, labels.toSet().size)
        labels.forEach { label ->
            assertEquals(false, label.contains('_'))
            assertEquals(true, label.isNotBlank())
        }
    }

    @Test
    fun restoredPartialNamesCounts() {
        val text = strings.restoredPartial("backup_1", 2, 1)
        assertEquals(true, text.contains("backup_1"))
        assertEquals(true, text.contains("2"))
        assertEquals(true, text.contains("1"))
    }

    @Test
    fun unsupportedProtocolNamesVersion() {
        assertEquals(true, strings.unsupportedProtocol(3).contains("3"))
    }
}
