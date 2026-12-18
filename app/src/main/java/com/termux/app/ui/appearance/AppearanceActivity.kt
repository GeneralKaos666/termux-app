package com.termux.app.ui.appearance

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.termux.R
import com.termux.app.TermuxApplication
import com.termux.app.data.appearance.AndroidAppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.appearance.AppearanceStyling
import com.termux.app.data.appearance.BackgroundGalleryStore
import com.termux.app.data.appearance.BackgroundImageStore
import com.termux.app.data.appearance.ColorSchemeDirectory
import com.termux.app.data.appearance.TermuxDisplayPreferences
import com.termux.app.data.ui.AndroidUiPreferences
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.FontError
import com.termux.app.domain.appearance.FontValidator
import com.termux.app.domain.appearance.PendingFontFile
import com.termux.app.domain.appearance.exportItermColors
import com.termux.app.domain.appearance.parseItermColors
import com.termux.app.domain.appearance.readBounded
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.keys.ExtraKeysSourceReader
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.data.snippets.SnippetStore
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.studio.StudioTab
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * Hosts the Compose [AppearanceScreen]. Reached from the terminal's Style action and Settings.
 *
 * Every tab edits one staged draft. Apply runs [AppearanceCommitter] off the main thread once,
 * bumps the styling revision so the terminal reloads its colours when it next resumes, and closes
 * the screen.
 */
class AppearanceActivity : ComponentActivity() {

    internal lateinit var controller: AppearanceController
    private lateinit var preferences: AndroidAppearancePreferences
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

    /** The cache file staged for the last font pick, deleted when replaced or abandoned. */
    private val pendingFontCandidate = PendingFontFile()
    private var applyInFlight = false
    private lateinit var sourceSnapshot: ExtraKeysSourceSnapshot
    private var snippets: List<Snippet> = emptyList()

    /**
     * Copies the picked document into a cache candidate; the active background file and stored
     * path are untouched until Apply. The picked picture is also added to the recent gallery.
     */
    private val pickBackgroundImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult

