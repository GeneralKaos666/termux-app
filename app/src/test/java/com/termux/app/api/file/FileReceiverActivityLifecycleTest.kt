package com.termux.app.api.file

import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.widget.TextView
import com.termux.shared.R
import com.termux.shared.theme.TermuxThemeProvider
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowDialog
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FileReceiverActivityLifecycleTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Before
    fun setUp() {
        TermuxThemeProvider.setColors(null)
    }

    @After
    fun tearDown() {
        TermuxThemeProvider.setColors(null)
        ShadowDialog.reset()
    }

    @Test
    fun `copy completion while stopped does not start service or crash`() {
        val controller = Robolectric.buildActivity(FileReceiverActivity::class.java).create()
        val activity = controller.get()
        activity.ioDispatcher = Dispatchers.Unconfined
        activity.receiveDirectory = temp.newFolder("downloads")
        var startAttempts = 0
        activity.serviceStarter = {
            startAttempts++
            throw IllegalStateException("foreground service start not allowed")
        }

        var delivered: File? = null
        var callbackRuns = 0
        activity.saveStreamWithNameAsync(
            ByteArrayInputStream("received".toByteArray()),
            "note.txt",
        ) { file ->
            callbackRuns++
            delivered = file
            activity.startServiceCompat(Intent("com.termux.action.TEST"))
        }

        // The copy finished while only CREATED, so delivery must wait instead of starting a
        // service from the background.
        assertEquals("delivery must not run before RESUMED", 0, callbackRuns)
        assertEquals("no service may start before RESUMED", 0, startAttempts)

        controller.start().resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, callbackRuns)
        assertNotNull(delivered)
        assertEquals("received", delivered!!.readText())
        assertEquals("the refused foreground start must not escape", 1, startAttempts)
    }

    @Test
    fun `file uri special file is rejected`() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("file:///dev/zero"))
        val controller = Robolectric.buildActivity(FileReceiverActivity::class.java, intent).create()
        val activity = controller.get()
        activity.ioDispatcher = Dispatchers.Unconfined

        controller.start().resume()
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowDialog.getLatestDialog()
        val message = dialog?.findViewById<TextView>(R.id.dialog_message)?.text?.toString()
        assertNotNull("a non-shared special file must show an error dialog", message)
        assertTrue(
            "the error must explain the file is not a regular shared file: $message",
            message!!.contains("regular file", ignoreCase = true),
        )
    }

    @Test
    fun `oversized stream fails without writing partial file`() {
        val activity = Robolectric.buildActivity(FileReceiverActivity::class.java).setup().get()
        val receiveDir = temp.newFolder("downloads")
        activity.ioDispatcher = Dispatchers.Unconfined
        activity.receiveDirectory = receiveDir
        activity.maxReceivedBytes = 4

        var callbackRuns = 0
        var result: File? = File("/unset")
        activity.saveStreamWithNameAsync(
            ByteArrayInputStream("too large".toByteArray()),
            "big.bin",
        ) {
            callbackRuns++
            result = it
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, callbackRuns)
        assertNull(result)
        assertTrue(
            "no received or partial file may remain: ${receiveDir.listFiles()?.toList()}",
            receiveDir.listFiles().orEmpty().isEmpty(),
        )
    }

    @Test
    fun `content uri resolution runs off main thread`() {
        val activity = Robolectric.buildActivity(FileReceiverActivity::class.java).setup().get()
        val mainThread = Looper.getMainLooper().thread
        val openedOn = AtomicReference<Thread>()
        val opened = CountDownLatch(1)
        activity.contentOpener = { _: Uri, _: String? ->
            openedOn.set(Thread.currentThread())
            opened.countDown()
            FileReceiverActivity.SharedContent(
                ByteArrayInputStream("shared".toByteArray()),
                "shared.txt",
            )
        }

        activity.handleContentUri(Uri.parse("content://com.termux.test/shared"), null)

        assertTrue("content resolution did not run", opened.await(5, TimeUnit.SECONDS))
        assertNotSame("content uri must be resolved off the main thread", mainThread, openedOn.get())
        shadowOf(Looper.getMainLooper()).idle()
    }
}
