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
import com.termux.app.data.appearance.BackgroundGalleryStore
import com.termux.app.data.appearance.BackgroundImageStore
import com.termux.app.data.appearance.ColorSchemeDirectory
import com.termux.app.data.appearance.TermuxDisplayPreferences
import com.termux.app.data.ui.AndroidUiPreferences
import com.termux.app.domain.appearance.ColorSchemePreset

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.termux.R
import com.termux.app.ui.studio.StudioActivity
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.app.TermuxApplication
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import java.io.File
import java.io.InputStream

/**
 * Hosts the Compose [AppearanceScreen]. Reached from the terminal's Style action and Settings; on
 * Apply it writes the appearance and bumps the styling revision, so the terminal reloads when it
 * next resumes (the reload broadcast is ignored while the terminal is not visible). Background,
 * margin and layout values are written immediately instead of waiting for Apply.
 */
class AppearanceActivity : ComponentActivity() {

    private lateinit var controller: AppearanceController
    private lateinit var preferences: AndroidAppearancePreferences

    /** The display keys, kept separately so the image picker can write the stored path. */
    private var displayPreferences: DisplayPreferences? = null

    /** Owns the copied picture; a failed copy keeps the previous file. */
    private val backgroundImageStore: BackgroundImageStore by lazy {
        BackgroundImageStore(File(filesDir, BACKGROUND_DIRECTORY))
    }

    /** Recent pictures shown under the background picker. */
    private val backgroundGalleryStore: BackgroundGalleryStore by lazy {
        BackgroundGalleryStore(File(filesDir, BACKGROUND_GALLERY_DIRECTORY))
    }

    private var galleryEntries: List<File> by mutableStateOf(emptyList())

    /** The user's own schemes from the `~/.termux/colors` directory, empty until loaded. */
    private var customColorSchemes: List<ColorSchemePreset> by mutableStateOf(emptyList())

    /** The cache file staged for the last pick, deleted when a newer pick replaces it. */
    private val pendingFontCandidate = PendingFontFile()
    private var applyInFlight = false

