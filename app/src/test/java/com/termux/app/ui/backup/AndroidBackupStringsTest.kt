package com.termux.app.ui.backup

import androidx.test.core.app.ApplicationProvider
import com.termux.app.domain.backup.BackupPhase
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** The phase names the running card shows instead of the script's wire names. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AndroidBackupStringsTest {

    private val strings = AndroidBackupStrings(ApplicationProvider.getApplicationContext<android.content.Context>().resources)

    @Test
    fun everyPhaseHasItsOwnName() {
        val labels = BackupPhase.entries.map { strings.phase(it) }

        assertEquals(BackupPhase.entries.size, labels.toSet().size)
        labels.forEach { label ->
            // No wire name leaked through, and the label is a real sentence for the user.
            assertEquals(false, label.contains('_'))
            assertEquals(true, label.isNotBlank())
        }
    }
}
