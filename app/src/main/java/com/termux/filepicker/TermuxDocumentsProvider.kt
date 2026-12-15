package com.termux.filepicker

import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Point
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import com.termux.R
import com.termux.shared.termux.TermuxConstants
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Collections
import java.util.LinkedList
import java.util.Locale

/**
 * A document provider for the Storage Access Framework which exposes the files in the
 * $HOME/ directory to other apps.
 *
 *
 * Note that this replaces providing an activity matching the ACTION_GET_CONTENT intent:
 *
 *
 * "A document provider and ACTION_GET_CONTENT should be considered mutually exclusive. If you
 * support both of them simultaneously, your app will appear twice in the system picker UI,
 * offering two different ways of accessing your stored data. This would be confusing for users."
 * - http://developer.android.com/guide/topics/providers/document-provider.html#43
 */
class TermuxDocumentsProvider : DocumentsProvider() {

    override fun queryRoots(projection: Array<String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val applicationName = context!!.getString(R.string.application_name)

        val row = result.newRow()
        row.add(Root.COLUMN_ROOT_ID, getDocIdForFile(BASE_DIR))
        row.add(Root.COLUMN_DOCUMENT_ID, getDocIdForFile(BASE_DIR))
        row.add(Root.COLUMN_SUMMARY, null)
        row.add(
            Root.COLUMN_FLAGS,
            Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_SEARCH or Root.FLAG_SUPPORTS_IS_CHILD,
        )
        row.add(Root.COLUMN_TITLE, applicationName)
        row.add(Root.COLUMN_MIME_TYPES, ALL_MIME_TYPES)
        row.add(Root.COLUMN_AVAILABLE_BYTES, BASE_DIR.getFreeSpace())
        row.add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
        return result
    }

    @Throws(FileNotFoundException::class)
    override fun queryDocument(documentId: String, projection: Array<String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        includeFile(result, documentId, null)
        return result
    }

