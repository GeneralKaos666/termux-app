package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearanceWriteResult

import com.termux.app.domain.appearance.FontValidator
import com.termux.app.domain.appearance.PendingFontFile
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.exportItermColors
import com.termux.app.domain.appearance.parseItermColors
import com.termux.app.domain.appearance.readBounded

import com.termux.app.domain.appearance.FontError

import com.termux.app.data.appearance.AndroidAppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.appearance.AppearanceStyling
import com.termux.app.data.appearance.TermuxDisplayPreferences
import com.termux.app.data.ui.AndroidUiPreferences

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.termux.R
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Hosts the Compose [AppearanceScreen]. Reached from the terminal's Style action and Settings; on
 * Apply it writes the appearance and bumps the styling revision, so the terminal reloads when it
 * next resumes (the reload broadcast is ignored while the terminal is not visible).
 */
class AppearanceActivity : ComponentActivity() {

    private lateinit var controller: AppearanceController
    private lateinit var preferences: AndroidAppearancePreferences

    /** The display keys, kept separately so the image picker can write the stored path. */
    private var displayPreferences: DisplayPreferences? = null

    /** The cache file staged for the last pick, deleted when a newer pick replaces it. */
    private val pendingFontCandidate = PendingFontFile()

    /**
     * Copies the picked image over the previous background. The copy goes through a temp file, so a
     * failed read leaves the old image and the old mode untouched.
     */
    private val pickBackgroundImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult

        val path = copyBackgroundImage(uri)
        if (path == null) {
            Toast.makeText(this, BACKGROUND_IMAGE_ERROR, Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        displayPreferences?.setImagePath(path)
        updateDisplay(controller.state.display.copy(mode = BACKGROUND_MODE_IMAGE, imagePresent = true))
    }

    private val pickFont = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult

        val candidate = copyFontToCache(uri)
        val error = candidate?.let(FontValidator::validate)
        when {
            candidate == null -> Toast.makeText(this, R.string.appearance_font_error_not_found, Toast.LENGTH_SHORT).show()
            error != null -> {
                candidate.delete()
                Toast.makeText(this, fontErrorMessage(error), Toast.LENGTH_SHORT).show()
            }
            else -> {
                // Each pick gets its own cache file, so the preview reloads the typeface instead of
                // reusing the one already cached against the previous file's (unchanged) path.
                pendingFontCandidate.replace(candidate)
                controller.chooseFont(candidate)
            }
        }
    }

