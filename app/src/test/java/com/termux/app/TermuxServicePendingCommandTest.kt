package com.termux.app

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.shared.shell.command.ExecutionCommand.ExecutionState
import com.termux.shared.shell.command.ExecutionCommand.Runner
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE
import com.termux.shared.termux.shell.TermuxShellManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.Shadows
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Every terminal plugin command failure must remove the command from the pending set and send
 * exactly one result; the pending set is only for commands that have not finished yet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxServicePendingCommandTest {

    private lateinit var service: TermuxService
    private val resultAction = "com.termux.app.test.PLUGIN_RESULT"
    private var requestCode = 0

    @Before
    fun setUp() {
        service = Robolectric.buildService(TermuxService::class.java).create().get()
        TermuxShellManager.getShellManager().mPendingPluginExecutionCommands.clear()
        requestCode = 0
    }

    @After
    fun tearDown() {
        TermuxShellManager.getShellManager().mPendingPluginExecutionCommands.clear()
    }

    private fun resultPendingIntent(): PendingIntent {
        val intent = Intent(resultAction).setPackage(service.packageName)
        return PendingIntent.getBroadcast(service, requestCode++, intent, PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun resultCount(): Int {
        val shadowInstrumentation: org.robolectric.shadows.ShadowInstrumentation = Shadows.shadowOf(InstrumentationRegistry.getInstrumentation())
        val method = shadowInstrumentation.javaClass.getDeclaredMethod("getBroadcastIntents")
        method.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val intents = method.invoke(shadowInstrumentation) as List<Intent>
        return intents.count { it.action == resultAction }
    }

    private fun serviceExecuteIntent(runner: String?, shellCreateMode: String? = null): Intent {
        val intent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE)
        intent.data = Uri.parse("file:///nonexistent/plugin-command")
        val pendingIntent = resultPendingIntent()
        intent.putExtra(TERMUX_SERVICE.EXTRA_PENDING_INTENT, pendingIntent)
        if (runner != null) intent.putExtra(TERMUX_SERVICE.EXTRA_RUNNER, runner)
        if (shellCreateMode != null) intent.putExtra(TERMUX_SERVICE.EXTRA_SHELL_CREATE_MODE, shellCreateMode)
        return intent
    }

    private fun invokeActionServiceExecute(intent: Intent) {
        val method = TermuxService::class.java.getDeclaredMethod("actionServiceExecute", Intent::class.java)
        method.isAccessible = true
        method.invoke(service, intent)
    }

    private fun invokeKillAllTermuxExecutionCommands() {
        val method = TermuxService::class.java.getDeclaredMethod("killAllTermuxExecutionCommands")
        method.isAccessible = true
        method.invoke(service)
    }

    private fun pendingCommands() = TermuxShellManager.getShellManager().mPendingPluginExecutionCommands

    private fun pluginCommand(runner: String, executable: String?): ExecutionCommand {
        val command = ExecutionCommand(99)
        command.runner = runner
        command.executable = executable
        command.isPluginExecutionCommand = true
        command.resultConfig.resultPendingIntent = resultPendingIntent()
        pendingCommands().add(command)
        return command
    }

    private fun assertSingleResultAndEmptyPending() {
        assertEquals("failure path must send exactly one result", 1, resultCount())
        assertTrue("failed command must not remain pending", pendingCommands().isEmpty())
        invokeKillAllTermuxExecutionCommands()
        assertEquals("cancellation must not send a second result", 1, resultCount())
        assertTrue("failed command must not remain pending after cancellation", pendingCommands().isEmpty())
    }


    @Test
    fun `invalid runner sends one result and leaves no pending command`() {
        invokeActionServiceExecute(serviceExecuteIntent(runner = "not-a-runner"))

        assertSingleResultAndEmptyPending()
    }

    @Test
    fun `invalid shell create mode sends one result and leaves no pending command`() {
        invokeActionServiceExecute(
            serviceExecuteIntent(runner = Runner.APP_SHELL.getName(), shellCreateMode = "not-a-mode"),
        )

        assertSingleResultAndEmptyPending()
    }

    @Test
    fun `failed app shell execution sends one result and leaves no pending command`() {
        val command = pluginCommand(Runner.APP_SHELL.getName(), executable = null)
        service.createTermuxTask(command)
        assertSingleResultAndEmptyPending()
    }

    @Test
    fun `failed termux session execution sends one result and leaves no pending command`() {
        val command = pluginCommand(Runner.TERMINAL_SESSION.getName(), executable = null)
        command.setState(ExecutionState.EXECUTED)
        service.createTermuxSession(command)

        assertSingleResultAndEmptyPending()
    }

    @Test
    fun `cancellation skips commands whose result was already sent`() {
        val command = pluginCommand(Runner.APP_SHELL.getName(), executable = null)
        command.processingResultsAlreadyCalled = true

        invokeKillAllTermuxExecutionCommands()

        assertEquals("already processed command must not send another result", 0, resultCount())
    }
}
