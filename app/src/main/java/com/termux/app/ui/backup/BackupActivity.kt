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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.termux.R
import com.termux.app.TermuxInstaller
import com.termux.app.TermuxService
import com.termux.app.data.backup.ApkAssetSource
import com.termux.app.data.backup.BackupDefaults
import com.termux.app.data.backup.BackupRunner
import com.termux.app.data.backup.BackupSnapshotReader
import com.termux.app.data.backup.AndroidSafDocumentTree
import com.termux.app.data.backup.BackupScriptProvisioner
import com.termux.app.data.backup.BackupTransferCoordinator
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupRunState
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
    private var confirmLeave by mutableStateOf(false)
    @Volatile
    private var sweptImports = false

    private val coordinator: BackupTransferCoordinator by lazy { BackupTransferCoordinator.get(this) }

    private val exportPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val entry = pendingExport
            pendingExport = null
            val root = viewModel.state.value.status?.root ?: return@registerForActivityResult
            if (uri == null || entry == null) return@registerForActivityResult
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
            val root = viewModel.state.value.status?.root ?: return@registerForActivityResult
            if (uri == null) return@registerForActivityResult
            persistTreePermission(uri)
            coordinator.startImport(AndroidSafDocumentTree(this, uri), File(root))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runner = BackupRunner(BackupDefaults.configDir, BackupDefaults.scriptPath)
        viewModel = BackupViewModel(
            provisioner = BackupScriptProvisioner(
                ApkAssetSource(this),
                BackupDefaults.scriptInstallDir,
                BackupDefaults.scriptBinLink,
            ),
            snapshot = BackupSnapshotReader(
                BackupDefaults.rootDir,
                BackupDefaults.configFile,
                freeSpace = { path -> android.os.StatFs(path.path).availableBytes },
            ),
            runner = runner,
            startSession = { command, client -> createBackupSession(command, client) },
            async = { block -> workScope.launch { block() } },
            strings = AndroidBackupStrings(resources),
            releaseSession = { session -> service?.releaseHiddenSession(session) },
        )

        setContent {
            TermuxShellTheme {
                val state by viewModel.state.collectAsState()
                BackupScreen(
                    state = state,
                    actions = actions(),
                    onBack = { requestBack() },
                )
                if (confirmLeave) {
                    AlertDialog(
                        onDismissRequest = { confirmLeave = false },
                        title = { Text(stringResource(R.string.backup_leave_title)) },
                        text = { Text(stringResource(R.string.backup_leave_message)) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmLeave = false
                                finish()
                            }) { Text(stringResource(R.string.backup_leave_confirm)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmLeave = false }) {
                                Text(stringResource(R.string.backup_leave_stay))
                            }
                        },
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
                val root = state.status?.root ?: return@collect
                if (sweptImports || coordinator.state.value.running) return@collect
                workScope.launch {
                    if (coordinator.sweepStaleImports(File(root))) sweptImports = true
                }            }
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
     * Creates the hidden session on the main thread. The session constructor builds a `Handler`
     * for its screen updates, and a handler cannot be created on a dispatcher thread with no
     * `Looper`, which is where the runner calls this from.
     */
    /**
     * Packs [entry] into a single archive in the cache and opens a share sheet.
     *
     * The backup directory is left untouched; the archive is rewritten on every share so a stale
     * one can never be sent by mistake.
     */
    private fun shareBackup(entry: BackupEntry) {
        val root = viewModel.state.value.status?.root ?: return
        val source = File(root, entry.name)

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
                    startActivity(BackupArchive.shareIntent(this@BackupActivity, target))
                }
            } catch (e: Exception) {
                launch(Dispatchers.Main) {
                    if (isDestroyed) return@launch
                    Toast.makeText(
                        this@BackupActivity, R.string.backup_share_failed, Toast.LENGTH_LONG,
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
        if (viewModel.state.value.run?.state is BackupRunState.Running) {
            confirmLeave = true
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
        onVerify = { viewModel.onVerify(it) },
        onDelete = { viewModel.onDelete(it) },
        onPrune = { viewModel.onPrune(it) },
        onUndoRestore = { viewModel.undoRestore() },
        onRestore = { viewModel.onRestore(it) },
        onExport = { entry ->
            pendingExport = entry
            exportPicker.launch(null)
        },
        onShare = { entry -> shareBackup(entry) },
        onImport = { importPicker.launch(null) },
        onCancel = { viewModel.cancel() },
        onRetry = { viewModel.retry() },
        onReinstallScript = { viewModel.reinstallScript() },
        onGrantStorage = { requestStorageAccess() },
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
        onConfirmRestore = { entry, safety, packages -> viewModel.onConfirmRestore(entry, safety, packages) },
        onConfirmDelete = { viewModel.onConfirmDelete(it) },
        onDismissDialog = { viewModel.onDismissDialog() },
        onCancelTransfer = { coordinator.cancel() },
    )
}
