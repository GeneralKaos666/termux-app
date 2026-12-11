package com.termux.app

import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileNotFoundException
import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxOpenReceiverTest {

    @Test
    fun prefixSiblingPathIsRejected() {
        // "/data/data/com.termux/files-x" shares the prefix of the allowed "/data/data/com.termux/files"
        // directory but is not inside it, so the provider must refuse it.
        val provider = TermuxOpenReceiver.ContentProvider()
        val uri = Uri.Builder()
            .scheme("content")
            .authority("com.termux.files")
            .path("/data/data/com.termux/files-x/secret")
            .build()

        try {
            provider.openFile(uri, "r")
            fail("expected IllegalArgumentException for a prefix sibling path")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("Invalid path"))
        }
    }

    @Test
    fun nullUriPathReturnsEmptyResultInsteadOfCrashing() {
        val provider = TermuxOpenReceiver.ContentProvider()
        val uri = Uri.parse("content://com.termux.files")

        provider.query(uri, null, null, null, null).use { cursor ->
            assertEquals(0, cursor.count)
        }
    }

    @Test
    fun largeFileSizeIsNotTruncated() {
        // The provider only reports files under Termux's files dir or primary shared storage.
        // Robolectric points the latter at a writable temp dir, so the JVM tmpdir (which is
        // outside the allowed roots on CI) cannot be used here.
        val file = File.createTempFile(
            "termux-open-receiver-large",
            ".bin",
            Environment.getExternalStorageDirectory(),
        )
        try {
            RandomAccessFile(file, "rw").use { it.setLength(3L * 1024 * 1024 * 1024) }

            val provider = TermuxOpenReceiver.ContentProvider()
            val uri = Uri.fromFile(file)

            provider.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null).use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                // Field type proves the column is a Long, not an Int: an Int would overflow.
                assertEquals(Cursor.FIELD_TYPE_INTEGER, cursor.getType(0))
                assertEquals(file.length(), cursor.getLong(0))
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun nullUriPathOpenFileThrowsFileNotFound() {
        val provider = TermuxOpenReceiver.ContentProvider()
        val uri = Uri.parse("content://com.termux.files")

        try {
            provider.openFile(uri, "r")
            fail("expected FileNotFoundException for a path-less uri")
        } catch (expected: FileNotFoundException) {
            // Contract allows this.
        }
    }
}
