package com.termux.app.activities

import android.os.Bundle
import android.os.Looper
import com.termux.app.TermuxService
import com.termux.app.data.help.HelpActivityHooks
import com.termux.app.data.help.HelpDefaults
import com.termux.app.data.help.HelpSessionClient
import com.termux.app.data.help.HelpSessionGateway
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.domain.help.ManPageFailure
import com.termux.app.domain.help.ManPageKey
import com.termux.app.domain.help.ManPageReaderState
import com.termux.app.ui.help.HelpStateHolder
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.shared.termux.TermuxConstants
import com.termux.terminal.TerminalSession
import java.io.File
import java.time.Duration
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpManPageFlowTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var gateway: FakeGateway
    private lateinit var session: TerminalSession
    private lateinit var mandocFile: File
    private lateinit var aproposFile: File

    private val gitEntry = ManPageEntry(
        key = ManPageKey("git", 1),
        path = "/prefix/share/man/man1/git.1",
    )

    @Before
    fun setUp() {
        HelpActivity.testHooks = null
        gateway = FakeGateway()
        session = TerminalSession(
            "/bin/sh",
            temp.root.path,
            emptyArray(),
            emptyArray(),
            100,
            HelpSessionClient(),
        )
        gateway.session = session
        mandocFile = File(temp.root, "bin/mandoc").apply {
            parentFile?.mkdirs()
            writeText("#!/bin/sh\n")
        }
        aproposFile = File(temp.root, "bin/apropos").apply {
            parentFile?.mkdirs()
            writeText("#!/bin/sh\n")
        }
    }

    @After
    fun tearDown() {
        HelpActivity.testHooks = null
    }

    @Test
    fun `scan publishes pages and apropos enriches descriptions with fixed command`() {
        gateway.onStart = { command, client, outputPath ->
            val args = command.getArguments()?.toList().orEmpty()
            if (args.lastOrNull() == ".") {
                File(outputPath!!).writeText("git (1) - distributed version control\n")
                client.onSessionFinished(session)
                session
            } else {
                null
            }
        }
        var scans = 0
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = {
                scans += 1
                listOf(gitEntry)
            },
            mandocPath = mandocFile,
            aproposPath = aproposFile,
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("scan should publish pages and apropos description") {
            activity.manPages.singleOrNull()?.description == "distributed version control"
        }

        assertEquals(1, scans)
        val aproposCommand = gateway.commands.single()
        assertEquals("help", aproposCommand.shellName)
        assertEquals(
            ExecutionCommand.Runner.TERMINAL_SESSION.getName(),
            aproposCommand.runner,
        )
        assertEquals(TermuxConstants.TERMUX_HOME_DIR_PATH, aproposCommand.workingDirectory)
        val args = aproposCommand.getArguments()?.toList().orEmpty()
        val bash = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "bash").path
        val apropos = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "apropos").path
        assertEquals(bash, aproposCommand.executable)
        assertEquals(apropos, args[4])
        assertEquals(".", args[5])
        val outputPath = File(args[3])
        assertTrue(outputPath.isAbsolute)
        assertTrue(outputPath.path.startsWith(File(activity.cacheDir, "help").path))
        assertFalse("apropos temp output should be cleared", outputPath.exists())
    }

    @Test
    fun `scan seam receives the termux prefix root`() {
        var scanned: File? = null
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = {
                scanned = it
                listOf(gitEntry)
            },
            mandocPath = mandocFile,
            aproposPath = aproposFile,
        )

        Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        waitUntil("scan should run") { scanned != null }

        assertEquals(HelpDefaults.prefixDir, scanned)
    }

    @Test
    fun `service unavailable keeps names usable and reader shows unavailable until retry`() {
        gateway.available = false
        var scans = 0
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = {
                scans += 1
                listOf(gitEntry)
            },
            mandocPath = mandocFile,
            aproposPath = aproposFile,
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("scanned names should remain available without the service") {
            scans == 1 && activity.manPages.size == 1
        }
        assertTrue("no command may start without the service", gateway.commands.isEmpty())

        activity.openManPage(activity.manPages.single())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.SERVICE_UNAVAILABLE),
            activity.readerState,
        )
        assertTrue(gateway.commands.isEmpty())

        gateway.available = true
        gateway.onStart = { command, client, outputPath ->
            val args = command.getArguments()?.toList().orEmpty()
            if (args.lastOrNull() == ".") {
                null
            } else {
                File(outputPath!!).writeText("<h1>GIT(1)</h1>")
                client.onSessionFinished(session)
                session
            }
        }
        activity.retryManPageReader()
        waitUntil("retry after service connect should render the page") {
            activity.readerState == ManPageReaderState.Ready("<h1>GIT(1)</h1>")
        }
        assertTrue(gateway.commands.any { it.getArguments()?.lastOrNull() == gitEntry.path })
    }

    @Test
    fun `retry while disconnected requests reconnect and shows connecting state`() {
        gateway.available = false
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = aproposFile,
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("scanned names should remain available without the service") {
            activity.manPages.size == 1
        }
        activity.openManPage(activity.manPages.single())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.readerState is ManPageReaderState.Failed)

        activity.retryManPageReader()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, gateway.reconnectCalls)
        assertEquals(ManPageReaderState.Connecting, activity.readerState)
        assertTrue(gateway.commands.isEmpty())
    }

    @Test
    fun `retry renders automatically when reconnect becomes available synchronously`() {
        gateway.available = false
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
        )
        gateway.onReconnect = {
            gateway.available = true
            gateway.onStart = { command, client, outputPath ->
                if (command.getArguments()?.lastOrNull() == ".") {
                    null
                } else {
                    File(outputPath!!).writeText("<h1>reconnected</h1>")
                    client.onSessionFinished(session)
                    session
                }
            }
        }

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        activity.openManPage(activity.manPages.single())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.readerState is ManPageReaderState.Failed)

        activity.retryManPageReader()
        waitUntil("retry should reconnect and render") {
            activity.readerState == ManPageReaderState.Ready("<h1>reconnected</h1>")
        }
        assertEquals(1, gateway.reconnectCalls)
    }

    @Test
    fun `production retry starts the terminal service again while disconnected`() {
        HelpActivity.testHooks = HelpActivityHooks(
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = aproposFile,
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        shadowOf(activity).nextStartedService

        activity.openManPage(activity.manPages.single())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.readerState is ManPageReaderState.Failed)

        activity.retryManPageReader()

        assertEquals(ManPageReaderState.Connecting, activity.readerState)
        val restarted = shadowOf(activity).nextStartedService
        assertNotNull("retry should start the terminal service again", restarted)
        assertEquals(TermuxService::class.java.name, restarted.component?.className)
        controller.destroy()
    }

    @Test
    fun `reader retry times out to failure state when reconnect never becomes available`() {
        gateway.available = false
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = aproposFile,
            connectTimeoutMs = 100,
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        activity.openManPage(activity.manPages.single())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.readerState is ManPageReaderState.Failed)

        activity.retryManPageReader()
        assertEquals(ManPageReaderState.Connecting, activity.readerState)
        assertEquals(1, gateway.reconnectCalls)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.SERVICE_UNAVAILABLE),
            activity.readerState,
        )

        activity.retryManPageReader()
        assertEquals(ManPageReaderState.Connecting, activity.readerState)
        assertEquals(2, gateway.reconnectCalls)
        controller.destroy()
    }

    @Test
    fun `man pages reconnect shows connecting then times out to retry state`() {
        gateway.available = false
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = aproposFile,
            connectTimeoutMs = 100,
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }

        activity.reconnectManPagesService()
        assertTrue(activity.manPagesServiceConnecting)
        assertFalse(activity.manPagesServiceConnectFailed)
        assertEquals(1, gateway.reconnectCalls)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
        assertFalse(activity.manPagesServiceConnecting)
        assertTrue(activity.manPagesServiceConnectFailed)

        activity.reconnectManPagesService()
        assertTrue(activity.manPagesServiceConnecting)
        assertFalse(activity.manPagesServiceConnectFailed)
        assertEquals(2, gateway.reconnectCalls)
        controller.destroy()
    }

    @Test
    fun `missing mandoc shows MissingTool without starting a command`() {
        val missing = File(temp.root, "bin/missing-mandoc")
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = missing,
            aproposPath = File(temp.root, "bin/missing-apropos"),
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        activity.openManPage(activity.manPages.single())
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(ManPageReaderState.MissingTool, activity.readerState)
        assertTrue("missing mandoc must not start a command", gateway.commands.isEmpty())
    }

    @Test
    fun `successful mandoc render uses fixed argv and returns Ready`() {
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
        )
        gateway.onStart = { command, client, outputPath ->
            File(outputPath!!).writeText("<h1>git manual</h1>")
            client.onSessionFinished(session)
            session
        }

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        activity.openManPage(activity.manPages.single())
        waitUntil("render should finish") {
            activity.readerState == ManPageReaderState.Ready("<h1>git manual</h1>")
        }

        val command = gateway.commands.single()
        val args = command.getArguments()?.toList().orEmpty()
        val bash = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "bash").path
        val mandoc = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "mandoc").path
        assertEquals("help", command.shellName)
        assertEquals(ExecutionCommand.Runner.TERMINAL_SESSION.getName(), command.runner)
        assertEquals(TermuxConstants.TERMUX_HOME_DIR_PATH, command.workingDirectory)
        assertEquals(bash, command.executable)
        assertEquals(mandoc, args[4])
        assertEquals(listOf("-T", "html", gitEntry.path), args.drop(5))
        val outputPath = File(args[3])
        assertTrue(outputPath.name.startsWith("render-"))
        assertTrue(outputPath.path.endsWith(".html"))
        assertFalse("rendered html temp file should be cleared", outputPath.exists())
    }

    @Test
    fun `timeout fails with TIMED_OUT clears output and allows a clean retry`() {
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
            renderTimeoutMs = 120,
        )
        var firstOutputPath: String? = null
        gateway.onStart = { _, _, outputPath ->
            firstOutputPath = outputPath
            File(outputPath!!).writeText("partial")
            session
        }

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        activity.openManPage(activity.manPages.single())
        waitUntil("render should time out") {
            activity.readerState == ManPageReaderState.Failed(ManPageFailure.TIMED_OUT)
        }

        assertNotNull(firstOutputPath)
        assertFalse(File(firstOutputPath!!).exists())
        assertTrue(gateway.released.contains(session))

        gateway.onStart = { command, client, outputPath ->
            File(outputPath!!).writeText("<h1>retry ok</h1>")
            client.onSessionFinished(session)
            session
        }
        activity.retryManPageReader()
        waitUntil("retry should render successfully") {
            activity.readerState == ManPageReaderState.Ready("<h1>retry ok</h1>")
        }
    }

    @Test
    fun `leaving the reader cancels the active render releases the session and clears output`() {
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
            renderTimeoutMs = 10_000,
        )
        val outputPath = java.util.concurrent.atomic.AtomicReference<String?>()
        val started = CountDownLatch(1)
        gateway.onStart = { _, _, path ->
            outputPath.set(path)
            File(path!!).writeText("partial")
            started.countDown()
            session
        }

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        activity.openManPage(activity.manPages.single())
        assertTrue("render should start", started.await(2, TimeUnit.SECONDS))

        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue("leaving reader should release active session", gateway.released.contains(session))
        assertFalse("leaving reader should clear output", File(outputPath.get()!!).exists())
        assertEquals(HelpRoute.Home, activity.stateHolder.navigation.current)
        assertEquals(ManPageReaderState.Idle, activity.readerState)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `destroy cancels an active render and releases the hidden session`() {
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
            renderTimeoutMs = 10_000,
        )
        val outputPath = java.util.concurrent.atomic.AtomicReference<String?>()
        val started = CountDownLatch(1)
        gateway.onStart = { _, _, path ->
            outputPath.set(path)
            File(path!!).writeText("partial")
            started.countDown()
            session
        }

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("page list should load") { activity.manPages.size == 1 }
        activity.openManPage(activity.manPages.single())
        assertTrue("render should start", started.await(2, TimeUnit.SECONDS))

        controller.destroy()
        assertTrue("destroy should release active session", gateway.released.contains(session))
        assertFalse("destroy should clear output", File(outputPath.get()!!).exists())
    }

    @Test
    fun `rotation restores stack queries section and selected reader then re-scans and renders`() {
        var scans = 0
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = {
                scans += 1
                listOf(gitEntry)
            },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
        )
        gateway.onStart = { command, client, outputPath ->
            if (command.getArguments()?.lastOrNull() == ".") {
                null
            } else {
                File(outputPath!!).writeText("<h1>git rotated</h1>")
                client.onSessionFinished(session)
                session
            }
        }
        val intent = HelpActivity.intent(RuntimeEnvironment.getApplication())
        val controller = Robolectric.buildActivity(HelpActivity::class.java, intent).setup()
        val activity = controller.get()
        waitUntil("first scan should load") { scans == 1 && activity.manPages.size == 1 }

        activity.stateHolder.homeQuery = "git"
        activity.stateHolder.manPageQuery = "ls"
        activity.stateHolder.manPageSection = 3
        activity.stateHolder.openManPages()
        activity.openManPage(activity.manPages.single())
        waitUntil("selected page should render") {
            activity.readerState == ManPageReaderState.Ready("<h1>git rotated</h1>")
        }

        val saved = Bundle()
        controller.saveInstanceState(saved)
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()

        val restoredController = Robolectric.buildActivity(HelpActivity::class.java, intent)
            .setup(saved)
        val restored = restoredController.get()
        waitUntil("rotation should re-scan and re-render the selected page") {
            scans == 2 &&
                restored.readerState == ManPageReaderState.Ready("<h1>git rotated</h1>")
        }

        assertEquals(HelpRoute.ManPageReader(gitEntry.key), restored.stateHolder.navigation.current)
        assertEquals("git", restored.stateHolder.homeQuery)
        assertEquals("ls", restored.stateHolder.manPageQuery)
        assertEquals(3, restored.stateHolder.manPageSection)
        assertEquals(2, gateway.commands.count { it.getArguments()?.lastOrNull() == gitEntry.path })
    }

    @Test
    fun `missing selected page after rescan pops back to man pages`() {
        val holder = HelpStateHolder(null)
        holder.openManPages()
        holder.openManPage(ManPageKey("gone", 1))
        val saved = Bundle()
        holder.save(saved)
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = { listOf(gitEntry) },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup(saved)
        val activity = controller.get()
        waitUntil("missing selection should pop back to man pages") {
            activity.manPages.size == 1 &&
                activity.stateHolder.navigation.current == HelpRoute.ManPages
        }
        assertFalse(activity.stateHolder.navigation.current is HelpRoute.ManPageReader)
    }

    @Test
    fun `scan failure yields empty error state and retry rescans`() {
        var scans = 0
        var fail = true
        HelpActivity.testHooks = HelpActivityHooks(
            gateway = gateway,
            scan = {
                scans += 1
                if (fail) throw IllegalStateException("boom") else listOf(gitEntry)
            },
            mandocPath = mandocFile,
            aproposPath = File(temp.root, "bin/missing-apropos"),
        )

        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication()),
        ).setup()
        val activity = controller.get()
        waitUntil("scan failure should finish loading") {
            scans == 1 && !activity.manPageScanLoading
        }
        assertTrue(activity.manPageScanFailed)
        assertTrue(activity.manPages.isEmpty())

        fail = false
        activity.retryManPageScan()
        waitUntil("retry should publish pages") {
            scans == 2 && activity.manPages.size == 1 && !activity.manPageScanFailed
        }
    }

    private fun waitUntil(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(message, condition())
    }

    private class FakeGateway(override var available: Boolean = true) : HelpSessionGateway {
        var session: TerminalSession? = null
        var reconnectCalls = 0
        var onReconnect: () -> Unit = {}
        val commands: MutableList<ExecutionCommand> =
            Collections.synchronizedList(ArrayList())
        val released: MutableList<TerminalSession> =
            Collections.synchronizedList(ArrayList())
        var onStart: (ExecutionCommand, HelpSessionClient, String?) -> TerminalSession? =
            { _, _, _ -> null }

        override fun start(
            command: ExecutionCommand,
            client: HelpSessionClient,
        ): TerminalSession? {
            commands += command
            val outputPath = command.getArguments()?.getOrNull(3)
            return onStart(command, client, outputPath)
        }

        override fun release(session: TerminalSession) {
            released += session
        }

        override fun reconnect() {
            reconnectCalls += 1
            onReconnect()
        }
    }
}
