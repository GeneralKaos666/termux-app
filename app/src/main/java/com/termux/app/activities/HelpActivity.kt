package com.termux.app.activities

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.termux.R
import com.termux.app.TermuxApplication
import com.termux.app.TermuxService
import com.termux.app.data.help.HelpActivityHooks
import com.termux.app.data.help.HelpCatalog
import com.termux.app.data.help.HelpCommandBuilder
import com.termux.app.data.help.HelpCommandOutcome
import com.termux.app.data.help.HelpCommandRunner
import com.termux.app.data.help.HelpCompanions
import com.termux.app.data.help.HelpDefaults
import com.termux.app.data.help.HelpDiagnosticsCollector
import com.termux.app.data.help.HelpMainThreadGate
import com.termux.app.data.help.HelpSessionClient
import com.termux.app.data.help.HelpSessionGateway
import com.termux.app.domain.customization.diagnosticsLabel
import com.termux.app.domain.customization.nightModeName
import com.termux.app.domain.help.AproposParser
import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpDiagnosticsFormatter
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpNavState
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.HelpSearch
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.domain.help.ManPageFailure
import com.termux.app.domain.help.ManPageKey
import com.termux.app.domain.help.ManPageReaderState
import com.termux.app.domain.help.ManPageReaderTransitions
import com.termux.app.ui.help.HelpHomeScreen
import com.termux.app.ui.help.HelpManPagesScreen
import com.termux.app.ui.help.HelpReaderScreen
import com.termux.app.ui.help.HelpStateHolder
import com.termux.app.ui.help.HelpTopicScreen
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.app.ui.theme.barIconsShouldBeLight
import com.termux.app.ui.theme.shellColors
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.shared.theme.NightMode
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Composition root for the offline Help hub: owns navigation/search state, scans the manpage index,
 * binds [TermuxService] for hidden fixed-argv commands, and routes UI callbacks to state-only
 * Compose screens.
 */
class HelpActivity : AppCompatActivity(), ServiceConnection {

    internal lateinit var stateHolder: HelpStateHolder

    internal var manPages by mutableStateOf<List<ManPageEntry>>(emptyList())
        private set

    internal var manPageScanLoading by mutableStateOf(false)
        private set

    internal var manPageScanFailed by mutableStateOf(false)
        private set

    internal var readerState by mutableStateOf<ManPageReaderState>(ManPageReaderState.Idle)
        private set

    internal var manPagesServiceConnecting by mutableStateOf(false)
        private set

    internal var manPagesServiceConnectFailed by mutableStateOf(false)
        private set

    private var serviceAvailable by mutableStateOf(false)

    private lateinit var runtimeHooks: HelpActivityHooks
    private lateinit var companionStatuses: List<HelpCompanionStatus>
    private lateinit var commandBuilder: HelpCommandBuilder
    private lateinit var diagnosticsCollector: HelpDiagnosticsCollector
    private lateinit var gateway: HelpSessionGateway
    private lateinit var renderRunner: HelpCommandRunner
    private lateinit var aproposRunner: HelpCommandRunner

    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var service: TermuxService? = null
    private var bound = false
    private var scanJob: Job? = null
    private var aproposJob: Job? = null
    private var renderJob: Job? = null
    private var renderGeneration = 0
    private var aproposDone = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var serviceConnectTimeout: Runnable? = null
    private var scannedPages: List<ManPageEntry> = emptyList()
    private var descriptions: Map<ManPageKey, String> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        val customization = (application as? TermuxApplication)?.customizationRepository
        AppCompatActivityUtils.setNightMode(
            this,
            customization?.state?.value?.chrome?.mode?.nightModeName()
                ?: NightMode.TRUE.getName(),
            true,
        )
        super.onCreate(savedInstanceState)

