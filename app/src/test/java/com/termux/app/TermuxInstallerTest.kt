package com.termux.app

import android.app.Activity
import android.os.Looper
import com.termux.app.ui.firstrun.BootstrapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxInstallerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()


    private fun activity(): Activity =
        Robolectric.buildActivity(Activity::class.java).create().get()

    private fun recordingListener(stages: MutableList<BootstrapStage>) =
        TermuxInstaller.BootstrapProgressListener { stages.add(it) }

    @Test
    fun `recreated caller receives the current stage and only one completion runs`() {
        val state = BootstrapInstallState()
        val oldActivity = activity()
        val newActivity = activity()
        val oldStages = mutableListOf<BootstrapStage>()
        val newStages = mutableListOf<BootstrapStage>()
        var oldDone = 0
        var newDone = 0
        val oldWhenDone = Runnable { oldDone++ }
        val newWhenDone = Runnable { newDone++ }

        assertTrue(state.attach(oldActivity, recordingListener(oldStages), oldWhenDone))
        state.updateStage(BootstrapStage.DOWNLOADING)
        assertEquals(listOf(BootstrapStage.DOWNLOADING), oldStages)

        assertFalse("a second caller must attach to the running install", state.attach(newActivity, recordingListener(newStages), newWhenDone))
        assertEquals("the new caller must receive the current stage", listOf(BootstrapStage.DOWNLOADING), newStages)

        state.detach(oldActivity)
        assertSame("the destroyed caller must not clear the new caller", newActivity, state.currentCaller()?.activity)
        state.updateStage(BootstrapStage.EXTRACTING)
        assertEquals(listOf(BootstrapStage.DOWNLOADING, BootstrapStage.EXTRACTING), newStages)
        assertEquals("the destroyed caller must not receive later stages", listOf(BootstrapStage.DOWNLOADING), oldStages)

        val completion = state.finish()
        assertSame(newWhenDone, completion.whenDone)
        completion.whenDone!!.run()
        assertEquals("only the current caller completes", 1, newDone)
        assertEquals("the destroyed caller must not complete", 0, oldDone)
        assertFalse(state.isInstalling())
        assertNull(state.currentCaller())
        assertNull(state.currentStage())

        val second = state.finish()
        assertNull(second.listener)
        assertNull(second.whenDone)
        assertEquals(1, newDone)
    }

    @Test
    fun `destroying the current activity clears its listener while keeping install state`() {
        val state = BootstrapInstallState()
        val activity = activity()
        val stages = mutableListOf<BootstrapStage>()
        var done = 0
        state.attach(activity, recordingListener(stages), Runnable { done++ })
        state.updateStage(BootstrapStage.EXTRACTING)

        state.detach(activity)

        assertTrue("the install must remain in flight for a recreated activity", state.isInstalling())
        assertEquals(BootstrapStage.EXTRACTING, state.currentStage())
        assertNull("a destroyed activity must not be retained", state.currentCaller())
        state.updateStage(BootstrapStage.FINISHING)
        assertEquals("a destroyed activity must not receive stages", listOf(BootstrapStage.EXTRACTING), stages)

        val completion = state.finish()
        assertNull(completion.listener)
        assertNull(completion.whenDone)
        assertEquals(0, done)
    }

    @Test
    fun `reattaching to a running install bypasses environment checks`() {
        val state = TermuxInstaller.installState
        state.reset()
        try {
            val oldActivity = activity()
            val deniedActivity = Robolectric.buildActivity(DeniedFilesActivity::class.java).create().get()
            val stages = mutableListOf<BootstrapStage>()
            val listener = recordingListener(stages)
            assertTrue(state.attach(oldActivity, recordingListener(mutableListOf()), Runnable {}))
            state.updateStage(BootstrapStage.EXTRACTING)

            TermuxInstaller.setupBootstrapIfNeeded(
                deniedActivity,
                listener,
                Runnable {},
                showDialogs = false,
            )

            assertSame(deniedActivity, state.currentCaller()?.activity)
            assertEquals(listOf(BootstrapStage.EXTRACTING), stages)
        } finally {
            state.reset()
        }
    }

    @Test
    fun `cancel request marks the active install and resets after finish`() {
        val state = BootstrapInstallState()
        state.attach(activity(), recordingListener(mutableListOf()), Runnable {})

        assertTrue(state.requestCancel())
        assertTrue(state.isCancelRequested())

        state.finish()

        assertFalse(state.isCancelRequested())
        assertFalse("cancelling an idle install must be a no-op", state.requestCancel())
    }

    @Test
    fun `a new install cleared by finishing is not treated as cancelled`() {
        val state = BootstrapInstallState()
        state.attach(activity(), recordingListener(mutableListOf()), Runnable {})
        state.requestCancel()
        state.finish()

        state.attach(activity(), recordingListener(mutableListOf()), Runnable {})

        assertFalse(state.isCancelRequested())
        assertTrue(state.requestCancel())
    }

    @Test
    fun `cancelled completion notifies onCancelled instead of onFailure`() {
        val state = TermuxInstaller.installState
        state.reset()
        try {
            var failures = 0
            var cancelled = 0
            val listener = object : TermuxInstaller.BootstrapProgressListener {
                override fun onStage(stage: BootstrapStage) {}
                override fun onFailure(reason: String?) {
                    failures++
                }
                override fun onCancelled() {
                    cancelled++
                }
            }
            state.attach(activity(), listener, Runnable {})

            TermuxInstaller.finishBootstrapInstallForTest(success = false, cancelled = true)
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals(1, cancelled)
            assertEquals(0, failures)
            assertFalse(state.isInstalling())
        } finally {
            state.reset()
        }
    }

    @Test
    fun `cancelling an idle install returns false`() {
        val state = TermuxInstaller.installState
        state.reset()
        try {
            assertFalse(TermuxInstaller.cancelBootstrapInstall())
        } finally {
            state.reset()
        }
    }

    @Test
    fun `failure reason is delivered to the latest caller`() {
        val state = BootstrapInstallState()
        val oldActivity = activity()
        val newActivity = activity()
        val oldStages = mutableListOf<BootstrapStage>()
        val newStages = mutableListOf<BootstrapStage>()
        val newListener = recordingListener(newStages)
        state.attach(oldActivity, recordingListener(oldStages), Runnable {})
        state.setFailureReason("Could not extract bootstrap")
        state.attach(newActivity, newListener, Runnable {})
        assertSame(newActivity, state.currentCaller()?.activity)

        val completion = state.finish()

        assertEquals("Could not extract bootstrap", completion.failureReason)
        assertSame(newListener, completion.listener)
        assertNull(state.currentCaller())
    }

    @Test
    fun `zip entry inside staging directory is accepted`() {
        val stagingDir = temporaryFolder.newFolder("usr-staging")

        assertEquals(
            java.io.File(stagingDir, "bin/bash"),
            TermuxInstaller.getZipEntryTarget(stagingDir, "bin/bash"),
        )
        assertEquals(
            java.io.File(stagingDir, "bin"),
            TermuxInstaller.getZipEntryTarget(stagingDir, "bin/"),
        )
    }

    @Test(expected = RuntimeException::class)
    fun `zip entry escaping with parent segments is rejected`() {
        TermuxInstaller.getZipEntryTarget(temporaryFolder.newFolder("usr-staging"), "../escape.txt")
    }

    @Test(expected = RuntimeException::class)
    fun `zip entry escaping through nested parent segments is rejected`() {
        TermuxInstaller.getZipEntryTarget(temporaryFolder.newFolder("usr-staging"), "bin/../../escape.txt")
    }

    @Test(expected = RuntimeException::class)
    fun `absolute zip entry is rejected`() {
        TermuxInstaller.getZipEntryTarget(temporaryFolder.newFolder("usr-staging"), "/etc/passwd")
    }

    @Test(expected = RuntimeException::class)
    fun `empty zip entry is rejected`() {
        TermuxInstaller.getZipEntryTarget(temporaryFolder.newFolder("usr-staging"), "")
    }

    @Test
    fun `a markdown failure becomes one plain line`() {
        val message = "## Bootstrap Error\n\n" +
            "`java.io.IOException`: Could not download bootstrap\n" +
            "at TermuxInstaller.loadZipBytes(TermuxInstaller.kt:42)"

        assertEquals(
            "Bootstrap Error: Could not download bootstrap",
            TermuxInstaller.bootstrapFailureReason(message),
        )
    }

    @Test
    fun `a blank failure message has no reason`() {
        assertEquals(null, TermuxInstaller.bootstrapFailureReason("  \n  "))
    }

    private class DeniedFilesActivity : Activity() {
        override fun getFilesDir(): java.io.File = throw SecurityException("files directory unavailable")
    }
}
