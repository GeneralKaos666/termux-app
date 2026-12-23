package com.termux.app

import android.app.Application
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.termux.shared.settings.properties.SharedProperties
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import com.termux.shared.termux.settings.properties.TermuxSharedProperties
import java.io.File
import java.io.FileNotFoundException
import java.io.RandomAccessFile
import java.lang.reflect.Field
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxOpenReceiverTest {

    private var originalProperties: Any? = null
    private val temporaryPropertyFiles = mutableListOf<File>()

    private val propertiesField: Field
        get() = TermuxAppSharedProperties::class.java.getDeclaredField("properties").apply {
            isAccessible = true
        }

    @Before
    fun setUp() {
        originalProperties = propertiesField.get(null)
        propertiesField.set(null, null)
    }

    @After
    fun tearDown() {
        propertiesField.set(null, originalProperties)
        temporaryPropertyFiles.forEach { it.delete() }
        temporaryPropertyFiles.clear()
    }

    private fun installAllowExternalApps(allow: Boolean) {
        val context = RuntimeEnvironment.getApplication()
        val propertyFile = File.createTempFile("termux-properties-test", ".properties")
        temporaryPropertyFiles += propertyFile
        propertyFile.writeText("${TermuxConstants.PROP_ALLOW_EXTERNAL_APPS}=$allow\n")
        val shared = SharedProperties(
            context,
            propertyFile,
            TermuxPropertyConstants.TERMUX_APP_PROPERTIES_LIST,
            TermuxSharedProperties.SharedPropertiesParserClient(),
        )
        shared.loadPropertiesFromDisk()
        val properties = TermuxAppSharedProperties.init(context)
        val sharedPropertiesField = TermuxSharedProperties::class.java.getDeclaredField("mSharedProperties")
        sharedPropertiesField.isAccessible = true
        sharedPropertiesField.set(properties, shared)
    }

    private fun newProvider(): TermuxOpenReceiver.ContentProvider =
        Robolectric.setupContentProvider(
            TermuxOpenReceiver.ContentProvider::class.java,
            "com.termux.test.files",
        )

    @Test
    fun prefixSiblingPathIsRejected() {
        // "/data/data/com.termux/files-x" shares the prefix of the allowed "/data/data/com.termux/files"
        // directory but is not inside it, so the provider must refuse it.
        val provider = newProvider()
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
        val provider = newProvider()
        val uri = Uri.parse("content://com.termux.files")

        provider.query(uri, null, null, null, null).use { cursor ->
            assertEquals(0, cursor.count)
        }
    }

    @Test
    fun queryRejectsAllowedFileWhenExternalAppsDisallowed() {
        installAllowExternalApps(false)
        val file = File.createTempFile(
            "termux-open-receiver-policy",
            ".txt",
            Environment.getExternalStorageDirectory(),
        )
        try {
            val provider = newProvider()
            val uri = Uri.fromFile(file)

            provider.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null).use { cursor ->
                assertEquals("query must enforce allow-external-apps", 0, cursor.count)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun invalidActionFallsBackToView() {
        val app: Application = RuntimeEnvironment.getApplication()
        val receiver = TermuxOpenReceiver()
        val intent = Intent("com.termux.action.NOT_VIEW", Uri.parse("https://example.com/file"))

        receiver.onReceive(app, intent)

        val started = shadowOf(app).nextStartedActivity
        assertNotNull("an invalid action must still launch a viewer", started)
        assertEquals(Intent.ACTION_VIEW, started.action)
    }

    @Test
    fun largeFileSizeIsNotTruncated() {
        installAllowExternalApps(true)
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

            val provider = newProvider()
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
        val provider = newProvider()
        val uri = Uri.parse("content://com.termux.files")

        try {
            provider.openFile(uri, "r")
            fail("expected FileNotFoundException for a path-less uri")
        } catch (expected: FileNotFoundException) {
            // Contract allows this.
        }
    }
}
