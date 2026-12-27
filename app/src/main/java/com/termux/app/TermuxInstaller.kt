package com.termux.app

import android.annotation.SuppressLint
import android.app.Activity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.app.ProgressDialog
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.system.Os
import android.util.Pair
import android.view.WindowManager
import com.termux.R
import com.termux.app.ui.firstrun.BootstrapStage
import com.termux.app.ui.theme.ShellDialogTheming
import com.termux.app.ui.theme.shellColors
import com.termux.shared.android.PackageUtils
import com.termux.shared.errors.Error
import com.termux.shared.file.FileUtils
import com.termux.shared.interact.MessageDialogUtils
import com.termux.shared.logger.Logger
import com.termux.shared.markdown.MarkdownUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR
import com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR_PATH
import com.termux.shared.termux.TermuxConstants.TERMUX_STAGING_PREFIX_DIR
import com.termux.shared.termux.TermuxConstants.TERMUX_STAGING_PREFIX_DIR_PATH
import com.termux.shared.termux.TermuxUtils
import com.termux.shared.termux.crash.TermuxCrashUtils
import com.termux.shared.termux.file.TermuxFileUtils
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.ArrayList
import java.util.zip.ZipInputStream

/**
 * Thread-safe state of the one in-flight bootstrap install and the caller currently attached to it.
 * A recreated activity replaces the caller via [attach] and receives the current stage again;
 * [detach] clears a destroyed activity so the state never retains it.
 */
internal class BootstrapInstallState {
    data class Caller(
        val activity: Activity,
        val listener: TermuxInstaller.BootstrapProgressListener,
        val whenDone: Runnable,
    )

    data class Completion(
        val listener: TermuxInstaller.BootstrapProgressListener?,
        val whenDone: Runnable?,
        val failureReason: String?,
    )

    private val lock = Any()
    private var installing = false
    private var stage: BootstrapStage? = null
    private var failureReason: String? = null
    private var activity: Activity? = null
    private var listener: TermuxInstaller.BootstrapProgressListener? = null
    private var whenDone: Runnable? = null
    private var cancelRequested = false
    private var worker: Thread? = null

    fun isInstalling(): Boolean = synchronized(lock) { installing }

    fun currentStage(): BootstrapStage? = synchronized(lock) { stage }

    fun currentFailureReason(): String? = synchronized(lock) { failureReason }

    fun isCancelRequested(): Boolean = synchronized(lock) { cancelRequested }

    fun setWorker(thread: Thread?) {
        synchronized(lock) { worker = thread }
    }

    /**
     * Requests cancellation of the active install and interrupts its worker so it can stop at the
     * next safe checkpoint. Returns false when no install is running.
     */
    fun requestCancel(): Boolean {
        val target: Thread?
        synchronized(lock) {
            if (!installing) return false
            cancelRequested = true
            target = worker
        }
        target?.interrupt()
        return true
    }

    /**
     * Attaches the current caller. Returns true when this call started the install, or false when
     * an install was already in flight and the new caller received the current stage replay.
     */
    fun attach(activity: Activity, listener: TermuxInstaller.BootstrapProgressListener, whenDone: Runnable): Boolean {
        var started = false
        synchronized(lock) {
            if (installing) {
                val replay = stage
                this.activity = activity
                this.listener = listener
                this.whenDone = whenDone
                if (replay != null) listener.onStage(replay)
                return false
            }
            installing = true
            stage = null
            failureReason = null
            cancelRequested = false
            worker = null
            this.activity = activity
            this.listener = listener
            this.whenDone = whenDone
            started = true
        }
        return started
    }

    fun updateStage(stage: BootstrapStage) {
        synchronized(lock) {
            this.stage = stage
            listener?.onStage(stage)
        }
    }

    fun setFailureReason(reason: String?) {
        synchronized(lock) { failureReason = reason }
    }

