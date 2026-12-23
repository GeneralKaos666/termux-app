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
import androidx.annotation.VisibleForTesting
import com.termux.R
import com.termux.shared.termux.TermuxConstants
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.file.Files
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

    private var rootOverride: File? = null

    /** Overrides the provider root in JVM tests; production always uses [BASE_DIR]. */
    @VisibleForTesting
    fun setRootForTest(root: File?) {
        rootOverride = root
    }

    override fun queryRoots(projection: Array<String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val applicationName = context!!.getString(R.string.application_name)
        val root = canonicalRoot()

        val row = result.newRow()
        row.add(Root.COLUMN_ROOT_ID, getDocIdForFile(root))
        row.add(Root.COLUMN_DOCUMENT_ID, getDocIdForFile(root))
        row.add(Root.COLUMN_SUMMARY, null)
        row.add(
            Root.COLUMN_FLAGS,
            Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_SEARCH or Root.FLAG_SUPPORTS_IS_CHILD,
        )
        row.add(Root.COLUMN_TITLE, applicationName)
        row.add(Root.COLUMN_MIME_TYPES, ALL_MIME_TYPES)
        row.add(Root.COLUMN_AVAILABLE_BYTES, root.getFreeSpace())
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
        val rootPath = canonicalRoot().path
        val children = parent.listFiles()
        if (children != null) {
            for (file in children) {
                if (isSymbolicLink(file)) continue
                if (isInsideRoot(rootPath, file)) includeFile(result, null, file)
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
        val parent = getFileForDocId(parentDocumentId)
        if (!parent.isDirectory) {
            throw FileNotFoundException("Parent document is not a directory: $parentDocumentId")
        }
        val newFile = newChildFile(parent, displayName)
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
        return getDocIdForFile(newFile)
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

        // The search root is resolved through the provider root, and the walk is bounded by its
        // canonical path, so a symlink that escapes it (e.g. a link from $HOME to the SD card) is
        // never followed. In production the root is always $HOME.
        val searchRootPath = parent.path

        // This example implementation searches file names for the query and doesn't rank search
        // results, so we can stop as soon as we find a sufficient number of matches.  Other
        // implementations might rank results and use other data about files, rather than the file
        // name, to produce a match.
        val pending = LinkedList<File>()
        pending.add(parent)

        val maxSearchResults = 50
        while (pending.isNotEmpty() && result.getCount() < maxSearchResults) {
            val file = pending.removeFirst()
            // Symlinks are skipped consistently: canonical document ids would otherwise collapse a
            // link and its target into duplicate rows, and a dangling link has no valid target.
            if (isSymbolicLink(file)) continue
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

    private fun canonicalRoot(): File {
        val root = rootOverride ?: BASE_DIR
        return try {
            root.canonicalFile
        } catch (e: IOException) {
            root.absoluteFile
        }
    }

    private fun isInsideRoot(rootCanonicalPath: String, candidateCanonicalPath: String): Boolean {
        val prefix = if (rootCanonicalPath.endsWith(File.separator)) {
            rootCanonicalPath
        } else {
            rootCanonicalPath + File.separator
        }
        return candidateCanonicalPath == rootCanonicalPath ||
            candidateCanonicalPath.startsWith(prefix)
    }

    /** True for a symbolic link itself, including one whose target does not exist. */
    private fun isSymbolicLink(file: File): Boolean =
        try {
            Files.isSymbolicLink(file.toPath())
        } catch (e: Exception) {
            false
        }

    /**
     * True when [candidate] is [rootCanonicalPath] itself or a path under it. The separator keeps a
     * sibling whose name merely starts with the root's path (`.../home2` vs `.../home`) out, and an
     * unreadable path is skipped instead of trusted.
     */
    private fun isInsideRoot(rootCanonicalPath: String, candidate: File): Boolean =
        try {
            isInsideRoot(rootCanonicalPath, candidate.canonicalPath)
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

    @Throws(FileNotFoundException::class)
    private fun newChildFile(parent: File, displayName: String): File {
        if (!isValidDisplayName(displayName)) {
            throw FileNotFoundException("Invalid display name: $displayName")
        }
        val rootPath = canonicalRoot().path
        val canonicalParent = try {
            parent.canonicalFile
        } catch (e: IOException) {
            throw FileNotFoundException("Failed to resolve document directory ${parent.path}")
        }
        if (!isInsideRoot(rootPath, canonicalParent.path)) {
            throw FileNotFoundException("Parent directory is outside the provider root: ${parent.path}")
        }

        var newFile = File(canonicalParent, displayName)
        var noConflictId = 2
        while (newFile.exists()) {
            newFile = File(canonicalParent, "$displayName (${noConflictId++})")
        }
        val canonicalNewFile = try {
            newFile.canonicalFile
        } catch (e: IOException) {
            throw FileNotFoundException("Failed to resolve new document path $displayName")
        }
        if (!isInsideRoot(rootPath, canonicalNewFile.path)) {
            throw FileNotFoundException("Refusing to create a document outside the provider root: $displayName")
        }
        return canonicalNewFile
    }

    /**
     * Get the document id given a file. This document id must be consistent across time as other
     * applications may save the ID and use it to reference documents later.
     *
     * The reverse of [getFileForDocId].
     */
    @Throws(FileNotFoundException::class)
    private fun getDocIdForFile(file: File): String {
        val canonical = try {
            file.canonicalFile
        } catch (e: IOException) {
            throw FileNotFoundException("Failed to resolve document path ${file.path}")
        }
        if (!isInsideRoot(canonicalRoot().path, canonical.path)) {
            throw FileNotFoundException("Document path is outside the provider root: ${file.path}")
        }
        return canonical.path
    }

    /**
     * Get the file given a document id (the reverse of [getDocIdForFile]).
     */
    @Throws(FileNotFoundException::class)
    private fun getFileForDocId(docId: String): File {
        val raw = File(docId)
        if (!raw.isAbsolute) {
            throw FileNotFoundException("Document id is not absolute: $docId")
        }
        val file = try {
            raw.canonicalFile
        } catch (e: IOException) {
            throw FileNotFoundException("Failed to resolve document id $docId")
        }
        if (!isInsideRoot(canonicalRoot().path, file.path)) {
            throw FileNotFoundException("Document id is outside the provider root: $docId")
        }
        if (!file.exists()) throw FileNotFoundException("$docId not found")
        return file
    }

    private fun canonicalDocIdOrNull(docId: String): String? {
        val file = File(docId)
        if (!file.isAbsolute) return null
        val canonical = try {
            file.canonicalPath
        } catch (e: IOException) {
            return null
        }
        return if (file.path == canonical) canonical else null
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        // Both IDs must be canonical paths inside the provider root. A plain prefix check would
        // accept a sibling (".../home2/notes" inside ".../home") or a path containing `..`.
        val parent = canonicalDocIdOrNull(parentDocumentId) ?: return false
        val document = canonicalDocIdOrNull(documentId) ?: return false
        val rootPath = canonicalRoot().path
        if (!isInsideRoot(rootPath, parent) || !isInsideRoot(rootPath, document)) return false
        val parentPrefix = if (parent.endsWith(File.separator)) parent else parent + File.separator
        return document == parent || document.startsWith(parentPrefix)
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
        val f: File
        val doc: String
        if (docId == null) {
            val supplied = requireNotNull(file) { "file is required when docId is null" }
            // Listing rows are validated by canonical containment only; no existence round-trip.
            doc = getDocIdForFile(supplied)
            f = File(doc)
        } else {
            f = getFileForDocId(docId)
            doc = getDocIdForFile(f)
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
