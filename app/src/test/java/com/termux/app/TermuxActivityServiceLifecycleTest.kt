package com.termux.app

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * A hidden activity that connects to an empty service must stop the service before finishing,
 * otherwise the started foreground notification outlives every activity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxActivityServiceLifecycleTest {

    private fun drainStoppedServices(): List<Intent> {
        val shadow = Shadows.shadowOf(InstrumentationRegistry.getInstrumentation())
        val method = shadow.javaClass.getDeclaredMethod("getNextStoppedService")
        method.isAccessible = true
        val stopped = ArrayList<Intent>()
        while (true) {
            val intent = method.invoke(shadow) as Intent? ?: break
            stopped.add(intent)
        }
        return stopped
    }

    /** Creates an empty real service and tells Robolectric's bindService to hand its binder back. */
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

    @Test
    fun `hidden activity stops the empty started service before finishing`() {
        installEmptyServiceBinder()
        val controller = Robolectric.buildActivity(TermuxActivity::class.java).create()
        val activity = controller.get()
        drainStoppedServices()

        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val stopped = drainStoppedServices()
        assertEquals(
            "the hidden empty service must be stopped",
            listOf(Intent(activity, TermuxService::class.java).component),
            stopped.map { it.component },
        )
        assertTrue("the hidden activity must still finish after stopping the service", activity.isFinishing)
    }

    @Test
    fun `visible activity keeps the empty service and starts the first run session flow`() {
        val binder = installEmptyServiceBinder()
        val controller = Robolectric.buildActivity(TermuxActivity::class.java).create()
        val activity = controller.get()
        setVisible(activity, true)
        drainStoppedServices()

        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue("a visible activity must not stop the service it just connected to", drainStoppedServices().isEmpty())
        assertFalse("a visible activity must stay open for the session flow", activity.isFinishing)
        val stateField = TermuxActivity::class.java.getDeclaredField("mFirstRunState")
        stateField.isAccessible = true
        val firstRunVisible = (stateField.get(activity) as? com.termux.app.ui.firstrun.FirstRunState)?.visible == true
        assertTrue(
            "visible empty service must open the first-run flow or start a session",
            firstRunVisible || binder.service.getTermuxSessionsSize() > 0,
        )
    }
}