    fun currentCaller(): Caller? = synchronized(lock) {
        val currentActivity = activity ?: return null
        val currentListener = listener ?: return null
        val currentWhenDone = whenDone ?: return null
        Caller(currentActivity, currentListener, currentWhenDone)
    }

    /** Clears the attached caller if it belongs to [activity], e.g. when that activity is destroyed. */
    fun detach(activity: Activity) {
        synchronized(lock) {
            if (this.activity === activity) {
                this.activity = null
                listener = null
                whenDone = null
            }
        }
    }

    /** Marks the install finished and clears the caller, stage and failure state. */
    fun finish(): Completion = synchronized(lock) {
        val completion = Completion(listener, whenDone, failureReason)
        installing = false
        stage = null
        failureReason = null
        cancelRequested = false
        worker = null
        activity = null
        listener = null
        whenDone = null
        completion
    }

    /** Clears all state, including an in-flight install marker; for tests only. */
    internal fun reset() {
        synchronized(lock) {
            installing = false
            stage = null
            failureReason = null
            cancelRequested = false
            worker = null
            activity = null
            listener = null
            whenDone = null
        }
    }
}

/**
 * Install the Termux bootstrap packages if necessary by following the below steps:
 *
 * (1) If $PREFIX already exist, assume that it is correct and be done. Note that this relies on that we do not create a
 * broken $PREFIX directory below.
 *
 * (2) A progress dialog is shown with "Installing..." message and a spinner.
 *
 * (3) A staging directory, $STAGING_PREFIX, is cleared if left over from broken installation below.
 *
 * (4) The zip file is loaded from a shared library.
 *
 * (5) The zip, containing entries relative to the $PREFIX, is is downloaded and extracted by a zip input stream
 * continuously encountering zip file entries:
 *
 * (5.1) If the zip entry encountered is SYMLINKS.txt, go through it and remember all symlinks to setup.
 *
 * (5.2) For every other zip entry, extract it into $STAGING_PREFIX and set execute permissions if necessary.
 */
class TermuxInstaller private constructor() {

    /** Receives the install stages; called from the install thread, so marshal to the main thread. */
    fun interface BootstrapProgressListener {
        fun onStage(stage: BootstrapStage)

        /**
         * Called when the install ends without a usable prefix, so a caller showing progress can
         * leave that state. [reason] is a short, plain-language cause when one is available. A
         * failure is reported on the main thread; the default is a no-op for callers that do not
         * show progress.
         */
        fun onFailure(reason: String? = null) {}

        /** Called when the install stopped at the user's request after partial output was removed. */
        fun onCancelled() {}
    }

    companion object {
        private const val LOG_TAG = "TermuxInstaller"

        /** Shared state of the in-flight install and the current caller. */
        @SuppressLint("StaticFieldLeak")
        internal val installState = BootstrapInstallState()

        /** A listener that ignores every stage, used by callers that do not show progress. */
        private val NO_STAGE_LISTENER = BootstrapProgressListener { }

        /** Whether the bootstrap prefix directory is fully installed (exists and is not empty). */
        @JvmStatic
        fun isBootstrapInstalled(): Boolean {
            return FileUtils.directoryFileExists(TERMUX_PREFIX_DIR_PATH, true) &&
                !TermuxFileUtils.isTermuxPrefixDirectoryEmpty()
        }

        /** Whether a bootstrap install is currently running in the background. */
        @JvmStatic
        fun isBootstrapInstalling(): Boolean = installState.isInstalling()

        /**
         * Requests cancellation of the running bootstrap install. The worker stops at its next
         * checkpoint, deletes partial staging/prefix output and reports [BootstrapProgressListener.onCancelled].
         */
        @JvmStatic
        fun cancelBootstrapInstall(): Boolean = installState.requestCancel()

        /** Clears the attached caller for [activity] when it is destroyed. */
        @JvmStatic
        fun detach(activity: Activity) {
            installState.detach(activity)
        }

        /** Runs the completion callback on the main thread, exactly once for the running install. */
        @Suppress("DEPRECATION")
        private fun finishBootstrapInstall(
            success: Boolean,
            progress: ProgressDialog?,
            cancelled: Boolean = false,
        ) {
            val completion = installState.finish()
            try {
                progress?.dismiss()
            } catch (e: RuntimeException) {
                // Activity already dismissed - ignore.
            }
            when {
                cancelled -> completion.listener?.onCancelled()
                success -> completion.whenDone?.run()
                else -> completion.listener?.onFailure(completion.failureReason)
            }
        }

        /** Completes the in-flight test install on the main thread; for tests only. */
        @JvmStatic
        internal fun finishBootstrapInstallForTest(success: Boolean, cancelled: Boolean = false) {
            Handler(Looper.getMainLooper()).post { finishBootstrapInstall(success, null, cancelled) }
        }

        private class BootstrapInstallCancelled : RuntimeException("Bootstrap install cancelled")

        private fun ensureInstallActive() {
            if (installState.isCancelRequested()) throw BootstrapInstallCancelled()
        }

        /** Removes staging and prefix output left behind by a cancelled install. */
        private fun deletePartialBootstrap() {
            FileUtils.deleteFile("termux prefix staging directory", TERMUX_STAGING_PREFIX_DIR_PATH, true)
            FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true)
        }

