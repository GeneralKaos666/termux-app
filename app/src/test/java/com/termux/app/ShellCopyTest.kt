package com.termux.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.termux.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** Guards the user-facing copy that names consequences instead of jargon. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ShellCopyTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `skip names the consequence without failsafe jargon`() {
        val skip = context.getString(R.string.first_run_install_skip)

        assertFalse("unexplained jargon must not reach the button: $skip", skip.contains("failsafe", true))
        assertTrue("the label must say what skipping opens: $skip", skip.contains("terminal", true))
        assertTrue("the label must name the install it skips: $skip", skip.contains("install", true))
    }

    @Test
    fun `first-run failure copy points at the real install action`() {
        val failed = context.getString(R.string.first_run_install_failed)
        val action = context.getString(R.string.bootstrap_missing_action)

        assertTrue("the failure message must offer a retry: $failed", failed.contains("Retry", true))
        assertTrue("the failure message must name the install action: $failed", failed.contains(action))
    }

    @Test
    fun `palette copy describes actions instead of shell commands`() {
        val hint = context.getString(R.string.palette_hint)
        val empty = context.getString(R.string.palette_no_match)

        assertFalse("the palette filters app actions, not shell commands: $hint", hint.contains("command", true))
        assertFalse("the empty state must not promise commands: $empty", empty.contains("command", true))
        assertTrue("the hint must name what can be found: $hint", hint.contains("action", true))
    }

    @Test
    fun `confirmation messages name the session and the consequence`() {
        val kill = context.getString(R.string.title_confirm_kill_process, "bash")
        val close = context.getString(R.string.title_confirm_close_session, "bash")

        assertTrue("the kill prompt must name the session: $kill", kill.contains("bash"))
        assertTrue("the close prompt must name the session: $close", close.contains("bash"))
        assertFalse("the kill prompt must not ask 'Really': $kill", kill.contains("really", true))
        assertFalse("the close prompt must not ask 'Really': $close", close.contains("really", true))
        assertTrue("the close prompt must name the consequence: $close", close.contains("close", true))
    }

    @Test
    fun `confirmation buttons are labelled with the action`() {
        assertTrue(context.getString(R.string.dialog_close).contains("Close", true))
        assertTrue(context.getString(R.string.dialog_kill).contains("Kill", true))
        assertTrue(context.getString(R.string.dialog_cancel).contains("Cancel", true))
    }
}
