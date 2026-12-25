package com.termux.shared.activities

import android.content.Intent
import android.content.res.Configuration
import android.os.Looper
import androidx.recyclerview.widget.RecyclerView
import com.termux.shared.file.FileUtils
import com.termux.shared.file.filesystem.FileType
import com.termux.shared.models.ReportInfo
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import java.io.File
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ReportActivityRotationTest {

    private val reportPathExtra =
        "com.termux.shared.activities.ReportActivity.EXTRA_REPORT_INFO_OBJECT_FILE_PATH"
    private var originalFileTypeResolver: Any? = null

    @Before
    fun installFileTypeResolver() {
        File(RuntimeEnvironment.getApplication().cacheDir, "report_activity").deleteRecursively()
        val resolverType = Class.forName("com.termux.shared.file.FileUtils\$FileTypeResolver")
        val resolver = Proxy.newProxyInstance(
            resolverType.classLoader,
            arrayOf(resolverType),
        ) { _, method, args ->
            if (method.name != "getFileType") throw UnsupportedOperationException(method.name)
            val path = args[0] as String?
            if (path.isNullOrEmpty()) {
                FileType.NO_EXIST
            } else {
                val file = File(path)
                when {
                    file.isDirectory -> FileType.DIRECTORY
                    file.isFile -> FileType.REGULAR
                    else -> FileType.NO_EXIST
                }
            }
        }
        val resolverField = FileUtils::class.java.getDeclaredField("fileTypeResolver")
        resolverField.isAccessible = true
        originalFileTypeResolver = resolverField.get(null)
        resolverField.set(null, resolver)
    }

    @After
    fun clearFileTypeResolver() {
        val resolverField = FileUtils::class.java.getDeclaredField("fileTypeResolver")
        resolverField.isAccessible = true
        resolverField.set(null, originalFileTypeResolver)
        originalFileTypeResolver = null
    }

    private fun fileBackedReport(): Pair<Intent, File> {
        val context = RuntimeEnvironment.getApplication()
        val info = ReportInfo("action", "sender", "Large Report").apply {
            setReportString("report-body-rotation-marker " + "x".repeat(200_000))
        }
        val result = ReportActivity.newInstance(context, info)
        val path = result.contentIntent.getStringExtra(reportPathExtra)!!
        return result.contentIntent to File(path)
    }

    @Test
    fun `rotation keeps file backed report and finishing removes it`() {
        val (intent, reportFile) = fileBackedReport()
        assertTrue("large report must be serialized to file", reportFile.exists())

        val controller = Robolectric.buildActivity(ReportActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(controller.get().isFinishing)
        assertTrue(reportFile.exists())

        // A recreated activity must restore the path from saved state, not depend on intent extras.
        controller.get().intent.removeExtra(reportPathExtra)
        val rotated = Configuration(controller.get().resources.configuration).apply {
            orientation = if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
                Configuration.ORIENTATION_PORTRAIT
            } else {
                Configuration.ORIENTATION_LANDSCAPE
            }
        }
        controller.configurationChange(rotated)
        shadowOf(Looper.getMainLooper()).idle()

        val recreated = controller.get()
        assertTrue("rotation must keep the serialized report file", reportFile.exists())
        assertFalse("recreated activity must not finish", recreated.isFinishing)
        val recycler = recreated.findViewById<RecyclerView>(com.termux.shared.R.id.recycler_view)
        assertTrue("report must render content after rotation", recycler.adapter!!.itemCount > 0)
        val markdownField = ReportActivity::class.java.getDeclaredField("mReportActivityMarkdownString")
        markdownField.isAccessible = true
        assertTrue(
            (markdownField.get(recreated) as String).contains("report-body-rotation-marker"),
        )

        recreated.finish()
        controller.pause().stop().destroy()
        assertFalse("finishing must delete the serialized report file", reportFile.exists())
    }
}
