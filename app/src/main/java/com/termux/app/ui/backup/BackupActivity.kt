package com.termux.app.ui.backup

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.termux.R
import com.termux.app.TermuxInstaller
import com.termux.app.TermuxService
import com.termux.app.activities.HelpActivity
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.data.backup.ApkAssetSource
import com.termux.app.data.backup.BackupDefaults
import com.termux.app.data.backup.BackupDependencyChecker
import com.termux.app.data.backup.BackupRunner
import com.termux.app.data.backup.BackupSnapshotReader
import com.termux.app.data.backup.AndroidSafDocumentTree
import com.termux.app.data.backup.BackupScriptProvisioner
import com.termux.app.data.backup.BackupTransferCoordinator
import com.termux.app.data.backup.ProcessRichProbe
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.ui.theme.ShellConfirmDialog
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Composition root for the backup screen: binds [TermuxService] so the CLI can run in a hidden
 * session, owns the view model, and hands [BackupScreen] its actions.
 */
class BackupActivity : ComponentActivity(), ServiceConnection {

    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var service: TermuxService? = null
    private lateinit var runner: BackupRunner
    private lateinit var viewModel: BackupViewModel
    private var bound = false
    private var pendingExport: BackupEntry? = null
    private var pendingLeave by mutableStateOf<BackupLeavePrompt?>(null)
    @Volatile
    private var sweptImports = false

    private val coordinator: BackupTransferCoordinator by lazy { BackupTransferCoordinator.get(this) }