    @Throws(FileNotFoundException::class)
    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val parent = getFileForDocId(parentDocumentId)
        val children = parent.listFiles()
        if (children != null) {
            for (file in children) {
                includeFile(result, null, file)
            }
        }
        return result
    }

    @Throws(FileNotFoundException::class)
    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        val file = getFileForDocId(documentId)
        val accessMode = ParcelFileDescriptor.parseMode(mode)
        return ParcelFileDescriptor.open(file, accessMode)
    }

    @Throws(FileNotFoundException::class)
    override fun openDocumentThumbnail(
        documentId: String,
        sizeHint: Point,
        signal: CancellationSignal?,
    ): AssetFileDescriptor {
        val file = getFileForDocId(documentId)
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, file.length())
    }

    override fun onCreate(): Boolean {
        return true
    }

    @Throws(FileNotFoundException::class)
    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        if (!isValidDisplayName(displayName)) {
            throw FileNotFoundException("Invalid display name: $displayName")
        }

        val parent = File(parentDocumentId)
        val parentCanonicalPath = try {
            parent.canonicalPath
        } catch (e: IOException) {
            throw FileNotFoundException("Failed to resolve document directory $parentDocumentId")
        }

        var newFile = File(parent, displayName)
        var noConflictId = 2
        while (newFile.exists()) {
            newFile = File(parent, "$displayName (${noConflictId++})")
        }
        if (!isInsideRoot(parentCanonicalPath, newFile)) {
            throw FileNotFoundException("Refusing to create a document outside $parentDocumentId")
        }
        try {
            val succeeded: Boolean
            if (Document.MIME_TYPE_DIR == mimeType) {
                succeeded = newFile.mkdir()
            } else {
                succeeded = newFile.createNewFile()
            }
            if (!succeeded) {
                throw FileNotFoundException("Failed to create document with id " + newFile.getPath())
            }
        } catch (e: IOException) {
            throw FileNotFoundException("Failed to create document with id " + newFile.getPath())
        }
        return newFile.getPath()
    }

    @Throws(FileNotFoundException::class)
    override fun deleteDocument(documentId: String) {
        val file = getFileForDocId(documentId)
        if (!file.delete()) {
            throw FileNotFoundException("Failed to delete document with id $documentId")
        }
    }

    @Throws(FileNotFoundException::class)
    override fun getDocumentType(documentId: String): String {
        val file = getFileForDocId(documentId)
        return getMimeType(file)
    }

    @Throws(FileNotFoundException::class)
    override fun querySearchDocuments(rootId: String, query: String, projection: Array<String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val parent = getFileForDocId(rootId)
        val normalizedQuery = query.lowercase(Locale.ROOT)

        // The search root's canonical path bounds the walk, so a symlink that escapes it (e.g. a
        // link from $HOME to the SD card) is never followed. In production the root is always
        // $HOME; using the passed root instead of a hardcoded constant keeps the walk portable.
        var searchRootPath = parent.getAbsolutePath()
        try {
            searchRootPath = parent.getCanonicalPath()
        } catch (ignored: IOException) {
            // Fall back to the absolute path when the canonical path cannot be resolved.
        }

        // This example implementation searches file names for the query and doesn't rank search
        // results, so we can stop as soon as we find a sufficient number of matches.  Other
        // implementations might rank results and use other data about files, rather than the file
        // name, to produce a match.
        val pending = LinkedList<File>()
        pending.add(parent)

        val maxSearchResults = 50
        while (pending.isNotEmpty() && result.getCount() < maxSearchResults) {
            val file = pending.removeFirst()
            // Avoid directories outside the search root linked with symlinks (to avoid e.g. search
            // through the whole SD card). The comparison is by canonical path and includes the
            // separator, so a sibling that only shares the root's prefix is not inside it.
            if (isInsideRoot(searchRootPath, file)) {
                if (file.isDirectory()) {
                    val children = file.listFiles()
                    if (children != null) Collections.addAll(pending, *children)
                } else {
                    if (file.getName().lowercase(Locale.ROOT).contains(normalizedQuery)) {
                        includeFile(result, null, file)
                    }
                }
            }
        }

        return result
    }

    /**
     * True when [candidate] is [rootCanonicalPath] itself or a path under it. The separator keeps a
     * sibling whose name merely starts with the root's path (`.../home2` vs `.../home`) out, and an
     * unreadable path is skipped instead of trusted.
     */
    private fun isInsideRoot(rootCanonicalPath: String, candidate: File): Boolean =
        try {
            val canonical = candidate.canonicalPath
            canonical == rootCanonicalPath || canonical.startsWith(rootCanonicalPath + File.separator)
        } catch (e: IOException) {
            false
        }

    /**
     * A display name must name one file directly in the parent directory. Separators, `.`, `..` and
     * control characters are refused rather than rewritten.
     */
    private fun isValidDisplayName(displayName: String): Boolean =
        displayName.isNotEmpty() && displayName != "." && displayName != ".." &&
            !displayName.contains('/') && !displayName.contains('\\') &&
            displayName.none { it.code < 0x20 }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        // A plain prefix check would accept a sibling whose name only starts with the parent's path
        // (".../home2/notes" inside ".../home"), so the separator has to be part of the test.
        return documentId == parentDocumentId || documentId.startsWith("$parentDocumentId/")
    }

    /**
     * Add a representation of a file to a cursor.
     *
     * @param result the cursor to modify
     * @param docId  the document ID representing the desired file (may be null if given file)
     * @param file   the File object representing the desired file (may be null if given docID)
     */
    @Throws(FileNotFoundException::class)
    private fun includeFile(result: MatrixCursor, docId: String?, file: File?) {
        val doc: String
        val f: File
        if (docId == null) {
            f = requireNotNull(file) { "file is required when docId is null" }
            doc = getDocIdForFile(f)
        } else {
            doc = docId
            f = getFileForDocId(doc)
        }

        var flags = 0
        if (f.isDirectory()) {
            if (f.canWrite()) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        } else if (f.canWrite()) {
            flags = flags or Document.FLAG_SUPPORTS_WRITE
        }
        if (f.parentFile?.canWrite() == true) flags = flags or Document.FLAG_SUPPORTS_DELETE

        val displayName = f.getName()
        val mimeType = getMimeType(f)
        if (mimeType.startsWith("image/")) flags = flags or Document.FLAG_SUPPORTS_THUMBNAIL

        val row = result.newRow()
        row.add(Document.COLUMN_DOCUMENT_ID, doc)
        row.add(Document.COLUMN_DISPLAY_NAME, displayName)
        row.add(Document.COLUMN_SIZE, f.length())
        row.add(Document.COLUMN_MIME_TYPE, mimeType)
        row.add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
        row.add(Document.COLUMN_FLAGS, flags)
        row.add(Document.COLUMN_ICON, R.mipmap.ic_launcher)
    }

    private companion object {

        private const val ALL_MIME_TYPES = "*/*"

        private val BASE_DIR: File = TermuxConstants.TERMUX_HOME_DIR

        // The default columns to return information about a root if no specific
        // columns are requested in a query.
        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_MIME_TYPES,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_AVAILABLE_BYTES,
        )

        // The default columns to return information about a document if no specific
        // columns are requested in a query.
        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE,
        )

        /**
         * Get the document id given a file. This document id must be consistent across time as other
         * applications may save the ID and use it to reference documents later.
         *
         *
         * The reverse of @{link #getFileForDocId}.
         */
        private fun getDocIdForFile(file: File): String {
            return file.getAbsolutePath()
        }

        /**
         * Get the file given a document id (the reverse of [.getDocIdForFile]).
         */
        @Throws(FileNotFoundException::class)
        private fun getFileForDocId(docId: String): File {
            val f = File(docId)
            if (!f.exists()) throw FileNotFoundException(f.getAbsolutePath() + " not found")
            return f
        }

        private fun getMimeType(file: File): String {
            if (file.isDirectory()) {
                return Document.MIME_TYPE_DIR
            } else {
                val name = file.getName()
                val lastDot = name.lastIndexOf('.')
                if (lastDot >= 0) {
                    val extension = name.substring(lastDot + 1).lowercase()
                    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                    if (mime != null) return mime
                }
                return "application/octet-stream"
            }
        }
    }

}