    /**
     * Copies the picked image over the previous background on a worker thread. A failed or
     * oversized read leaves the old image and the old mode untouched.
     */
    private val pickBackgroundImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult

        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { input ->
                        backgroundImageStore.copyFrom(input, ::isDecodableImage)
                    }
                }.getOrNull()
            }
            if (isFinishing || isDestroyed) return@launch
            if (path != null) withContext(Dispatchers.IO) { backgroundGalleryStore.add(File(path)) }
            if (path == null) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_background_image_error, Toast.LENGTH_LONG).show()
            } else {
                displayPreferences?.setImagePath(path)
                galleryEntries = withContext(Dispatchers.IO) { backgroundGalleryStore.list() }
                updateDisplay(
                    controller.state.display.copy(
                        mode = BACKGROUND_MODE_IMAGE,
                        imagePresent = true,
                        imagePath = path,
                    ),
                )
            }
        }
    }

    private val pickFont = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult

        // Copying and validating up to 8 MiB is disk work; keep it off the main thread and disable
        // the picker until it finishes.
        controller.state.markBusy(true)
        lifecycleScope.launch {
            val candidate: File?
            val error: FontError?
            try {
                candidate = withContext(Dispatchers.IO) { copyFontToCache(uri) }
                error = withContext(Dispatchers.IO) { candidate?.let(FontValidator::validate) }
            } finally {
                controller.state.markBusy(false)
            }
            when {
                candidate == null -> Toast.makeText(this@AppearanceActivity, R.string.appearance_font_error_not_found, Toast.LENGTH_SHORT).show()
                error != null -> {
                    candidate.delete()
                    Toast.makeText(this@AppearanceActivity, fontErrorMessage(error), Toast.LENGTH_SHORT).show()
                }
                else -> {
                    // Each pick gets its own cache file, so the preview reloads the typeface instead of
                    // reusing the one already cached against the previous file's (unchanged) path.
                    pendingFontCandidate.replace(candidate)
                    controller.chooseFont(candidate)
                }
            }
        }
    }

    /** Applies the staged appearance: the disk half on IO, the state publication on the main thread. */
    private fun applyAppearance() {
        val removingFont = controller.shouldRemoveInstalledFont()
        val fontSource = controller.pendingFont()
        val draft = controller.state.draft
        controller.state.markBusy(true)
        applyInFlight = true
        lifecycleScope.launch {
            try {
                // The write and its publication are coupled (see applyAndPublish): cancelling
                // halfway would leave files changed but the terminal showing the old appearance.
                val staged = controller.applyAndPublish(removingFont, fontSource, draft)
                onAppearanceApplied(staged.result)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_apply_error, Toast.LENGTH_LONG).show()
            } finally {
                applyInFlight = false
                controller.state.markBusy(false)
            }
        }
    }

    /** Reads an iTerm2 `.itermcolors` file and stages its colours; Apply is still the user's call. */
    private val importColors = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val xml = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { readBounded(it, FontValidator.MAX_ITERM_BYTES) }
                }.getOrNull()
            }
            if (isFinishing || isDestroyed) return@launch
            val colors = xml?.let(::parseItermColors)
            if (colors == null) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_import_error, Toast.LENGTH_LONG).show()
            } else {
                controller.state.setColors(colors)
            }
        }
    }

    /** Writes the staged colours as an iTerm2 `.itermcolors` file. */
    private val exportColors = registerForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
        if (uri == null) return@registerForActivityResult
        val colors = controller.state.draft.colors
        lifecycleScope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                        writer.write(exportItermColors(colors))
                    } ?: error("no output stream")
                }.isSuccess
            }
            if (!written) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_export_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val previewLines = intent.getStringArrayListExtra(EXTRA_PREVIEW_LINES).orEmpty()
        val initialTab = intent.getStringExtra(EXTRA_INITIAL_TAB)
            ?.let { runCatching { AppearanceTab.valueOf(it) }.getOrNull() }
            ?: AppearanceTab.TERMINAL
        val initialTargetKey = intent.getStringExtra(EXTRA_TARGET_KEY)
        preferences = AndroidAppearancePreferences(this)
        val display = TermuxAppSharedPreferences.build(this)?.let {
            TermuxDisplayPreferences(it, AndroidUiPreferences(this))
        }
        displayPreferences = display
        lifecycleScope.launch {
            galleryEntries = withContext(Dispatchers.IO) { backgroundGalleryStore.list() }
        }
        val schemeDirectory = File(
            TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE.parentFile,
            ColorSchemeDirectory.DIRECTORY_NAME,
        )
        lifecycleScope.launch {
            customColorSchemes = withContext(Dispatchers.IO) { ColorSchemeDirectory.load(schemeDirectory) }
            withContext(Dispatchers.IO) {
                (application as? TermuxApplication)?.customizationRepository?.refreshColorSchemes()
            }
        }
        controller = runCatching {
            AppearanceController(
                AppearanceStore(
                    colorsFile = TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE,
                    fontFile = TermuxConstants.TERMUX_FONT_FILE,
                    preferences = preferences,
                ),
                display,
            )
        }.getOrElse {
            Toast.makeText(this, R.string.appearance_apply_error, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        verifyBackgroundImage(display)

        val repository = (application as TermuxApplication).customizationRepository
        setContent {
            val customization by repository.state.collectAsState()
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
                    gallery = galleryEntries,
                    onGallerySelect = ::selectGalleryImage,
                    onGalleryRemove = ::removeGalleryImage,
                    customPresets = customColorSchemes,
                    onDisplayChanged = ::updateDisplay,
                    onApply = ::applyAppearance,
                    onDiscard = { finish() },
                    onBack = { finish() },
                    initialTab = initialTab,
                    initialTargetKey = initialTargetKey,
                    chrome = customization.chrome,
                    layout = customization.layout,
                    onChromeChanged = ::updateChrome,
                    onLayoutChanged = repository::updateLayout,
                    onOpenStudio = { StudioActivity.start(this, it) },
                )
            }
        }
    }

    private fun onAppearanceApplied(result: AppearanceWriteResult) {
        if (!isFinishing && !isDestroyed) {
            result.fontError?.let { error ->
                Toast.makeText(this, fontErrorMessage(error), Toast.LENGTH_LONG).show()
            }
        }
        // The store has already copied the staged file into place, so the cache copy is not needed.
        pendingFontCandidate.clear()
        // Bump the revision so the terminal reloads when it next resumes; the reload cannot be a
        // broadcast because the terminal is stopped while this screen is on top (see AppearanceStyling).
        AppearanceStyling.bumpRevision(this)
        (application as? TermuxApplication)?.customizationRepository?.refreshTerminalColors()
        // An edit made while the write ran is still staged and dirty; closing here would discard it.
        if (!controller.state.isDirty && !isFinishing && !isDestroyed) finish()
    }

    /** Writes chrome settings immediately; the Compose shell recomposes from the repository. */
    internal fun updateChrome(settings: ChromeThemeSettings) {
        val repository = (application as TermuxApplication).customizationRepository
        val previousMode = repository.state.value.chrome.mode
        repository.updateChrome(settings)
        // The palette bridge recolours Compose and the shared theme colours, but the AppCompat
        // delegate (activity theme, dialogs, extra keys, selection toolbar) only follows the stored
        // mode through the resume-path reload. Bump the revision when the mode changes so that
        // reload happens; every other chrome edit needs no activity work.
        if (repository.state.value.chrome.mode != previousMode) {
            AppearanceStyling.bumpRevision(this)
        }
    }

    /** Persists background and margin values immediately; these are not part of Apply/Discard. */
    private fun updateDisplay(settings: DisplaySettings) {
        if (settings == controller.state.display) return
        controller.state.updateDisplay(settings)
        (application as TermuxApplication).customizationRepository
            .updateChromeTransparency(settings.interfaceTransparency)
        AppearanceStyling.bumpRevision(this)
    }

    /** Checks the stored picture without touching the disk on the main thread. */
    private fun verifyBackgroundImage(display: DisplayPreferences?) {
        if (display == null) return
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) { display.getImagePath() }
            val present = path != null && withContext(Dispatchers.IO) { display.imageExists(path) }
            // The user may have removed the image while the check ran.
            if (isFinishing || isDestroyed || display.getImagePath() != path) return@launch
            controller.state.setImagePresent(present)
        }
    }

    /** A file the bitmap decoder cannot read must not become the terminal background. */
    private fun isDecodableImage(file: File): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth > 0 && options.outHeight > 0
    }

    /** Copies a recent picture over the active background. */
    private fun selectGalleryImage(file: File) {
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    file.inputStream().use { input -> backgroundImageStore.copyFrom(input, ::isDecodableImage) }
                }.getOrNull()
            }
            if (isFinishing || isDestroyed) return@launch
            if (path == null) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_background_image_error, Toast.LENGTH_LONG).show()
            } else {
                displayPreferences?.setImagePath(path)
                updateDisplay(
                    controller.state.display.copy(
                        mode = BACKGROUND_MODE_IMAGE,
                        imagePresent = true,
                        imagePath = path,
                    ),
                )
            }
        }
    }

    private fun removeGalleryImage(file: File) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { backgroundGalleryStore.remove(file) }
            galleryEntries = withContext(Dispatchers.IO) { backgroundGalleryStore.list() }
        }
    }

    /** Deletes the stored picture and falls back to the solid background. */
    private fun removeBackgroundImage() {
        val path = displayPreferences?.getImagePath()
        displayPreferences?.setImagePath(null)
        updateDisplay(
            controller.state.display.copy(
                mode = BACKGROUND_MODE_SOLID,
                imagePresent = false,
                imagePath = null,
            ),
        )
        lifecycleScope.launch(Dispatchers.IO) { backgroundImageStore.remove(path) }
    }

    override fun onDestroy() {
        // A pick that was never applied must not outlive the screen; without this, every abandoned
        // pick leaves a cache file behind until the cache is trimmed. An apply that is still
        // running owns the file and clears it in onAppearanceApplied().
        if (!applyInFlight) pendingFontCandidate.clear()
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
        const val EXTRA_INITIAL_TAB = "com.termux.app.extra.INITIAL_TAB"
        const val EXTRA_TARGET_KEY = "com.termux.app.extra.TARGET_KEY"

        const val FONT_CANDIDATE_PREFIX = "appearance-font-"
        const val FONT_CANDIDATE_SUFFIX = ".ttf"
        const val FONT_MIME_TYPE = "*/*"
        const val EXPORT_FILE_NAME = "termux-colors.itermcolors"

        const val BACKGROUND_DIRECTORY = "backgrounds"
        const val BACKGROUND_GALLERY_DIRECTORY = "backgrounds/gallery"
        const val BACKGROUND_IMAGE_MIME_TYPE = "image/*"
    }
}