        val colors = shellColors(this)
        window.setBackgroundDrawable(ColorDrawable(colors.background))
        @Suppress("DEPRECATION")
        window.statusBarColor = colors.background
        @Suppress("DEPRECATION")
        window.navigationBarColor = colors.background
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !barIconsShouldBeLight(colors.background, colors.background)
            isAppearanceLightNavigationBars = !barIconsShouldBeLight(colors.background, colors.background)
        }

        stateHolder = if (savedInstanceState != null) {
            HelpStateHolder(savedInstanceState)
        } else {
            HelpStateHolder(
                savedState = null,
                initialNavigation = HelpNavState.forLaunch(
                    intent.getStringExtra(EXTRA_HELP_TOPIC),
                ),
            )
        }

        val hooks = testHooks ?: HelpActivityHooks()
        runtimeHooks = hooks
        gateway = hooks.gateway ?: ServiceSessionGateway()
        commandBuilder = HelpCommandBuilder(HelpDefaults.prefixDir)
        diagnosticsCollector = HelpDiagnosticsCollector(
            this,
            runtimeHooks.mandocPath,
            runtimeHooks.aproposPath,
        )
        renderRunner = HelpCommandRunner(commandBuilder, gateway)
        aproposRunner = HelpCommandRunner(commandBuilder, gateway)
        companionStatuses = queryCompanionStatuses()
        refreshServiceState()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!handleBack()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        setContent {
            TermuxShellTheme {
                val route = stateHolder.navigation.current
                when (route) {
                    HelpRoute.Home -> {
                        val query = stateHolder.homeQuery
                        HelpHomeScreen(
                            topics = HelpCatalog.topics,
                            query = query,
                            searchResults = HelpSearch.search(query, HelpCatalog.topics, manPages),
                            installedManPageCount = manPages.size,
                            manPageScanLoading = manPageScanLoading,
                            scanFailed = manPageScanFailed,
                            onQueryChange = { stateHolder.homeQuery = it },
                            onTopicClick = { openTopic(it) },
                            onPageClick = { openManPage(it) },
                            onOpenManPages = { openManPages() },
                            onOpenWiki = { openExternal(HelpDefaults.wikiUrl) },
                            onRetryScan = { retryManPageScan() },
                            onBack = { navigateBack() },
                            onOpenManPagesFromSearch = { openManPagesFromSearch(it) },
                            selectedSection = stateHolder.homeSection,
                            onSectionChange = { stateHolder.homeSection = it },
                        )
                    }

                    is HelpRoute.Topic -> {
                        val topic = HelpCatalog.find(route.id)
                        if (topic != null) {
                            HelpTopicScreen(
                                topic = topic,
                                directEntry = route.directEntry,
                                companionStatuses = companionStatuses,
                                onRelatedTopic = { openTopic(it) },
                                onExternalLink = { openExternal(it) },
                                onBrowseAllHelp = { openHomeRoot() },
                                onBack = { navigateBack() },
                                onAction = ::performHelpAction,
                            )
                        }
                    }

                    HelpRoute.ManPages -> {
                        HelpManPagesScreen(
                            pages = manPages,
                            query = stateHolder.manPageQuery,
                            section = stateHolder.manPageSection,
                            loading = manPageScanLoading,
                            scanFailed = manPageScanFailed,
                            serviceAvailable = serviceAvailable,
                            serviceConnecting = manPagesServiceConnecting,
                            serviceConnectFailed = manPagesServiceConnectFailed,
                            onQueryChange = { stateHolder.manPageQuery = it },
                            onSectionChange = { stateHolder.manPageSection = it },
                            onPageClick = { openManPage(it) },
                            onRetryScan = { retryManPageScan() },
                            onBack = { navigateBack() },
                            onReconnectService = { reconnectManPagesService() },
                        )
                    }

                    is HelpRoute.ManPageReader -> {
                        HelpReaderScreen(
                            title = "${route.key.name}(${route.key.section})",
                            state = readerState,
                            backgroundArgb = colors.background,
                            foregroundArgb = colors.onBackground,
                            accentArgb = colors.primary,
                            onRetry = { retryManPageReader() },
                            onBack = { navigateBack() },
                        )
                    }
                }
            }
        }

        connectService()
        startScan()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        stateHolder.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
        service = (binder as? TermuxService.LocalBinder)?.service
        refreshServiceState()
        if (serviceAvailable) onServiceBecameAvailable()
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        service = null
        if (bound) {
            runCatching { unbindService(this) }
            bound = false
        }
        clearServiceConnectTimeout()
        refreshServiceState()
        aproposJob?.cancel()
        aproposJob = null
        aproposRunner.cancel()
        aproposDone = false
        if (manPagesServiceConnecting) {
            manPagesServiceConnecting = false
            manPagesServiceConnectFailed = true
        }
        val route = stateHolder.navigation.current
        if (route is HelpRoute.ManPageReader &&
            (readerState == ManPageReaderState.Connecting ||
                readerState == ManPageReaderState.Loading ||
                renderJob?.isActive == true)
        ) {
            cancelReader()
            readerState = ManPageReaderState.Failed(ManPageFailure.SERVICE_UNAVAILABLE)
        }
    }

    override fun onBindingDied(name: ComponentName?) {
        if (bound) {
            runCatching { unbindService(this) }
            bound = false
        }
        onServiceDisconnected(name)
    }

    override fun onNullBinding(name: ComponentName?) {
        onServiceDisconnected(name)
    }

    internal fun retryManPageScan() {
        startScan()
    }

    internal fun retryManPageReader() {
        val route = stateHolder.navigation.current as? HelpRoute.ManPageReader ?: return
        val entry = manPages.firstOrNull { it.key == route.key }
        if (entry == null) {
            cancelReader()
            readerState = ManPageReaderState.EmptyIndex
            return
        }
        refreshServiceState()
        if (!serviceAvailable) {
            cancelReaderJobOnly()
            clearServiceConnectTimeout()
            readerState = ManPageReaderState.Connecting
            gateway.reconnect()
            refreshServiceState()
            if (serviceAvailable) {
                onServiceBecameAvailable()
                return
            }
            scheduleServiceConnectTimeout()
            return
        }
        clearServiceConnectTimeout()
        beginReader(entry, push = false)
    }

    internal fun reconnectManPagesService() {
        refreshServiceState()
        if (serviceAvailable) {
            clearServiceConnectTimeout()
            manPagesServiceConnecting = false
            manPagesServiceConnectFailed = false
            return
        }
        clearServiceConnectTimeout()
        manPagesServiceConnecting = true
        manPagesServiceConnectFailed = false
        gateway.reconnect()
        refreshServiceState()
        if (serviceAvailable) {
            onServiceBecameAvailable()
            return
        }
        scheduleServiceConnectTimeout()
    }

    internal fun openManPage(entry: ManPageEntry) {
        beginReader(entry, push = true)
    }

    private fun startScan() {
        scanJob?.cancel()
        aproposJob?.cancel()
        aproposJob = null
        aproposRunner.cancel()
        aproposDone = false
        descriptions = emptyMap()
        manPageScanFailed = false
        manPageScanLoading = true
        val hooks = runtimeHooks
        scanJob = workScope.launch {
            val result = runCatching { hooks.scan(HelpDefaults.prefixDir) }
            withContext(Dispatchers.Main) {
                if (isDestroyed) return@withContext
                manPageScanLoading = false
                result.fold(
                    onSuccess = { entries -> applyScanSuccess(entries) },
                    onFailure = { applyScanFailure() },
                )
            }
        }
    }

    private fun applyScanSuccess(entries: List<ManPageEntry>) {
        scannedPages = entries.sortedWith(
            compareBy<ManPageEntry> { it.key.section }
                .thenBy { it.key.name.lowercase() }
                .thenBy { it.key.name },
        )
        manPageScanFailed = false
        publishPages()
        val route = stateHolder.navigation.current
        if (route is HelpRoute.ManPageReader) {
            val entry = manPages.firstOrNull { it.key == route.key }
            if (entry == null) {
                cancelReader()
                popReaderToManPages()
            } else if (renderJob?.isActive != true && readerState !is ManPageReaderState.Ready) {
                beginReader(entry, push = false)
            }
        }
        maybeRunApropos()
    }

    private fun applyScanFailure() {
        scannedPages = emptyList()
        descriptions = emptyMap()
        manPages = emptyList()
        manPageScanFailed = true
        if (stateHolder.navigation.current is HelpRoute.ManPageReader) {
            cancelReader()
            popReaderToManPages()
        }
    }

    private fun publishPages() {
        manPages = scannedPages.map { entry ->
            val description = descriptions[entry.key] ?: entry.description
            entry.copy(description = description)
        }
    }

    private fun maybeRunApropos() {
        if (manPageScanLoading || manPageScanFailed || scannedPages.isEmpty()) return
        if (aproposDone || aproposJob?.isActive == true) return
        refreshServiceState()
        if (!serviceAvailable) return
        aproposDone = true
        if (!runtimeHooks.aproposPath.isFile) return
        val hooks = runtimeHooks
        val output = File(helpCacheDir(), "apropos-${System.nanoTime()}.txt")
        aproposJob = workScope.launch {
            val outcome = aproposRunner.run(
                commandBuilder.apropos(),
                output,
                hooks.aproposTimeoutMs,
            )
            if (outcome is HelpCommandOutcome.Completed && outcome.exitStatus == 0) {
                val parsed = outcome.output?.let(AproposParser::parse).orEmpty()
                if (parsed.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (isDestroyed) return@withContext
                        descriptions = parsed
                        publishPages()
                    }
                }
            }
        }
    }

    private fun beginReader(entry: ManPageEntry, push: Boolean) {
        cancelReaderJobOnly()
        refreshServiceState()
        val next = ManPageReaderTransitions.start(
            hasPages = manPages.isNotEmpty(),
            selectedExists = manPages.any { it.key == entry.key },
            serviceAvailable = serviceAvailable,
            mandocAvailable = runtimeHooks.mandocPath.isFile,
        )
        readerState = next
        if (push) stateHolder.openManPage(entry.key)
        if (next == ManPageReaderState.Loading) launchRender(entry)
    }

    private fun launchRender(entry: ManPageEntry) {
        val hooks = runtimeHooks
        val generation = ++renderGeneration
        val output = File(helpCacheDir(), "render-${System.nanoTime()}.html")
        val command = commandBuilder.mandoc(entry.path)
        renderJob = workScope.launch {
            val outcome = renderRunner.run(command, output, hooks.renderTimeoutMs)
            withContext(Dispatchers.Main) {
                if (isDestroyed || generation != renderGeneration) return@withContext
                val route = stateHolder.navigation.current as? HelpRoute.ManPageReader
                if (route?.key != entry.key) return@withContext
                readerState = when (outcome) {
                    is HelpCommandOutcome.Completed -> ManPageReaderTransitions.complete(
                        outcome.exitStatus,
                        outcome.output,
                        timedOut = false,
                    )
                    HelpCommandOutcome.TimedOut -> ManPageReaderTransitions.complete(
                        null,
                        null,
                        timedOut = true,
                    )
                    HelpCommandOutcome.StartFailed -> ManPageReaderState.Failed(
                        if (serviceAvailable) {
                            ManPageFailure.RENDER_FAILED
                        } else {
                            ManPageFailure.SERVICE_UNAVAILABLE
                        },
                    )
                }
                renderJob = null
            }
        }
    }

    private fun cancelReaderJobOnly() {
        renderGeneration += 1
        renderJob?.cancel()
        renderJob = null
        renderRunner.cancel()
    }

    private fun cancelReader() {
        cancelReaderJobOnly()
        readerState = ManPageReaderState.Idle
    }

    private fun leaveReaderIfNeeded() {
        if (stateHolder.navigation.current is HelpRoute.ManPageReader) cancelReader()
    }

    private fun popReaderToManPages() {
        if (stateHolder.navigation.canPop) {
            stateHolder.back()
            if (stateHolder.navigation.current !is HelpRoute.ManPages) {
                stateHolder.openHomeRoot()
                stateHolder.openManPages()
            }
        } else {
            stateHolder.openHomeRoot()
            stateHolder.openManPages()
        }
    }

    private fun onServiceBecameAvailable() {
        clearServiceConnectTimeout()
        manPagesServiceConnecting = false
        manPagesServiceConnectFailed = false
        maybeRunApropos()
        val route = stateHolder.navigation.current as? HelpRoute.ManPageReader ?: return
        val entry = manPages.firstOrNull { it.key == route.key } ?: return
        val state = readerState
        if (state == ManPageReaderState.Idle ||
            state == ManPageReaderState.Connecting ||
            (state is ManPageReaderState.Failed &&
                state.reason == ManPageFailure.SERVICE_UNAVAILABLE)
        ) {
            beginReader(entry, push = false)
        }
    }

    private fun scheduleServiceConnectTimeout() {
        clearServiceConnectTimeout()
        val timeoutMs = runtimeHooks.connectTimeoutMs.coerceAtLeast(1L)
        val timeout = Runnable {
            serviceConnectTimeout = null
            refreshServiceState()
            if (serviceAvailable) {
                onServiceBecameAvailable()
                return@Runnable
            }
            val route = stateHolder.navigation.current
            if (route is HelpRoute.ManPageReader &&
                readerState == ManPageReaderState.Connecting
            ) {
                cancelReaderJobOnly()
                readerState = ManPageReaderState.Failed(ManPageFailure.SERVICE_UNAVAILABLE)
            }
            if (manPagesServiceConnecting) {
                manPagesServiceConnecting = false
                manPagesServiceConnectFailed = true
            }
        }
        serviceConnectTimeout = timeout
        mainHandler.postDelayed(timeout, timeoutMs)
    }

    private fun clearServiceConnectTimeout() {
        serviceConnectTimeout?.let { mainHandler.removeCallbacks(it) }
        serviceConnectTimeout = null
    }

    internal fun performHelpAction(action: HelpAction) {
        when (action) {
            HelpAction.CopyDiagnostics -> copyDiagnostics()
            is HelpAction.OpenSettings -> openHelpSettings(action.target)
        }
    }

    private fun openHelpSettings(target: HelpSettingsTarget) {
        val intent = helpSettingsIntent(this, target)
        try {
            runtimeHooks.launchActivity?.invoke(intent) ?: startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.help_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyDiagnostics() {
        val facts = diagnosticsCollector.collect(
            sessionCount = service?.getTermuxSessionsSize(),
            manPageCount = if (manPageScanLoading) null else manPages.size,
            manPageScanFailed = manPageScanFailed,
            companionStatuses = companionStatuses,
            nightMode = (application as? TermuxApplication)?.customizationRepository
                ?.state?.value?.chrome?.mode?.diagnosticsLabel(),
        )
        val text = HelpDiagnosticsFormatter.format(facts)
        val label = HelpDiagnosticsFormatter.HEADER
        val copied = runtimeHooks.clipboardWriter?.invoke(label, text) ?: runCatching {
            val clipboard = getSystemService(ClipboardManager::class.java)
                ?: return@runCatching false
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
        Toast.makeText(
            this,
            if (copied) {
                R.string.help_diagnostics_copied
            } else {
                R.string.help_diagnostics_copy_failed
            },
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun openTopic(id: HelpTopicId) {
        leaveReaderIfNeeded()
        stateHolder.openTopic(id)
    }

    private fun openManPages() {
        leaveReaderIfNeeded()
        stateHolder.openManPages()
    }

    internal fun openManPagesFromSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            stateHolder.manPageQuery = trimmed
            stateHolder.manPageSection = null
        }
        openManPages()
    }

    private fun openHomeRoot() {
        leaveReaderIfNeeded()
        stateHolder.openHomeRoot()
    }

    private fun handleBack(): Boolean {
        val wasReader = stateHolder.navigation.current is HelpRoute.ManPageReader
        val popped = stateHolder.back()
        if (wasReader) cancelReader()
        return popped
    }

    private fun navigateBack() {
        if (!handleBack()) finish()
    }

    private fun refreshServiceState() {
        serviceAvailable = gateway.available
    }

    private fun connectService() {
        if (runtimeHooks.gateway != null) return
        val serviceIntent = Intent(this, TermuxService::class.java)
        runCatching { startService(serviceIntent) }
        if (service == null && bound) {
            runCatching { unbindService(this) }
            bound = false
        }
        if (!bound) {
            bound = runCatching {
                bindService(serviceIntent, this, Context.BIND_AUTO_CREATE)
            }.getOrDefault(false)
        }
        refreshServiceState()
    }

    private fun helpCacheDir(): File = File(cacheDir, HelpDefaults.cacheSubdir).apply { mkdirs() }

    private fun queryCompanionStatuses(): List<HelpCompanionStatus> =
        HelpCompanions.apps.map { app ->
            val installed = try {
                packageManager.getPackageInfo(app.packageName, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
            HelpCompanionStatus(app.id, installed)
        }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.help_no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        navigateBack()
        return true
    }

    override fun onDestroy() {
        clearServiceConnectTimeout()
        cancelReader()
        aproposJob?.cancel()
        aproposJob = null
        aproposRunner.cancel()
        scanJob?.cancel()
        scanJob = null
        workScope.cancel()
        if (bound) {
            runCatching { unbindService(this) }
            bound = false
        }
        service = null
        super.onDestroy()
    }

    private inner class ServiceSessionGateway : HelpSessionGateway {
        override val available: Boolean get() = service != null

        override fun start(command: ExecutionCommand, client: HelpSessionClient): TerminalSession? {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                return service?.createBackupSession(command, client)?.terminalSession
            }
            return HelpMainThreadGate.run(
                handler = Handler(Looper.getMainLooper()),
                timeoutMs = 5_000,
                block = { service?.createBackupSession(command, client)?.terminalSession },
                discard = { session -> service?.releaseHiddenSession(session) },
            )
        }

        override fun release(session: TerminalSession) {
            service?.releaseHiddenSession(session)
        }

        override fun reconnect() {
            connectService()
        }
    }

    companion object {
        const val EXTRA_HELP_TOPIC = "com.termux.app.help.EXTRA_TOPIC"

        internal var testHooks: HelpActivityHooks? = null

        fun intent(context: Context, topic: HelpTopicId? = null): Intent =
            Intent(context, HelpActivity::class.java).apply {
                if (topic != null) putExtra(EXTRA_HELP_TOPIC, topic.wire)
            }

        fun start(context: Context, topic: HelpTopicId? = null) {
            context.startActivity(intent(context, topic))
        }
    }
}