        /** Performs bootstrap setup if necessary. */
        @JvmStatic
        fun setupBootstrapIfNeeded(activity: Activity, whenDone: Runnable) {
            setupBootstrapIfNeeded(activity, NO_STAGE_LISTENER, whenDone)
        }

        /** Performs bootstrap setup if necessary, reporting [listener] each stage it enters. */
        // The legacy install path still uses ProgressDialog, a thin AlertDialog kept for older flows.
        @Suppress("DEPRECATION")
        @JvmStatic
        fun setupBootstrapIfNeeded(
            activity: Activity,
            listener: BootstrapProgressListener,
            whenDone: Runnable,
        ) {
            setupBootstrapIfNeeded(activity, listener, whenDone, showDialogs = true)
        }

        /**
         * Performs bootstrap setup if necessary.
         *
         * With [showDialogs] false the caller owns progress and error UI: the installer never opens
         * its legacy progress or error dialogs and reports a short failure [BootstrapProgressListener.onFailure]
         * reason instead. The first-run Compose overlay uses this path so the two never stack.
         */
        @Suppress("DEPRECATION")
        @JvmStatic
        fun setupBootstrapIfNeeded(
            activity: Activity,
            listener: BootstrapProgressListener,
            whenDone: Runnable,
            showDialogs: Boolean,
        ) {
            // Recreating the activity mid-install reattaches to the running install before any
            // environment checks. The install already passed them when it started, and the
            // recreated caller must not fail setup (and clear its progress UI) just because the
            // filesystem or primary-user check is temporarily unavailable.
            if (installState.isInstalling()) {
                installState.attach(activity, listener, whenDone)
                return
            }

            val bootstrapErrorMessage: String
            val filesDirectoryAccessibleError: Error?

            // This will also call Context.getFilesDir(), which should ensure that termux files directory
            // is created if it does not already exist
            filesDirectoryAccessibleError = TermuxFileUtils.isTermuxFilesDirectoryAccessible(activity, true, true)
            val isFilesDirectoryAccessible = filesDirectoryAccessibleError == null

            // Termux can only be run as the primary user (device owner) since only that
            // account has the expected file system paths. Verify that:
            if (!PackageUtils.isCurrentUserThePrimaryUser(activity)) {
                bootstrapErrorMessage = activity.getString(
                    R.string.bootstrap_error_not_primary_user_message,
                    MarkdownUtils.getMarkdownCodeForString(TERMUX_PREFIX_DIR_PATH, false),
                )
                Logger.logError(LOG_TAG, "isFilesDirectoryAccessible: $isFilesDirectoryAccessible")
                Logger.logError(LOG_TAG, bootstrapErrorMessage)
                sendBootstrapCrashReportNotification(activity, bootstrapErrorMessage)
                if (showDialogs) {
                    MessageDialogUtils.exitAppWithErrorMessage(
                        activity,
                        activity.getString(R.string.bootstrap_error_title),
                        bootstrapErrorMessage,
                    )
                }
                listener.onFailure(bootstrapFailureReason(bootstrapErrorMessage))
                return
            }

            if (!isFilesDirectoryAccessible) {
                var message = Error.getMinimalErrorString(filesDirectoryAccessibleError)
                //noinspection SdCardPath
                if (PackageUtils.isAppInstalledOnExternalStorage(activity) &&
                    TermuxConstants.TERMUX_FILES_DIR_PATH != activity.getFilesDir().getAbsolutePath().replace(Regex("^/data/user/0/"), "/data/data/")
                ) {
                    message += "\n\n" + activity.getString(
                        R.string.bootstrap_error_installed_on_portable_sd,
                        MarkdownUtils.getMarkdownCodeForString(TERMUX_PREFIX_DIR_PATH, false),
                    )
                }

                Logger.logError(LOG_TAG, message)
                sendBootstrapCrashReportNotification(activity, message)
                if (showDialogs) {
                    MessageDialogUtils.showMessage(
                        activity,
                        activity.getString(R.string.bootstrap_error_title),
                        message, null,
                    )
                }
                listener.onFailure(bootstrapFailureReason(message))
                return
            }

            // If prefix directory exists, even if its a symlink to a valid directory and symlink is not broken/dangling.
            // An install already in flight owns the prefix until it finishes, so a recreated caller
            // must reattach to it instead of treating a transient directory as installed.
            if (!installState.isInstalling()) {
                if (FileUtils.directoryFileExists(TERMUX_PREFIX_DIR_PATH, true)) {
                    if (TermuxFileUtils.isTermuxPrefixDirectoryEmpty()) {
                        Logger.logInfo(
                            LOG_TAG,
                            "The termux prefix directory \"$TERMUX_PREFIX_DIR_PATH\" exists but is empty or only contains specific unimportant files.",
                        )
                    } else {
                        whenDone.run()
                        return
                    }
                } else if (FileUtils.fileExists(TERMUX_PREFIX_DIR_PATH, false)) {
                    Logger.logInfo(
                        LOG_TAG,
                        "The termux prefix directory \"$TERMUX_PREFIX_DIR_PATH\" does not exist but another file exists at its destination.",
                    )
                }
            }

            // An install already running (e.g. the activity was recreated mid-install) replaces the
            // current caller and replays the current stage; only the first caller starts the thread.
            if (!installState.attach(activity, listener, whenDone)) return

            // The first-run overlay owns progress UI; the legacy path keeps the blocking dialog.
            val progress = if (showDialogs) {
                ProgressDialog.show(
                    activity, null, activity.getString(R.string.bootstrap_installer_body), true, false,
                )
            } else {
                null
            }
            // The overlay-owned path must not capture the activity across recreation.
            val installContext: Context = if (showDialogs) activity else activity.applicationContext
            val installThread = object : Thread() {
                override fun run() {
                    var installSucceeded = false
                    var installCancelled = false
                    try {
                        ensureInstallActive()
                        Logger.logInfo(LOG_TAG, "Installing " + TermuxConstants.TERMUX_APP_NAME + " bootstrap packages.")

                        var error: Error?

                        // Delete prefix staging directory or any file at its destination
                        error = FileUtils.deleteFile("termux prefix staging directory", TERMUX_STAGING_PREFIX_DIR_PATH, true)
                        if (error != null) {
                            reportBootstrapFailure(installContext, Error.getErrorMarkdownString(error), showDialogs)
                            return
                        }
                        ensureInstallActive()

                        // Delete prefix directory or any file at its destination
                        error = FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true)
                        if (error != null) {
                            reportBootstrapFailure(installContext, Error.getErrorMarkdownString(error), showDialogs)
                            return
                        }
                        ensureInstallActive()

                        // Create prefix staging directory if it does not already exist and set required permissions
                        error = TermuxFileUtils.isTermuxPrefixStagingDirectoryAccessible(true, true)
                        if (error != null) {
                            reportBootstrapFailure(installContext, Error.getErrorMarkdownString(error), showDialogs)
                            return
                        }
                        ensureInstallActive()

                        // Create prefix directory if it does not already exist and set required permissions
                        error = TermuxFileUtils.isTermuxPrefixDirectoryAccessible(true, true)
                        if (error != null) {
                            reportBootstrapFailure(installContext, Error.getErrorMarkdownString(error), showDialogs)
                            return
                        }
                        ensureInstallActive()

                        Logger.logInfo(
                            LOG_TAG,
                            "Extracting bootstrap zip to prefix staging directory \"$TERMUX_STAGING_PREFIX_DIR_PATH\".",
                        )

                        val buffer = ByteArray(8096)
                        val symlinks = ArrayList<Pair<String, String>>(50)

                        installState.updateStage(BootstrapStage.DOWNLOADING)
                        val zipBytes = loadZipBytes()
                        ensureInstallActive()
                        installState.updateStage(BootstrapStage.EXTRACTING)
                        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zipInput ->
                            while (true) {
                                ensureInstallActive()
                                val zipEntry = zipInput.getNextEntry() ?: break
                                if (zipEntry.getName() == "SYMLINKS.txt") {
                                    val symlinksReader = BufferedReader(InputStreamReader(zipInput))
                                    while (true) {
                                        val line = symlinksReader.readLine() ?: break
                                        val parts = line.split("←").dropLastWhile { it.isEmpty() }
                                        if (parts.size != 2)
                                            throw RuntimeException("Malformed symlink line: $line")
                                        val oldPath = parts[0]
                                        val newPath = getZipEntryTarget(TERMUX_STAGING_PREFIX_DIR, parts[1]).absolutePath
                                        symlinks.add(Pair.create(oldPath, newPath))

                                        val symlinkDirectoryError = ensureDirectoryExists(File(newPath).parentFile!!)
                                        if (symlinkDirectoryError != null) {
                                            reportBootstrapFailure(installContext, Error.getErrorMarkdownString(symlinkDirectoryError), showDialogs)
                                            return
                                        }
                                    }
                                } else {
                                    val zipEntryName = zipEntry.getName()
                                    val targetFile = getZipEntryTarget(TERMUX_STAGING_PREFIX_DIR, zipEntryName)
                                    val isDirectory = zipEntry.isDirectory

                                    val entryDirectoryError = ensureDirectoryExists(if (isDirectory) targetFile else targetFile.getParentFile())
                                    if (entryDirectoryError != null) {
                                        reportBootstrapFailure(installContext, Error.getErrorMarkdownString(entryDirectoryError), showDialogs)
                                        return
                                    }

                                    if (!isDirectory) {
                                        FileOutputStream(targetFile).use { outStream ->
                                            while (true) {
                                                ensureInstallActive()
                                                val readBytes = zipInput.read(buffer)
                                                if (readBytes == -1) break
                                                outStream.write(buffer, 0, readBytes)
                                            }
                                        }
                                        if (zipEntryName.startsWith("bin/") || zipEntryName.startsWith("libexec") ||
                                            zipEntryName.startsWith("lib/apt/apt-helper") || zipEntryName.startsWith("lib/apt/methods")
                                        ) {
                                            //noinspection OctalInteger
                                            Os.chmod(targetFile.getAbsolutePath(), 448) // 0700
                                        }
                                    }
                                }
                            }
                        }

                        ensureInstallActive()
                        if (symlinks.isEmpty())
                            throw RuntimeException("No SYMLINKS.txt encountered")
                        for (symlink in symlinks) {
                            ensureInstallActive()
                            Os.symlink(symlink.first, symlink.second)
                        }

                        ensureInstallActive()
                        installState.updateStage(BootstrapStage.FINISHING)
                        Logger.logInfo(LOG_TAG, "Moving termux prefix staging to prefix directory.")

                        if (!TERMUX_STAGING_PREFIX_DIR.renameTo(TERMUX_PREFIX_DIR)) {
                            throw RuntimeException("Moving termux prefix staging to prefix directory failed")
                        }
                        ensureInstallActive()

                        Logger.logInfo(LOG_TAG, "Bootstrap packages installed successfully.")

                        // Recreate env file since termux prefix was wiped earlier
                        TermuxShellEnvironment.writeEnvironmentToFile(installContext)
                        ensureInstallActive()

                        installSucceeded = true
                    } catch (cancelled: BootstrapInstallCancelled) {
                        installCancelled = true
                    } catch (t: Throwable) {
                        if (installState.isCancelRequested()) {
                            installCancelled = true
                        } else {
                            // loadZipBytes() can throw an Error (UnsatisfiedLinkError, OutOfMemoryError),
                            // which would otherwise leave the overlay with no explanation at all.
                            reportBootstrapFailure(
                                installContext,
                                Logger.getStackTracesMarkdownString(null, Logger.getStackTracesStringArray(t)),
                                showDialogs,
                            )
                        }
                    } finally {
                        if (installCancelled) {
                            deletePartialBootstrap()
                        }
                        val success = installSucceeded
                        val cancelled = installCancelled
                        Handler(Looper.getMainLooper()).post {
                            finishBootstrapInstall(success, progress, cancelled)
                        }
                    }
                }
            }
            installState.setWorker(installThread)
            installThread.start()
        }

        /**
         * Records and reports a failed install. The legacy path opens its error dialog; the
         * listener-only path leaves the caller's UI in charge and passes the reason to its
         * listener when the install thread finishes.
         */
        private fun reportBootstrapFailure(
            context: Context,
            message: String,
            showDialogs: Boolean,
        ) {
            installState.setFailureReason(bootstrapFailureReason(message))
            if (showDialogs) {
                val caller = installState.currentCaller()
                if (caller != null) {
                    showBootstrapErrorDialog(caller.activity, caller.listener, caller.whenDone, message)
                    return
                }
            }
            Logger.logErrorExtended(LOG_TAG, "Bootstrap Error:\n$message")
            sendBootstrapCrashReportNotification(context, message)
        }

        /**
         * Reduces installer markdown/stack traces to one short line suitable for the overlay: the
         * first heading plus the first non-stack line's message. Returns null for blank input.
         */
        @JvmStatic
        internal fun bootstrapFailureReason(message: String): String? {
            val lines = message.lineSequence()
                .map { it.trim().removePrefix("##").trim().replace("`", "") }
                .filter { it.isNotEmpty() }
                .toList()
            if (lines.isEmpty()) return null
            val title = lines.first()
            val detail = lines.drop(1).firstOrNull {
                !it.startsWith("at ") && !it.startsWith("Caused by:")
            }
            val concise = if (detail == null) {
                title
            } else {
                val cause = detail.substringAfter(": ", detail).ifBlank { detail }
                if (cause == title) title else "$title: $cause"
            }
            return concise.take(240)
        }

        @JvmStatic
        fun showBootstrapErrorDialog(
            activity: Activity,
            listener: BootstrapProgressListener,
            whenDone: Runnable,
            message: String,
        ) {
            Logger.logErrorExtended(LOG_TAG, "Bootstrap Error:\n" + message)

            // Send a notification with the exception so that the user knows why bootstrap setup failed
            sendBootstrapCrashReportNotification(activity, message)

            activity.runOnUiThread {
                try {
                    val dialog = MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.bootstrap_error_title)
                        .setMessage(R.string.bootstrap_error_body)
                        .setNegativeButton(R.string.bootstrap_error_abort) { dialog, which ->
                            dialog.dismiss()
                            activity.finish()
                        }
                        .setPositiveButton(R.string.bootstrap_error_try_again) { dialog, _ ->
                            dialog.dismiss()
                            clearPrefixForRetry(activity, listener, whenDone)
                        }
                        .show()
                    ShellDialogTheming.apply(dialog, shellColors(activity), flatBackground = true)
                } catch (e1: WindowManager.BadTokenException) {
                    // Activity already dismissed - ignore.
                }
            }
        }

        private fun clearPrefixForRetry(
        activity: Activity,
        listener: BootstrapProgressListener,
        whenDone: Runnable,
    ) {
        Thread({
            FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true)
            activity.runOnUiThread {
                if (!activity.isFinishing)
                    setupBootstrapIfNeeded(activity, listener, whenDone)
            }
        }, "termux-installer-retry").start()
    }

    private fun sendBootstrapCrashReportNotification(context: Context, message: String) {
            val title = TermuxConstants.TERMUX_APP_NAME + " Bootstrap Error"

            // Add info of all install Termux plugin apps as well since their target sdk or installation
            // on external/portable sd card can affect Termux app files directory access or exec.
            TermuxCrashUtils.sendCrashReportNotification(
                context, LOG_TAG,
                title, null, "## " + title + "\n\n" + message + "\n\n" +
                    TermuxUtils.getTermuxDebugMarkdownString(context),
                true, false, TermuxUtils.AppInfoMode.TERMUX_AND_PLUGIN_PACKAGES, true,
            )
        }

        // getExternalMediaDirs() is the only API that maps to ~/storage/media-N; kept for legacy links.
        @Suppress("DEPRECATION")
        @JvmStatic
        fun setupStorageSymlinks(context: Context) {
            val storageLogTag = "termux-storage"
            val title = TermuxConstants.TERMUX_APP_NAME + " Setup Storage Error"

            Logger.logInfo(storageLogTag, "Setting up storage symlinks.")

            object : Thread() {
                override fun run() {
                    try {
                        var error: Error?
                        val storageDir = TermuxConstants.TERMUX_STORAGE_HOME_DIR

                        error = FileUtils.clearDirectory("~/storage", storageDir.getAbsolutePath())
                        if (error != null) {
                            Logger.logErrorAndShowToast(context, storageLogTag, error.getMessage())
                            Logger.logErrorExtended(storageLogTag, "Setup Storage Error\n" + error.toString())
                            TermuxCrashUtils.sendCrashReportNotification(
                                context, storageLogTag, title, null,
                                "## " + title + "\n\n" + Error.getErrorMarkdownString(error),
                                true, false, TermuxUtils.AppInfoMode.TERMUX_PACKAGE, true,
                            )
                            return
                        }

                        Logger.logInfo(
                            storageLogTag,
                            "Setting up storage symlinks at ~/storage/shared, ~/storage/downloads, ~/storage/dcim, ~/storage/pictures, ~/storage/music and ~/storage/movies for directories in \"" + Environment.getExternalStorageDirectory().getAbsolutePath() + "\".",
                        )

                        // Get primary storage root "/storage/emulated/0" symlink
                        val sharedDir = Environment.getExternalStorageDirectory()
                        Os.symlink(sharedDir.getAbsolutePath(), File(storageDir, "shared").getAbsolutePath())

                        val documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                        Os.symlink(documentsDir.getAbsolutePath(), File(storageDir, "documents").getAbsolutePath())

                        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        Os.symlink(downloadsDir.getAbsolutePath(), File(storageDir, "downloads").getAbsolutePath())

                        val dcimDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
                        Os.symlink(dcimDir.getAbsolutePath(), File(storageDir, "dcim").getAbsolutePath())

                        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                        Os.symlink(picturesDir.getAbsolutePath(), File(storageDir, "pictures").getAbsolutePath())

                        val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                        Os.symlink(musicDir.getAbsolutePath(), File(storageDir, "music").getAbsolutePath())

                        val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                        Os.symlink(moviesDir.getAbsolutePath(), File(storageDir, "movies").getAbsolutePath())

                        val podcastsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PODCASTS)
                        Os.symlink(podcastsDir.getAbsolutePath(), File(storageDir, "podcasts").getAbsolutePath())

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val audiobooksDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_AUDIOBOOKS)
                            Os.symlink(audiobooksDir.getAbsolutePath(), File(storageDir, "audiobooks").getAbsolutePath())
                        }

                        // Dir 0 should ideally be for primary storage
                        // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/core/java/android/app/ContextImpl.java;l=818
                        // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/core/java/android/os/Environment.java;l=219
                        // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/core/java/android/os/Environment.java;l=181
                        // https://cs.android.com/android/platform/superproject/+/android-12.0.0_r32:frameworks/base/services/core/java/com/android/server/StorageManagerService.java;l=3796
                        // https://cs.android.com/android/platform/superproject/+/android-7.0.0_r36:frameworks/base/services/core/java/com/android/server/MountService.java;l=3053

                        // Create "Android/data/com.termux" symlinks
                        var dirs = context.getExternalFilesDirs(null)
                        if (dirs != null && dirs.size > 0) {
                            for (i in dirs.indices) {
                                val dir = dirs[i] ?: continue
                                val symlinkName = "external-$i"
                                Logger.logInfo(
                                    storageLogTag,
                                    "Setting up storage symlinks at ~/storage/$symlinkName for \"" + dir.getAbsolutePath() + "\".",
                                )
                                Os.symlink(dir.getAbsolutePath(), File(storageDir, symlinkName).getAbsolutePath())
                            }
                        }

                        // Create "Android/media/com.termux" symlinks
                        dirs = context.getExternalMediaDirs()
                        if (dirs != null && dirs.size > 0) {
                            for (i in dirs.indices) {
                                val dir = dirs[i] ?: continue
                                val symlinkName = "media-$i"
                                Logger.logInfo(
                                    storageLogTag,
                                    "Setting up storage symlinks at ~/storage/$symlinkName for \"" + dir.getAbsolutePath() + "\".",
                                )
                                Os.symlink(dir.getAbsolutePath(), File(storageDir, symlinkName).getAbsolutePath())
                            }
                        }

                        Logger.logInfo(storageLogTag, "Storage symlinks created successfully.")
                    } catch (e: Exception) {
                        Logger.logErrorAndShowToast(context, storageLogTag, e.message)
                        Logger.logStackTraceWithMessage(storageLogTag, "Setup Storage Error: Error setting up link", e)
                        TermuxCrashUtils.sendCrashReportNotification(
                            context, storageLogTag, title, null,
                            "## " + title + "\n\n" + Logger.getStackTracesMarkdownString(null, Logger.getStackTracesStringArray(e)),
                            true, false, TermuxUtils.AppInfoMode.TERMUX_PACKAGE, true,
                        )
                    }
                }
            }.start()
        }

        private fun ensureDirectoryExists(directory: File): Error? {
            return FileUtils.createDirectoryFile(directory.getAbsolutePath())
        }

        /**
         * Resolve a zip entry name against the staging directory and reject entries whose canonical
         * path escapes it. This blocks "Zip Slip" entries such as `../../some/file`.
         */
        @JvmStatic
        internal fun getZipEntryTarget(stagingDir: File, entryName: String): File {
            if (entryName.isEmpty())
                throw RuntimeException("Empty zip entry name")
            if (entryName.startsWith("/"))
                throw RuntimeException("Absolute zip entry path: $entryName")

            val stagingPath = stagingDir.canonicalPath
            val target = File(stagingDir, entryName)
            if (!target.canonicalPath.startsWith(stagingPath + File.separator))
                throw RuntimeException("Invalid zip entry path: $entryName")

            return target
        }

        @JvmStatic
        fun loadZipBytes(): ByteArray {
            // Only load the shared library when necessary to save memory usage.
            System.loadLibrary("termux-bootstrap")
            return getZip()
        }

        @JvmStatic
        external fun getZip(): ByteArray
    }

}
