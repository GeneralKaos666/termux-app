package com.termux.app.api.file

import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.util.Patterns
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.ui.theme.ShellDialogTheming
import com.termux.app.ui.theme.shellColors
import com.termux.shared.android.PackageUtils
import com.termux.shared.data.DataUtils
import com.termux.shared.data.IntentUtils
import com.termux.shared.interact.MessageDialogUtils
import com.termux.shared.logger.Logger
import com.termux.shared.net.uri.UriScheme
import com.termux.shared.net.uri.UriUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxConstants.TERMUX_APP
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE
import com.termux.shared.termux.interact.TextInputDialogUtils
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern
import kotlin.coroutines.resume

class FileReceiverActivity : AppCompatActivity() {

    /**
     * If the activity should be finished when the name input dialog is dismissed. This is disabled
     * before showing an error dialog, since the act of showing the error dialog will cause the
     * name input dialog to be implicitly dismissed, and we do not want to finish the activity directly
     * when showing the error dialog.
     */
    private var mFinishOnDismissNameDialog = true

    /**
     * Whether a shared file is being copied to disk. The name dialog is dismissed as soon as its
     * button is pressed, so the dismiss listener must not close a stream the copy is still reading.
     */
    private var mSaveInProgress = false

    /** `onResume` runs again after every dialog, so the launch intent must be handled only once. */
    private val mIntentGate = ReceivedIntentGate()

    /** Test seams for the real foreground service start, received directory, size cap and thread. */
    internal var serviceStarter: (Intent) -> Unit = { startForegroundService(it) }
    internal var receiveDirectory: File = File(TERMUX_RECEIVEDIR)
    internal var maxReceivedBytes: Long = MAX_RECEIVED_BYTES
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    internal var contentOpener: (Uri, String?) -> SharedContent = { uri, subject ->
        openSharedContent(uri, subject)
    }

    override fun onResume() {
        super.onResume()

        if (!mIntentGate.begin()) return

        val intent = getIntent()
        val action = intent.action
        val type = intent.type
        val scheme = intent.scheme

        Logger.logVerbose(LOG_TAG, "Intent Received:\n" + IntentUtils.getIntentString(intent))

        val sharedTitle = IntentUtils.getStringExtraIfSet(intent, Intent.EXTRA_TITLE, null)

        if (Intent.ACTION_SEND == action && type != null) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val sharedUri: Uri? = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)

