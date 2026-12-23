package com.termux.app

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.termux.app.ui.firstrun.BootstrapStage
import com.termux.app.ui.firstrun.FirstRunState
import com.termux.shared.termux.shell.TermuxShellManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.concurrent.atomic.AtomicInteger

/**
 * Recreating the activity while bootstrap install is in flight must attach the new activity's
 * overlay to the running install, replay the current stage and complete that activity once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxActivityInstallRecreationTest {

    @Before
    fun setUp() {
        TermuxInstaller.installState.reset()
        clearShellManager()
    }

    @After
    fun tearDown() {
        TermuxInstaller.installState.reset()
        clearShellManager()
    }

    private fun clearShellManager() {
        val shellManager = TermuxShellManager.getShellManager()
        shellManager.mTermuxSessions.clear()
        shellManager.mTermuxTasks.clear()
        shellManager.mPendingPluginExecutionCommands.clear()
    }

    private fun installEmptyServiceBinder(): TermuxService.LocalBinder {
        val service = Robolectric.buildService(TermuxService::class.java).create().get()
        val binder = service.onBind(Intent()) as TermuxService.LocalBinder
        val app = ApplicationProvider.getApplicationContext<Application>()
        val component = ComponentName(app, TermuxService::class.java)
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(component, binder)
        Shadows.shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(
            Intent(app, TermuxService::class.java), component, binder,
        )
        return binder
    }

    private fun setVisible(activity: TermuxActivity, visible: Boolean) {
        val field = TermuxActivity::class.java.getDeclaredField("mIsVisible")
        field.isAccessible = true
        field.setBoolean(activity, visible)
    }

    private fun firstRunState(activity: TermuxActivity): FirstRunState {
        val field = TermuxActivity::class.java.getDeclaredField("mFirstRunState")
        field.isAccessible = true
        return field.get(activity) as FirstRunState
    }

    private fun drainStoppedServices() {
        val shadow = Shadows.shadowOf(InstrumentationRegistry.getInstrumentation())
        val method = shadow.javaClass.getDeclaredMethod("getNextStoppedService")
        method.isAccessible = true
        while (method.invoke(shadow) != null) {
            // drain any connection from the destroyed activity
        }
    }

    @Test
    fun `recreated activity reattaches the stage and receives the single completion`() {
        installEmptyServiceBinder()
        val oldController = Robolectric.buildActivity(TermuxActivity::class.java).create()
        val oldActivity = oldController.get()
        val oldStages = mutableListOf<BootstrapStage>()
        val oldDone = AtomicInteger()
        val oldListener = TermuxInstaller.BootstrapProgressListener { oldStages.add(it) }

        assertTrue(
            TermuxInstaller.installState.attach(oldActivity, oldListener, Runnable { oldDone.incrementAndGet() }),
        )
        TermuxInstaller.installState.updateStage(BootstrapStage.EXTRACTING)
        assertEquals(listOf(BootstrapStage.EXTRACTING), oldStages)

        oldController.destroy()
        assertNull("destroying the old activity must clear its listener", TermuxInstaller.installState.currentCaller())
        assertTrue("the fake install must still be in flight", TermuxInstaller.isBootstrapInstalling())
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        drainStoppedServices()

        val newController = Robolectric.buildActivity(TermuxActivity::class.java).create()
        val newActivity = newController.get()
        setVisible(newActivity, true)
        val newState = firstRunState(newActivity)

        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("recreated activity must show the onboarding overlay", newState.visible)
        assertTrue("recreated activity must show the install as running", newState.installing)
        assertEquals("recreated activity must show the current install stage", BootstrapStage.EXTRACTING, newState.stage)

        TermuxInstaller.finishBootstrapInstallForTest(success = true)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertFalse("successful completion must hide the overlay", newState.visible)
        assertFalse("successful completion must clear the installing state", newState.installing)
        assertEquals("the old activity must not receive the completion", 0, oldDone.get())
        assertEquals("the old activity must not receive later stages", listOf(BootstrapStage.EXTRACTING), oldStages)
        assertFalse(TermuxInstaller.isBootstrapInstalling())
        assertNull("completion must clear the activity references", TermuxInstaller.installState.currentCaller())
    }
}
