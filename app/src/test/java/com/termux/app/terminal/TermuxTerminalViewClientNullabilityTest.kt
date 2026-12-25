package com.termux.app.terminal

import android.view.MotionEvent
import com.termux.app.TermuxActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxTerminalViewClientNullabilityTest {

    @Test
    fun `tap and paste without a current session do not throw`() {
        val activity = Robolectric.buildActivity(TermuxActivity::class.java).get()
        val client = TermuxTerminalViewClient(activity, null)
        val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 0f, 0f, 0)
        try {
            client.onSingleTapUp(event)
            client.doPaste()
        } finally {
            event.recycle()
        }
    }
}