            if (sharedUri != null) {
                handleContentUri(sharedUri, sharedTitle)
            } else if (sharedText != null) {
                if (isSharedTextAnUrl(sharedText)) {
                    handleUrlAndFinish(sharedText)
                } else {
                    var subject = IntentUtils.getStringExtraIfSet(intent, Intent.EXTRA_SUBJECT, null)
                    if (subject == null) subject = sharedTitle
                    if (subject != null) subject += ".txt"
                    promptNameAndSave(ByteArrayInputStream(sharedText.toByteArray(StandardCharsets.UTF_8)), subject)
                }
            } else {
                showErrorDialogAndQuit(getString(R.string.file_receiver_error_no_content))
            }
        } else {
            val dataUri = intent.data

            if (dataUri == null) {
                showErrorDialogAndQuit(getString(R.string.file_receiver_error_no_data_uri))
                return
            }

            if (UriScheme.SCHEME_CONTENT == scheme) {
                handleContentUri(dataUri, sharedTitle)
            } else if (UriScheme.SCHEME_FILE == scheme) {
                handleFileUri(dataUri)
            } else {
                showErrorDialogAndQuit(getString(R.string.file_receiver_error_unable_receive))
            }
        }
    }

    fun showErrorDialogAndQuit(message: String) {
        mFinishOnDismissNameDialog = false
        MessageDialogUtils.showMessage(
            this,
            API_TAG, message,
            null, { dialog, which -> finish() },
            null, null,
            { dialog -> finish() },
        )
    }

    fun handleContentUri(uri: Uri, subjectFromIntent: String?) {
        // The provider is chosen by another app. Its query and open can block on IPC or disk, so
        // resolve both off the main thread and only then show the name dialog.
        loadSharedContent(
            errorFormatter = { getString(R.string.file_receiver_error_handle_shared, it.message) },
        ) {
            contentOpener(uri, subjectFromIntent)
        }
    }

    private fun handleFileUri(uri: Uri) {
        // Canonicalising and opening a local file can also block on disk, so keep it off the main
        // thread like shared content.
        loadSharedContent(
            errorFormatter = { it.message ?: getString(R.string.file_receiver_error_unable_receive) },
        ) {
            openSharedLocalFile(uri)
        }
    }

    private fun loadSharedContent(
        errorFormatter: (Throwable) -> String,
        open: () -> SharedContent,
    ) {
        lifecycleScope.launch {
            val opened = runCatching {
                withContext(ioDispatcher) { open() }
            }
            var handedOff = false
            try {
                if (isFinishing || isDestroyed) return@launch
                awaitResumedOrFinish()
                if (isFinishing || isDestroyed) return@launch
                opened.onSuccess {
                    handedOff = true
                    promptNameAndSave(it.stream, it.fileName)
                }.onFailure {
                    showErrorDialogAndQuit(errorFormatter(it))
                }
            } finally {
                // A share that never reached the dialog (paused, finished or failed) must not leak
                // the provider's content descriptor.
                if (!handedOff) opened.getOrNull()?.stream?.let { runCatching { it.close() } }
            }
        }
    }

    /** Waits until this activity is visible again, or returns immediately once it is gone. */
    private suspend fun awaitResumedOrFinish() {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (lifecycle.currentState == Lifecycle.State.DESTROYED) return
        suspendCancellableCoroutine { continuation ->
            val observer = object : LifecycleEventObserver {
                override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                    val state = source.lifecycle.currentState
                    if (state.isAtLeast(Lifecycle.State.RESUMED) ||
                        state == Lifecycle.State.DESTROYED
                    ) {
                        lifecycle.removeObserver(this)
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }
            }
            lifecycle.addObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
                lifecycle.currentState == Lifecycle.State.DESTROYED
            ) {
                lifecycle.removeObserver(observer)
                if (continuation.isActive) continuation.resume(Unit)
            }
            continuation.invokeOnCancellation { lifecycle.removeObserver(observer) }
        }
    }

    internal class SharedContent(val stream: InputStream, val fileName: String?)

    private fun openSharedLocalFile(uri: Uri): SharedContent {
        Logger.logVerbose(
            LOG_TAG,
            "uri: \"$uri\", path: \"${uri.path}\", fragment: \"${uri.fragment}\"",
        )

        // Get full path including fragment (anything after last "#")
        val path = UriUtils.getUriFilePathWithFragment(uri)
        if (DataUtils.isNullOrEmpty(path)) {
            throw SharedFileException(getString(R.string.file_receiver_error_invalid_path))
        }

        val file = try {
            File(path!!).canonicalFile
        } catch (e: IOException) {
            throw SharedFileException(getString(R.string.file_receiver_error_resolve_path, e.message))
        }

        // A file:// URI comes from another app and is read with this app's privileges, so never
        // let it point into app-private storage, /dev, /proc or any non-regular file.
        if (file.path.startsWith("/data/") || file.path.startsWith("/data_mirror/")) {
            throw SharedFileException(getString(R.string.file_receiver_error_private_storage))
        }
        if (!isSharedRegularFile(file)) {
            throw SharedFileException(getString(R.string.file_receiver_error_not_shared_file))
        }

        val inputStream = try {
            FileInputStream(file)
        } catch (e: FileNotFoundException) {
            throw SharedFileException(getString(R.string.file_receiver_error_open_file, e.message))
        }
        return SharedContent(inputStream, file.name)
    }

    private class SharedFileException(message: String) : Exception(message)

    /** True for an existing regular file inside primary shared storage. */
    private fun isSharedRegularFile(file: File): Boolean {
        val path = file.path
        if (path == "/dev" || path.startsWith("/dev/") || path == "/proc" || path.startsWith("/proc/")) {
            return false
        }
        if (!file.isFile) return false
        val storageRoot = runCatching {
            Environment.getExternalStorageDirectory().canonicalPath
        }.getOrNull() ?: return false
        return path == storageRoot || path.startsWith(storageRoot + File.separator)
    }

    private fun openSharedContent(uri: Uri, subjectFromIntent: String?): SharedContent {
        Logger.logVerbose(
            LOG_TAG,
            "uri: \"$uri\", path: \"${uri.path}\", fragment: \"${uri.fragment}\"",
        )

        var attachmentFileName: String? = null

        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        contentResolver.query(uri, projection, null, null, null).use { c ->
            if (c != null && c.moveToFirst()) {
                val fileNameColumnId = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (fileNameColumnId >= 0) attachmentFileName = c.getString(fileNameColumnId)
            }
        }

        if (attachmentFileName == null) attachmentFileName = subjectFromIntent
        if (attachmentFileName == null) attachmentFileName = UriUtils.getUriFileBasename(uri, true)

        val inputStream = contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException("Unable to open the shared content")
        return SharedContent(inputStream, attachmentFileName)
    }

    fun promptNameAndSave(inputStream: InputStream, attachmentFileName: String?) {
        val dialog = TextInputDialogUtils.textInputDialog(
            this, R.string.title_file_received, attachmentFileName,
            R.string.action_file_received_edit,
            TextInputDialogUtils.TextSetListener { text ->
                saveStreamWithNameAsync(inputStream, text) { outFile ->
                    if (outFile == null) return@saveStreamWithNameAsync

                    val editorProgramFile = File(EDITOR_PROGRAM)
                    if (!editorProgramFile.isFile) {
                        showErrorDialogAndQuit(getString(R.string.file_receiver_error_missing_editor))
                        return@saveStreamWithNameAsync
                    }

                    // Do this for the user if necessary:
                    //noinspection ResultOfMethodCallIgnored
                    editorProgramFile.setExecutable(true)

                    val scriptUri = UriUtils.getFileUri(EDITOR_PROGRAM)

                    val executeIntent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE, scriptUri)
                    executeIntent.setClass(this, TermuxService::class.java)
                    executeIntent.putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, arrayOf(outFile.getAbsolutePath()))
                    startServiceCompat(executeIntent)
                    finish()
                }
            },
            R.string.action_file_received_open_directory,
            TextInputDialogUtils.TextSetListener { text ->
                saveStreamWithNameAsync(inputStream, text) { outFile ->
                    if (outFile == null) return@saveStreamWithNameAsync

                    val executeIntent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE)
                    executeIntent.putExtra(TERMUX_SERVICE.EXTRA_WORKDIR, TERMUX_RECEIVEDIR)
                    executeIntent.setClass(this, TermuxService::class.java)
                    startServiceCompat(executeIntent)
                    finish()
                }
            },
            android.R.string.cancel,
            TextInputDialogUtils.TextSetListener {
                // The dialog can be cancelled before the stream is copied: close it here so a
                // cancelled share does not leak the content descriptor.
                runCatching { inputStream.close() }
                finish()
            },
            DialogInterface.OnDismissListener {
                // The copy owns the stream until it reports back, and it finishes the activity then:
                // finishing here would drop that report before the editor or the directory opens.
                if (mSaveInProgress) return@OnDismissListener
                runCatching { inputStream.close() }
                if (mFinishOnDismissNameDialog) finish()
            },
        )
        ShellDialogTheming.apply(dialog, shellColors(this), flatBackground = true)
    }

    /**
     * Copies [inputStream] to the received directory off the main thread and delivers the file, or
     * `null` after reporting the error, back on the main thread.
     */
    fun saveStreamWithNameAsync(inputStream: InputStream, attachmentFileName: String?, onResult: (File?) -> Unit) {
        mSaveInProgress = true
        lifecycleScope.launch {
            try {
                val result = withContext(ioDispatcher) { copyStreamToFile(inputStream, attachmentFileName) }
                // The copy can outlive the visible activity. Wait for RESUMED so starting the
                // foreground service or showing a dialog is never attempted from the background.
                awaitResumedOrFinish()
                if (isFinishing || isDestroyed) return@launch
                when (result) {
                    is SaveResult.Saved -> onResult(result.file)
                    is SaveResult.Failed -> {
                        showErrorDialogAndQuit(result.message)
                        onResult(null)
                    }
                }
            } finally {
                mSaveInProgress = false
            }
        }
    }

    /** The result of copying a shared stream, without any UI so it can run off the main thread. */
    private sealed class SaveResult {
        data class Saved(val file: File) : SaveResult()
        data class Failed(val message: String) : SaveResult()
    }

    private fun copyStreamToFile(inputStream: InputStream, attachmentFileName: String?): SaveResult {
        // The stream is closed on every path, including a rejected name or directory: once the copy
        // has started, the dialog's dismiss listener leaves the stream alone.
        inputStream.use { input ->
            val receiveDir = receiveDirectory

            val fileName = safeReceivedFileName(attachmentFileName)
            if (fileName == null) {
                return SaveResult.Failed(getString(R.string.file_receiver_error_empty_name))
            }

            if (!receiveDir.isDirectory && !receiveDir.mkdirs()) {
                return SaveResult.Failed(
                    getString(R.string.file_receiver_error_create_directory, receiveDir.absolutePath),
                )
            }

            val outFile = uniqueReceivedFile(receiveDir, fileName)
            if (!isDirectChildOf(receiveDir, outFile)) {
                return SaveResult.Failed(getString(R.string.file_receiver_error_empty_name))
            }

            try {
                var total = 0L
                var oversized = false
                FileOutputStream(outFile).use { f ->
                    val buffer = ByteArray(4096)
                    while (true) {
                        val readBytes = input.read(buffer)
                        if (readBytes <= 0) break
                        total += readBytes
                        if (total > maxReceivedBytes) {
                            oversized = true
                            break
                        }
                        f.write(buffer, 0, readBytes)
                    }
                }
                if (oversized) {
                    outFile.delete()
                    return SaveResult.Failed(getString(R.string.file_receiver_error_file_too_large))
                }
                return SaveResult.Saved(outFile)
            } catch (e: Exception) {
                // SecurityException when a provider revokes access mid-read, and any other runtime
                // failure, used to escape the coroutine and crash the app.
                Logger.logStackTraceWithMessage(LOG_TAG, "Error saving file", e)
                outFile.delete()
                return SaveResult.Failed(getString(R.string.file_receiver_error_save_file, e))
            }
        }
    }

    fun handleUrlAndFinish(url: String) {
        val urlOpenerProgramFile = File(URL_OPENER_PROGRAM)
        if (!urlOpenerProgramFile.isFile) {
            showErrorDialogAndQuit(getString(R.string.file_receiver_error_missing_url_opener))
            return
        }

        // Do this for the user if necessary:
        //noinspection ResultOfMethodCallIgnored
        urlOpenerProgramFile.setExecutable(true)

        val urlOpenerProgramUri = UriUtils.getFileUri(URL_OPENER_PROGRAM)

        val executeIntent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE, urlOpenerProgramUri)
        executeIntent.setClass(this, TermuxService::class.java)
        executeIntent.putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, arrayOf(url))
        startServiceCompat(executeIntent)
        finish()
    }

    /**
     * Starts [intent] as a foreground service; a background [startService] from this activity
     * would be refused. The OS can still refuse a foreground start, so log instead of crashing.
     */
    internal fun startServiceCompat(intent: Intent): Boolean {
        return try {
            serviceStarter(intent)
            true
        } catch (e: IllegalStateException) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to start foreground service", e)
            false
        }
    }

    companion object {
        private val TERMUX_RECEIVEDIR: String = TermuxConstants.TERMUX_FILES_DIR_PATH + "/home/downloads"
        private val EDITOR_PROGRAM: String = TermuxConstants.TERMUX_HOME_DIR_PATH + "/bin/termux-file-editor"
        private val URL_OPENER_PROGRAM: String = TermuxConstants.TERMUX_HOME_DIR_PATH + "/bin/termux-url-opener"

        private const val API_TAG = TermuxConstants.TERMUX_APP_NAME + "FileReceiver"

        private const val LOG_TAG = "FileReceiverActivity"

        /** Caps a received share like the 32 MiB background picture limit. */
        internal const val MAX_RECEIVED_BYTES: Long = 32L * 1024 * 1024

        @JvmStatic
        fun isSharedTextAnUrl(sharedText: String?): Boolean {
            if (sharedText == null || sharedText.isEmpty()) return false

            return Patterns.WEB_URL.matcher(sharedText).matches() ||
                Pattern.matches("magnet:\\?xt=urn:btih:.*?", sharedText)
        }

        /**
         * Update [TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME] component state depending on
         * [TermuxPropertyConstants.KEY_DISABLE_FILE_SHARE_RECEIVER] value and
         * [TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME] component state depending on
         * [TermuxPropertyConstants.KEY_DISABLE_FILE_VIEW_RECEIVER] value.
         */
        @JvmStatic
        fun updateFileReceiverActivityComponentsState(context: Context) {
            object : Thread() {
                override fun run() {
                    val properties = TermuxAppSharedProperties.getProperties()

                    var errmsg: String?
                    var state: Boolean

                    state = !properties.isFileShareReceiverDisabled()
                    Logger.logVerbose(
                        LOG_TAG,
                        "Setting " + TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME + " component state to " + state,
                    )
                    errmsg = PackageUtils.setComponentState(
                        context, TermuxConstants.TERMUX_PACKAGE_NAME,
                        TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME,
                        state, null, false, false,
                    )
                    if (errmsg != null)
                        Logger.logError(LOG_TAG, errmsg)

                    state = !properties.isFileViewReceiverDisabled()
                    Logger.logVerbose(
                        LOG_TAG,
                        "Setting " + TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME + " component state to " + state,
                    )
                    errmsg = PackageUtils.setComponentState(
                        context, TermuxConstants.TERMUX_PACKAGE_NAME,
                        TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME,
                        state, null, false, false,
                    )
                    if (errmsg != null)
                        Logger.logError(LOG_TAG, errmsg)
                }
            }.start()
        }
    }

}
