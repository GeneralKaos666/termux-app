package com.termux.app

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.termux.shared.data.DataUtils
import com.termux.shared.data.IntentUtils
import com.termux.shared.logger.Logger
import com.termux.shared.net.uri.UriScheme
import com.termux.shared.net.uri.UriUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.plugins.TermuxPluginUtils
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class TermuxOpenReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val data = intent.data
        if (data == null) {
            Logger.logError(LOG_TAG, "Called without intent data")
            return
        }

        Logger.logVerbose(LOG_TAG, "Intent Received:\n" + IntentUtils.getIntentString(intent))
        Logger.logVerbose(
            LOG_TAG,
            "uri: \"$data\", path: \"${data.path}\", fragment: \"${data.fragment}\"",
        )

        val contentTypeExtra = intent.getStringExtra("content-type")
        val useChooser = intent.getBooleanExtra("chooser", false)
        var intentAction = if (intent.action == null) Intent.ACTION_VIEW else intent.action
        when (intentAction) {
            Intent.ACTION_SEND,
            Intent.ACTION_VIEW ->
                // Ok.
                Unit
            else -> {
                Logger.logError(LOG_TAG, "Invalid action '$intentAction', using 'view'")
                intentAction = Intent.ACTION_VIEW
            }
        }

        val scheme = data.scheme
        if (scheme != null && UriScheme.SCHEME_FILE != scheme) {
            val urlIntent = Intent(intentAction, data)
            if (intentAction == Intent.ACTION_SEND) {
                urlIntent.putExtra(Intent.EXTRA_TEXT, data.toString())
                urlIntent.setData(null)
            } else if (contentTypeExtra != null) {
                urlIntent.setDataAndType(data, contentTypeExtra)
            }
            urlIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(urlIntent)
            } catch (e: ActivityNotFoundException) {
                Logger.logError(LOG_TAG, "No app handles the url $data")
            }
            return
        }

        // Get full path including fragment (anything after last "#")
        val filePath = UriUtils.getUriFilePathWithFragment(data)
        if (DataUtils.isNullOrEmpty(filePath)) {
            Logger.logError(LOG_TAG, "filePath is null or empty")
            return
        }

        val fileToShare = File(filePath!!)
        if (!(fileToShare.isFile && fileToShare.canRead())) {
            Logger.logError(LOG_TAG, "Not a readable file: '" + fileToShare.getAbsolutePath() + "'")
            return
        }

        var sendIntent = Intent()
        sendIntent.setAction(intentAction)
        sendIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val contentTypeToUse: String
        if (contentTypeExtra == null) {
            val fileName = fileToShare.getName()
            val lastDotIndex = fileName.lastIndexOf('.')
            val fileExtension = fileName.substring(lastDotIndex + 1)
            val mimeTypes = MimeTypeMap.getSingleton()
            // Lower casing makes it work with e.g. "JPG":
            contentTypeToUse = mimeTypes.getMimeTypeFromExtension(fileExtension.lowercase()) ?: "application/octet-stream"
        } else {
            contentTypeToUse = contentTypeExtra
        }

        // Do not create Uri with Uri.parse() and use Uri.Builder().path(), check UriUtils.getUriFilePath().
        val uriToShare = UriUtils.getContentUri(TermuxConstants.TERMUX_FILE_SHARE_URI_AUTHORITY, fileToShare.getAbsolutePath())

        if (Intent.ACTION_SEND == intentAction) {
            sendIntent.putExtra(Intent.EXTRA_STREAM, uriToShare)
            sendIntent.setType(contentTypeToUse)
        } else {
            sendIntent.setDataAndType(uriToShare, contentTypeToUse)
        }

        if (useChooser) {
            sendIntent = Intent.createChooser(sendIntent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(sendIntent)
        } catch (e: ActivityNotFoundException) {
            Logger.logError(LOG_TAG, "No app handles the url $data")
        }
    }

    class ContentProvider : android.content.ContentProvider() {

        private companion object {
            private const val LOG_TAG = "TermuxContentProvider"
        }

        override fun onCreate(): Boolean {
            return true
        }

        override fun query(
            uri: Uri,
            projection: Array<String>?,
            selection: String?,
            selectionArgs: Array<String>?,
            sortOrder: String?,
        ): Cursor {
            val columns = projection ?: arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns._ID,
            )

            val cursor = MatrixCursor(columns)
            val uriPath = uri.path?.takeIf { it.isNotEmpty() } ?: return cursor
            val path = runCatching { File(uriPath).canonicalPath }.getOrNull() ?: return cursor
            if (!isAllowedPath(path)) return cursor

            // Metadata queries must be gated by the same allow-external-apps policy as openFile().
            val policyError = TermuxPluginUtils.checkIfAllowExternalAppsPolicyIsViolated(getContext(), LOG_TAG)
            if (policyError != null) {
                Logger.logWarn(LOG_TAG, policyError)
                return cursor
            }

            val file = File(path)

            val row = arrayOfNulls<Any>(columns.size)
            for (i in columns.indices) {
                val column = columns[i]
                row[i] = when (column) {
                    MediaStore.MediaColumns.DISPLAY_NAME -> file.getName()
                    MediaStore.MediaColumns.SIZE -> file.length()
                    MediaStore.MediaColumns._ID -> 1
                    else -> null
                }
            }

            cursor.addRow(row)
            return cursor
        }

        override fun getType(uri: Uri): String? {
            val pathComponent = uri.lastPathSegment
            if (pathComponent == null || pathComponent.isEmpty()) return null

            val extIndex = pathComponent.lastIndexOf('.') + 1
            if (extIndex > 0) {
                val mimeMap = MimeTypeMap.getSingleton()
                val ext = pathComponent.substring(extIndex).lowercase()
                return mimeMap.getMimeTypeFromExtension(ext)
            }
            return null
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            return null
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
            return 0
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<String>?,
        ): Int {
            return 0
        }

        @Throws(FileNotFoundException::class)
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            var openMode = mode
            val uriPath = uri.path?.takeIf { it.isNotEmpty() }
                ?: throw FileNotFoundException("Uri has no path: $uri")
            try {
                // Resolve to a canonical path first: it is the value that is validated below and
                // the one that gets opened.
                val path = File(uriPath).canonicalPath
                val callingPackageName = callingPackage
                Logger.logDebug(
                    LOG_TAG,
                    "Open file request received from $callingPackageName for \"$path\" with mode \"$openMode\"",
                )
                // See https://support.google.com/faqs/answer/7496913:
                if (!isAllowedPath(path)) {
                    throw IllegalArgumentException("Invalid path: $path")
                }

                // If TermuxConstants.PROP_ALLOW_EXTERNAL_APPS property to not set to "true", then throw exception
                val errmsg = TermuxPluginUtils.checkIfAllowExternalAppsPolicyIsViolated(getContext(), LOG_TAG)
                if (errmsg != null) {
                    throw IllegalArgumentException(errmsg)
                }

                // **DO NOT** allow these files to be modified by ContentProvider exposed to external
                // apps, since they may silently modify the values for security properties like
                // TermuxConstants.PROP_ALLOW_EXTERNAL_APPS set by users without their explicit consent.
                if (TermuxConstants.TERMUX_PROPERTIES_FILE_PATHS_LIST.contains(path) ||
                    TermuxConstants.TERMUX_FLOAT_PROPERTIES_FILE_PATHS_LIST.contains(path)
                ) {
                    openMode = "r"
                }

                // A caller that is not this app may never write through the provider, whatever mode
                // it asked for: RUN_COMMAND holders would otherwise edit any readable file.
                if (callingPackageName != getContext()?.packageName) {
                    openMode = "r"
                }

                return ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.parseMode(openMode))
            } catch (e: IOException) {
                throw IllegalArgumentException(e)
            }
        }

        /** True when [path] is inside Termux's files directory or primary shared storage. */
        private fun isAllowedPath(path: String): Boolean {
            val termuxFilesPath = runCatching {
                File(TermuxConstants.TERMUX_FILES_DIR_PATH).canonicalPath
            }.getOrNull() ?: return false
            val storagePath = runCatching {
                Environment.getExternalStorageDirectory().canonicalPath
            }.getOrNull() ?: return false
            val inTermuxFiles = path == termuxFilesPath ||
                path.startsWith(termuxFilesPath + File.separator)
            val inStorage = path == storagePath ||
                path.startsWith(storagePath + File.separator)
            return inTermuxFiles || inStorage
        }
    }

    companion object {
        private const val LOG_TAG = "TermuxOpenReceiver"
    }

}