        lifecycleScope.launch {
            val candidate = withContext(Dispatchers.IO) { copyBackgroundUriToCache(uri) }
            if (isFinishing || isDestroyed) {
                candidate?.delete()
                return@launch
            }
            if (candidate == null) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_background_image_error, Toast.LENGTH_LONG).show()
            } else {
                withContext(Dispatchers.IO) { backgroundGalleryStore.add(candidate) }
                galleryEntries = withContext(Dispatchers.IO) { backgroundGalleryStore.list() }
                controller.stageBackgroundImage(candidate)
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
                    pendingFontCandidate.replace(candidate)
                    controller.chooseFont(candidate)
                }
            }
        }
    }

    /** Commits the staged draft: the disk half on IO, the publication on the main thread. */
    internal fun applyAppearance() {
        if (applyInFlight) return
        val state = controller.state
        val expectedSnapshot = state.snapshot()
        val expectedFont = state.pendingFontSource
        val expectedRemoveFont = state.removeInstalledFont
        val expectedBackground = state.pendingBackgroundImage
        val expectedRemoveBackground = state.removeBackgroundImagePending
        val resolvedComponents = state.studio.materialize(expectedSnapshot.layout, sourceSnapshot)
        if (validateComponentCustomization(resolvedComponents).isNotEmpty()) {
            Toast.makeText(this, R.string.studio_validation_failed, Toast.LENGTH_LONG).show()
            return
        }
        val request = AppearanceCommitter.Request(
            snapshot = expectedSnapshot.copy(components = resolvedComponents),
            fontSource = expectedFont,
            removeInstalledFont = expectedRemoveFont,
            pendingBackgroundImage = expectedBackground,
            removeBackgroundImage = expectedRemoveBackground,
            previousImagePath = state.applied.display.imagePath,
        )
        val repository = (application as TermuxApplication).customizationRepository
        val writer = object : AppearanceCustomizationWriter {
            override fun writeChrome(settings: ChromeThemeSettings) = repository.updateChrome(settings)
            override fun writeLayout(settings: LayoutSettings) = repository.updateLayout(settings)
            override fun writeInterfaceTransparency(percent: Int) =
                repository.updateChromeTransparency(percent)
            override fun writeComponents(customization: ComponentCustomization): Boolean =
                CustomizationProvider.componentRepository?.replace(customization) ?: false
        }
        val committer = AppearanceCommitter(
            store = store(),
            displayPreferences = displayPreferences,
            writer = writer,
            backgroundImageStore = backgroundImageStore,
            isDecodableImage = ::isDecodableImage,
        )

        state.markBusy(true)
        applyInFlight = true
        lifecycleScope.launch {
            try {
                val committed = withContext(Dispatchers.IO) { committer.commit(request) }
                if (committed == null) {
                    Toast.makeText(this@AppearanceActivity, R.string.appearance_apply_error, Toast.LENGTH_LONG).show()
                    return@launch
                }
                val keepDraft = state.snapshot() != expectedSnapshot ||
                    state.pendingFontSource != expectedFont ||
                    state.removeInstalledFont != expectedRemoveFont ||
                    state.pendingBackgroundImage != expectedBackground ||
                    state.removeBackgroundImagePending != expectedRemoveBackground
                controller.publishApplied(committed, keepDraft)
                pendingFontCandidate.clear()
                // Bump the revision so the terminal reloads when it next resumes; the reload cannot
                // be a broadcast because the terminal is stopped while this screen is on top.
                AppearanceStyling.bumpRevision(this@AppearanceActivity)
                repository.refreshTerminalColors()
                if (!keepDraft && !isFinishing && !isDestroyed) finish()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_apply_error, Toast.LENGTH_LONG).show()
            } finally {
                applyInFlight = false
                state.markBusy(false)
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

    private var appearanceStore: AppearanceStore? = null

    private fun store(): AppearanceStore = appearanceStore ?: AppearanceStore(
        colorsFile = TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE,
        fontFile = TermuxConstants.TERMUX_FONT_FILE,
        preferences = preferences,
    ).also { appearanceStore = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val previewLines = intent.getStringArrayListExtra(EXTRA_PREVIEW_LINES).orEmpty()
        val initialTab = intent.getStringExtra(EXTRA_INITIAL_TAB)
            ?.let { runCatching { AppearanceTab.valueOf(it) }.getOrNull() }
            ?: AppearanceTab.TERMINAL
        val initialTargetKey = intent.getStringExtra(EXTRA_TARGET_KEY)
        val initialStudioTab = intent.getStringExtra(EXTRA_INITIAL_STUDIO_TAB)
            ?.let { runCatching { StudioTab.valueOf(it) }.getOrNull() }
            ?: StudioTab.SESSION_BAR
        sourceSnapshot = ExtraKeysSourceReader(this).snapshot()
        snippets = SnippetStore(AndroidUiPreferences(this)).load()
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
        val repository = (application as TermuxApplication).customizationRepository
        val initialComponents = CustomizationProvider.componentRepository?.state?.value
            ?: ComponentCustomization()
        controller = runCatching {
            AppearanceController(
                store = store(),
                displayPreferences = display,
                initialChrome = repository.state.value.chrome,
                initialLayout = repository.state.value.layout,
                initialComponents = initialComponents,
            )
        }.getOrElse {
            Toast.makeText(this, R.string.appearance_apply_error, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        verifyBackgroundImage(display)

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
                    onRemoveBackgroundImage = controller::removeBackgroundImage,
                    gallery = galleryEntries,
                    onGallerySelect = ::selectGalleryImage,
                    onGalleryRemove = ::removeGalleryImage,
                    customPresets = customColorSchemes,
                    onApply = ::applyAppearance,
                    onBack = { finish() },
                    initialTab = initialTab,
                    initialTargetKey = initialTargetKey,
                    initialStudioTab = initialStudioTab,
                    studioSnippets = snippets,
                    extraKeysSourceSnapshot = sourceSnapshot,
                )
            }
        }
    }

    /** Checks the stored picture without touching the disk on the main thread. */
    private fun verifyBackgroundImage(display: DisplayPreferences?) {
        if (display == null) return
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) { display.getImagePath() }
            val present = path != null && withContext(Dispatchers.IO) { display.imageExists(path) }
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

    /** Copies a recent picture into a cache candidate; the active store is touched only on Apply. */
    private fun selectGalleryImage(file: File) {
        lifecycleScope.launch {
            val candidate = withContext(Dispatchers.IO) {
                copyBackgroundFileToCache(file)
            }
            if (isFinishing || isDestroyed) {
                candidate?.delete()
                return@launch
            }
            if (candidate == null) {
                Toast.makeText(this@AppearanceActivity, R.string.appearance_background_image_error, Toast.LENGTH_LONG).show()
            } else {
                controller.stageBackgroundImage(candidate)
            }
        }
    }

    private fun removeGalleryImage(file: File) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { backgroundGalleryStore.remove(file) }
            galleryEntries = withContext(Dispatchers.IO) { backgroundGalleryStore.list() }
        }
    }

    private fun copyBackgroundUriToCache(uri: Uri): File? {
        val target = try {
            File.createTempFile(BACKGROUND_CANDIDATE_PREFIX, BACKGROUND_CANDIDATE_SUFFIX, cacheDir)
        } catch (t: Throwable) {
            return null
        }
        return try {
            val length = contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (length == 0L || length > BackgroundImageStore.MAX_BYTES) {
                target.delete()
                null
            } else {
                val copied = contentResolver.openInputStream(uri)?.use { input ->
                    writeBounded(input, target, BackgroundImageStore.MAX_BYTES)
                } ?: false
                if (copied && target.length() > 0 && isDecodableImage(target)) target else {
                    target.delete()
                    null
                }
            }
        } catch (t: Throwable) {
            target.delete()
            null
        }
    }

    private fun copyBackgroundFileToCache(source: File): File? {
        if (!source.isFile || source.length() > BackgroundImageStore.MAX_BYTES) return null
        val target = try {
            File.createTempFile(BACKGROUND_CANDIDATE_PREFIX, BACKGROUND_CANDIDATE_SUFFIX, cacheDir)
        } catch (t: Throwable) {
            return null
        }
        return try {
            val copied = source.inputStream().use { input ->
                writeBounded(input, target, BackgroundImageStore.MAX_BYTES)
            }
            if (copied && target.length() > 0 && isDecodableImage(target)) target else {
                target.delete()
                null
            }
        } catch (t: Throwable) {
            target.delete()
            null
        }
    }

    override fun onDestroy() {
        // A pick that was never applied must not outlive the screen; without this, every abandoned
        // pick leaves a cache file behind until the cache is trimmed. An apply that is still
        // running clears its candidate after publication.
        if (!applyInFlight) {
            pendingFontCandidate.clear()
            controller.state.pendingBackgroundImage?.delete()
        }
        super.onDestroy()
    }

    /**
     * Copies the picked document into a fresh cache file so the store installs a stable file and
     * the preview sees a distinct path per pick. Returns `null` when the document cannot be read or
     * is obviously not a font-sized file.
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
        const val EXTRA_INITIAL_STUDIO_TAB = "com.termux.app.extra.INITIAL_STUDIO_TAB"

        const val FONT_CANDIDATE_PREFIX = "appearance-font-"
        const val FONT_CANDIDATE_SUFFIX = ".ttf"
        const val BACKGROUND_CANDIDATE_PREFIX = "appearance-bg-"
        const val BACKGROUND_CANDIDATE_SUFFIX = ".img"
        const val FONT_MIME_TYPE = "*/*"
        const val BACKGROUND_IMAGE_MIME_TYPE = "image/*"
        const val EXPORT_FILE_NAME = "termux-colors.itermcolors"
        const val BACKGROUND_DIRECTORY = "backgrounds"
        const val BACKGROUND_GALLERY_DIRECTORY = "backgrounds/gallery"
    }
}