    private val exportPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val entry = pendingExport
            pendingExport = null
            val status = viewModel.state.value.status ?: return@registerForActivityResult
            if (status.backend != "local" || uri == null || entry == null) return@registerForActivityResult
            val root = status.target
            persistTreePermission(uri)
            // applicationContext: the app-scoped coordinator's transfer coroutine outlives this
            // activity, and a captured Activity would leak the destroyed screen for the copy.
            coordinator.startExport(File(root, entry.name), AndroidSafDocumentTree(applicationContext, uri))
        }

    private val storagePermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            if (grants.values.any { it }) {
                TermuxInstaller.setupStorageSymlinks(this)
            }
            viewModel.open()
        }

    private val importPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val status = viewModel.state.value.status ?: return@registerForActivityResult
            if (status.backend != "local" || uri == null) return@registerForActivityResult
            val root = status.target
            persistTreePermission(uri)
            coordinator.startImport(AndroidSafDocumentTree(applicationContext, uri), File(root))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runner = BackupRunner(
            BackupDefaults.configDir,
            BackupDefaults.pythonPath,
            BackupDefaults.scriptPath,
            writeToPid = { pid, data -> service?.writeToHiddenSession(pid, data) ?: false },
        )
        viewModel = BackupViewModel(
            provisioner = BackupScriptProvisioner(
                ApkAssetSource(this),
                BackupDefaults.scriptInstallDir,
                BackupDefaults.scriptBinLink,
            ),
            snapshot = BackupSnapshotReader(
                BackupDefaults.rootDir,
                BackupDefaults.configFile,
                BackupDefaults.homeDir,
                freeSpace = { path ->
                    var probe = path
                    while (!probe.exists() && probe.parentFile != null) probe = probe.parentFile!!
                    runCatching { android.os.StatFs(probe.path).availableBytes }.getOrDefault(0L)
                },
            ),
            dependencies = BackupDependencyChecker(BackupDefaults.pythonPath, ProcessRichProbe()),
            runner = runner,
            startSession = { command, client -> createBackupSession(command, client) },
            async = { block -> workScope.launch { block() } },
            strings = AndroidBackupStrings(resources),
            releaseSession = { session -> service?.releaseHiddenSession(session) },
        )

        setContent {
            TermuxShellTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                BackupScreen(
                    state = state,
                    actions = actions(),
                    onBack = { requestBack() },
                    onHelp = {
                        HelpActivity.start(this, HelpTopicId.BACKUP_RESTORE)
                    },
                )
                pendingLeave?.let { prompt ->
                    val titleRes = when (prompt) {
                        BackupLeavePrompt.RUN -> R.string.backup_leave_title
                        BackupLeavePrompt.TRANSFER -> R.string.backup_leave_transfer_title
                        BackupLeavePrompt.INSTALL_DEPENDENCIES -> R.string.backup_leave_install_title
                        BackupLeavePrompt.REINSTALL_SCRIPT -> R.string.backup_leave_reinstall_title
                        BackupLeavePrompt.NONE -> R.string.backup_leave_title
                    }
                    val messageRes = when (prompt) {
                        BackupLeavePrompt.RUN -> R.string.backup_leave_message
                        BackupLeavePrompt.TRANSFER -> R.string.backup_leave_transfer_message
                        BackupLeavePrompt.INSTALL_DEPENDENCIES -> R.string.backup_leave_install_message
                        BackupLeavePrompt.REINSTALL_SCRIPT -> R.string.backup_leave_reinstall_message
                        BackupLeavePrompt.NONE -> R.string.backup_leave_message
                    }
                    ShellConfirmDialog(
                        title = stringResource(titleRes),
                        message = stringResource(messageRes),
                        confirmLabel = stringResource(R.string.backup_leave_confirm),
                        dismissLabel = stringResource(R.string.backup_leave_stay),
                        onConfirm = {
                            pendingLeave = null
                            finish()
                        },
                        onDismiss = { pendingLeave = null },
                    )
                }
            }
        }

        onBackPressedDispatcher.addCallback(this) { requestBack() }

        lifecycleScope.launch { runner.state.collect { viewModel.onProgress(it) } }
        lifecycleScope.launch {
            coordinator.state.collect { transfer -> viewModel.onTransfer(transfer) }
        }
        // Sweep stale import staging once the root is known, off the main thread and only when no
        // transfer is running. The coordinator refuses a sweep during a live import.
        lifecycleScope.launch {
            viewModel.state.collect { state ->
                val status = state.status ?: return@collect
                if (status.backend != "local") return@collect
                val root = status.target
                if (sweptImports || coordinator.state.value.running) return@collect
                workScope.launch {
                    if (coordinator.sweepStaleImports(File(root))) sweptImports = true
                }
            }
        }

        val intent = Intent(this, TermuxService::class.java)
        startService(intent)
        bound = bindService(intent, this, Context.BIND_AUTO_CREATE)
        if (!bound) {
            // Without a binder the hidden session cannot start, but status/list are disk reads;
            // let the screen leave its spinner and show what it can.
            viewModel.retry()
        }
    }

    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
        service = (binder as? TermuxService.LocalBinder)?.service
        viewModel.open()
    }

    /** Keeps the tree grant alive while the app-scoped transfer coordinator outlives this screen. */
    private fun persistTreePermission(uri: android.net.Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    /**
     * Packs [entry] into a single archive in the cache and opens a share sheet.
     *
     * The backup directory is left untouched; the archive is rewritten on every share so a stale
     * one can never be sent by mistake.
     */
    private fun shareBackup(entry: BackupEntry) {
        val status = viewModel.state.value.status ?: return
        if (status.backend != "local") return
        val source = File(status.target, entry.name)

        workScope.launch {
            try {
                // Unique target: two Share taps must not overwrite the archive the first share
                // sheet is still reading. The cache sweep removes old files later.
                val target = File(
                    BackupArchive.cacheDir(this@BackupActivity),
                    "${BackupArchive.archiveName(entry.name)}-${System.nanoTime()}",
                )
                BackupArchive.write(source, target)
                launch(Dispatchers.Main) {
                    if (isDestroyed || isFinishing) return@launch
                    try {
                        startActivity(BackupArchive.shareIntent(this@BackupActivity, target))
                    } catch (e: Exception) {
                        Toast.makeText(
                            applicationContext, R.string.backup_share_failed, Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            } catch (e: Exception) {
                launch(Dispatchers.Main) {
                    if (isDestroyed) return@launch
                    Toast.makeText(
                        applicationContext, R.string.backup_share_failed, Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    private fun createBackupSession(
        command: com.termux.shared.shell.command.ExecutionCommand,
        client: com.termux.app.data.backup.BackupSessionClient,
    ): com.termux.terminal.TerminalSession? {
        if (Looper.myLooper() == Looper.getMainLooper())
            return service?.createBackupSession(command, client)?.terminalSession

        // A late creation is released instead of leaking a hidden session nobody holds.
        return MainThreadGate.run(
            handler = Handler(Looper.getMainLooper()),
            timeoutMs = 5_000,
            block = { service?.createBackupSession(command, client)?.terminalSession },
            discard = { session -> service?.releaseHiddenSession(session) },
        )
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        service = null
        // The screen may still be open; stop showing a spinner that can no longer resolve.
        viewModel.retry()
    }

    /**
     * Leaving drops this screen's ownership of the hidden session: Cancel and the result would
     * disappear. Ask before that happens, not after.
     */
    private fun requestBack() {
        val prompt = backupLeavePrompt(viewModel.state.value)
        if (prompt != BackupLeavePrompt.NONE) {
            pendingLeave = prompt
        } else {
            finish()
        }
    }

    override fun onDestroy() {
        if (bound) {
            unbindService(this)
            bound = false
        }
        workScope.cancel()
        runner.close()
        super.onDestroy()
    }

    /** Asks for legacy storage access, then re-reads status so the header reflects the grant. */
    private fun requestStorageAccess() {
        storagePermission.launch(
            arrayOf(
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                android.Manifest.permission.READ_EXTERNAL_STORAGE,
            ),
        )
    }

    private fun actions() = BackupActions(
        onCreate = { viewModel.start(it) },
        onRestore = { viewModel.onRestore(it) },
        onConfirmRestore = { viewModel.onConfirmRestore() },
        onDeclineRestore = { viewModel.onDeclineRestore() },
        onConfirmAutorun = { viewModel.onConfirmAutorun() },
        onDeclineAutorun = { viewModel.onDeclineAutorun() },
        onDelete = { viewModel.onDelete(it) },
        onExport = { entry ->
            pendingExport = entry
            exportPicker.launch(null)
        },
        onShare = { entry -> shareBackup(entry) },
        onConfirmDelete = { viewModel.onConfirmDelete(it) },
        onDismissDialog = { viewModel.onDismissDialog() },
        onCancelTransfer = { coordinator.cancel() },
        onImport = { importPicker.launch(null) },
        onCancel = { viewModel.cancel() },
        onRetry = { viewModel.retry() },
        onReinstallScript = { viewModel.reinstallScript() },
        onGrantStorage = { requestStorageAccess() },
        onInstallDependencies = { viewModel.onInstallDependencies() },
        onRestart = {
            viewModel.onRestartHandled()
            sendBroadcast(
                Intent(TermuxConstants.TERMUX_APP.TERMUX_ACTIVITY.ACTION_RELOAD_STYLE).apply {
                    setPackage(packageName)
                    putExtra(TermuxConstants.TERMUX_APP.TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, false)
                },
            )
            finish()
        },
        onRestartHandled = { viewModel.onRestartHandled() },
    )
}
