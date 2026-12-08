package com.termux.app

import android.app.Service
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * Checks that [RunCommandService] stops itself with the id of the intent that finished, so a later
 * `startService` call is not stopped by an earlier command's completion.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class RunCommandServiceTest {

    /** Records the id handed to `stopSelfResult` instead of touching the real service state. */
    private class RecordingRunCommandService : RunCommandService() {
        var stoppedId: Int? = null

        override fun requestStopSelf(startId: Int): Boolean {
            stoppedId = startId
            return true
        }
    }

    @Test
    fun `an invalid intent action stops with its own start id`() {
        val controller = Robolectric.buildService(RecordingRunCommandService::class.java)
        val service = controller.create().get()

        // No action, so the service rejects the intent and finishes immediately.
        val result = service.onStartCommand(Intent(), 0, 42)

        assertEquals(Service.START_NOT_STICKY, result)
        assertEquals(42, service.stoppedId)
    }
}