    /** Reads an iTerm2 `.itermcolors` file and stages its colours; Apply is still the user's call. */
    private val importColors = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        val xml = runCatching {
            contentResolver.openInputStream(uri)?.use { readBounded(it, FontValidator.MAX_ITERM_BYTES) }
        }.getOrNull()
        val colors = xml?.let(::parseItermColors)
        if (colors == null) {
            Toast.makeText(this, R.string.appearance_import_error, Toast.LENGTH_LONG).show()
        } else {
            controller.state.setColors(colors)
        }
    }

    /** Writes the staged colours as an iTerm2 `.itermcolors` file. */
    private val exportColors = registerForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
        if (uri == null) return@registerForActivityResult
        val written = runCatching {
            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                writer.write(exportItermColors(controller.state.draft.colors))
            } ?: error("no output stream")
        }.isSuccess
        if (!written) {
            Toast.makeText(this, R.string.appearance_export_error, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val previewLines = intent.getStringArrayListExtra(EXTRA_PREVIEW_LINES).orEmpty()
        preferences = AndroidAppearancePreferences(this)
        val display = TermuxAppSharedPreferences.build(this)?.let {
            TermuxDisplayPreferences(it, AndroidUiPreferences(this))
        }
        displayPreferences = display
        controller = AppearanceController(
            AppearanceStore(
                colorsFile = TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE,
                fontFile = TermuxConstants.TERMUX_FONT_FILE,
                preferences = preferences,
            ),
            display,
        )

        setContent {
            TermuxShellTheme {
                AppearanceScreen(
                    controller = controller,
                    fontSizeRange = preferences.fontSizeRange,
                    previewLines = previewLines,
                    onPickFont = { pickFont.launch(FONT_MIME_TYPE) },
                    onImport = { importColors.launch("*/*") },
                    onExport = { exportColors.launch(EXPORT_FILE_NAME) },
                    onPickBackgroundImage = { pickBackgroundImage.launch(arrayOf(BACKGROUND_IMAGE_MIME_TYPE)) },
                    onRemoveBackgroundImage = ::removeBackgroundImage,
                    onDisplayChanged = ::updateDisplay,
                    onApplied = ::onAppearanceApplied,
                    onDiscard = { finish() },
                )
            }
        }
    }

    private fun onAppearanceApplied(result: AppearanceWriteResult) {
        result.fontError?.let { error ->
            Toast.makeText(this, fontErrorMessage(error), Toast.LENGTH_LONG).show()
        }
        // The store has already copied the staged file into place, so the cache copy is not needed.
        pendingFontCandidate.clear()
        // Bump the revision so the terminal reloads when it next resumes; the reload cannot be a
        // broadcast because the terminal is stopped while this screen is on top (see AppearanceStyling).
        AppearanceStyling.bumpRevision(this)
        finish()
    }

    /** Persists background and margin values immediately; these are not part of Apply/Discard. */
    private fun updateDisplay(settings: DisplaySettings) {
        controller.state.updateDisplay(settings)
        AppearanceStyling.bumpRevision(this)
    }

    /** Deletes the stored picture and falls back to the solid background. */
    private fun removeBackgroundImage() {
        displayPreferences?.let { display ->
            display.getImagePath()?.let { File(it).delete() }
            display.setImagePath(null)
        }
        updateDisplay(controller.state.display.copy(mode = BACKGROUND_MODE_SOLID, imagePresent = false))
    }

    /**
     * Copies the picked image into app storage through a temp file; a failed copy returns `null`
     * and leaves any previous background file in place.
     */
    private fun copyBackgroundImage(uri: Uri): String? {
        val directory = File(filesDir, BACKGROUND_DIRECTORY)
        if (!directory.exists() && !directory.mkdirs()) return null
        val target = File(directory, BACKGROUND_FILE_NAME)
        val temporary = File(directory, "$BACKGROUND_FILE_NAME.tmp")
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temporary).use { output -> input.copyTo(output) }
            } ?: return null
            if (temporary.renameTo(target)) {
                target.absolutePath
            } else {
                temporary.delete()
                null
            }
        } catch (t: Throwable) {
            temporary.delete()
            null
        }
    }

    override fun onDestroy() {
        // A pick that was never applied must not outlive the screen; without this, every abandoned
        // pick leaves a cache file behind until the cache is trimmed.
        pendingFontCandidate.clear()
        super.onDestroy()
    }

    /**
     * Copies the picked document into a fresh cache file so the store installs a stable file and the
     * preview sees a distinct path per pick. Returns `null` when the document cannot be read or is
     * obviously not a font-sized file.
     */
    private fun copyFontToCache(uri: Uri): File? {
        val target = try {
            File.createTempFile(FONT_CANDIDATE_PREFIX, FONT_CANDIDATE_SUFFIX, cacheDir)
        } catch (t: Throwable) {
            return null
        }
        return try {
            val length = contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (length == 0L || length > FontValidator.MAX_FONT_BYTES) {
                target.delete()
                null
            } else {
                // A descriptor with an unknown length still gets bounded, so a huge stream is not
                // copied into the cache before the size cap rejects it.
                val copied = contentResolver.openInputStream(uri)?.use { input ->
                    writeBounded(input, target, FontValidator.MAX_FONT_BYTES)
                } ?: false
                if (copied && target.length() > 0) {
                    target
                } else {
                    target.delete()
                    null
                }
            }
        } catch (t: Throwable) {
            target.delete()
            null
        }
    }

    /** Copies at most [limit] bytes, returning `false` without a complete file when it is exceeded. */
    private fun writeBounded(input: InputStream, target: File, limit: Long): Boolean {
        target.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > limit) return false
                output.write(buffer, 0, read)
            }
        }
        return true
    }

    private fun fontErrorMessage(error: FontError): Int = when (error) {
        FontError.NOT_FOUND -> R.string.appearance_font_error_not_found
        FontError.INVALID -> R.string.appearance_font_error_invalid
        FontError.TOO_LARGE -> R.string.appearance_font_error_too_large
        FontError.COPY_FAILED -> R.string.appearance_font_error_copy_failed
    }

    companion object {
        /** The active terminal's last lines, passed by the terminal so the preview shows real output. */
        const val EXTRA_PREVIEW_LINES = "com.termux.app.extra.PREVIEW_LINES"

        const val FONT_CANDIDATE_PREFIX = "appearance-font-"
        const val FONT_CANDIDATE_SUFFIX = ".ttf"
        const val FONT_MIME_TYPE = "*/*"
        const val EXPORT_FILE_NAME = "termux-colors.itermcolors"

        const val BACKGROUND_DIRECTORY = "backgrounds"
        const val BACKGROUND_FILE_NAME = "terminal_background.jpg"
        const val BACKGROUND_IMAGE_MIME_TYPE = "image/*"
        const val BACKGROUND_IMAGE_ERROR = "Failed to read the selected image"
    }
}
