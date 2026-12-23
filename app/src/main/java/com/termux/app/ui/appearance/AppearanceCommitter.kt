package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.appearance.BackgroundImageStore
import com.termux.app.data.appearance.StagedAppearanceWrite
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.FontValidator
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.sanitized
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.statusindicator.sanitized as sanitizedStatusIndicator
import com.termux.app.domain.customization.sanitized
import java.io.File
import java.io.IOException

/** Writes and restores the non-terminal customization stores during one Appearance Apply. */
internal interface AppearanceCustomizationWriter {
    fun writeChrome(settings: ChromeThemeSettings)
    fun writeLayout(settings: LayoutSettings)
    fun writeInterfaceTransparency(percent: Int)
    fun writeComponents(customization: ComponentCustomization): Boolean
    fun writeShowExtraKeysHandle(show: Boolean)
    fun writeStatusIndicator(settings: StatusIndicatorSettings)
    fun restore(snapshot: AppearanceSnapshot, showExtraKeysHandle: Boolean)
}

/**
 * Restores every customization store independently so one failing store never skips the rest.
 * Returns all restore failures; a false component replacement is reported as a failure too.
 */
internal fun restoreCustomizationStores(
    snapshot: AppearanceSnapshot,
    showExtraKeysHandle: Boolean,
    writeChrome: (ChromeThemeSettings) -> Unit,
    writeLayout: (LayoutSettings) -> Unit,
    writeTransparency: (Int) -> Unit,
    replaceComponents: (ComponentCustomization) -> Boolean,
    writeHandle: (Boolean) -> Unit,
    writeStatus: (StatusIndicatorSettings) -> Unit,
): List<Throwable> {
    val failures = mutableListOf<Throwable>()
    fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (t: Throwable) {
            failures += t
        }
    }
    attempt { writeChrome(snapshot.chrome) }
    attempt { writeLayout(snapshot.layout) }
    attempt { writeTransparency(snapshot.display.interfaceTransparency) }
    attempt {
        if (!replaceComponents(snapshot.components)) {
            failures += IOException("Failed to restore component customization")
        }
    }
    attempt { writeHandle(showExtraKeysHandle) }
    attempt { writeStatus(snapshot.statusIndicator) }
    return failures
}

/**
 * Commits every staged Appearance value in one Apply.
 *
 * All fallible assets and the terminal store are staged before any live write. Every persisted
 * value is restored on failure, and the background image is installed last once every other write
 * has succeeded. Returns the committed snapshot on success or `null` when any write fails.
 */
internal class AppearanceCommitter(
    private val store: AppearanceStore,
    private val displayPreferences: DisplayPreferences?,
    private val writer: AppearanceCustomizationWriter,
    private val backgroundImageStore: BackgroundImageStore,
    private val isDecodableImage: (File) -> Boolean,
) {

    data class Request(
        val snapshot: AppearanceSnapshot,
        val fontSource: File?,
        val removeInstalledFont: Boolean,
        val pendingBackgroundImage: File?,
        val removeBackgroundImage: Boolean,
        val previousImagePath: String?,
        val previous: AppearanceSnapshot,
    )

    fun commit(request: Request): AppearanceSnapshot? {
        val preferences = displayPreferences ?: return null
        // A pending picture and a removal cannot both win: reject before staging or writing so the
        // stored image path and the returned snapshot can never disagree.
        if (request.pendingBackgroundImage != null && request.removeBackgroundImage) return null
        val previousDisplay = captureDisplay(preferences)
        var stagedBackground: File? = null
        var stagedWrite: StagedAppearanceWrite? = null
        var customizationStarted = false
        var displayStarted = false
        var completed = false
        var rolledBack = false

        fun rollback() {
            if (completed || rolledBack) return
            rolledBack = true
            if (displayStarted) previousDisplay.restoreTo(preferences)
            if (customizationStarted) {
                runCatching {
                    writer.restore(request.previous, request.previous.showExtraKeysHandle)
                }
            }
            runCatching { stagedWrite?.rollback() }
            backgroundImageStore.discard(stagedBackground)
            stagedBackground = null
        }

        try {
            // Validate and stage all fallible assets before touching any persisted state.
            val fontError = request.fontSource?.let(FontValidator::validate)
            if (fontError != null) return null
            stagedWrite = store.stage(request.snapshot.terminal, request.fontSource) ?: return null
            if (request.pendingBackgroundImage != null) {
                stagedBackground = request.pendingBackgroundImage.inputStream().use { input ->
                    backgroundImageStore.stageFrom(input, isDecodableImage)
                } ?: return null
            }
            val pendingImagePath = stagedBackground?.let { backgroundImageStore.targetPath() }
            var committedImagePath = when {
                request.removeBackgroundImage -> null
                pendingImagePath != null -> pendingImagePath
                else -> request.previousImagePath
            }

            val chrome = request.snapshot.chrome.sanitized()
            val layout = request.snapshot.layout.sanitized()
            val components = request.snapshot.components.sanitized()
            val statusIndicator = request.snapshot.statusIndicator.sanitizedStatusIndicator()
            customizationStarted = true
            if (!writer.writeComponents(components)) {
                rollback()
                return null
            }
            writer.writeChrome(chrome)
            writer.writeLayout(layout)
            writer.writeInterfaceTransparency(request.snapshot.display.interfaceTransparency)
            writer.writeShowExtraKeysHandle(request.snapshot.showExtraKeysHandle)
            writer.writeStatusIndicator(statusIndicator)

            val writeResult = stagedWrite.commit()
            if (writeResult.fontError != null) {
                rollback()
                return null
            }
            if (request.removeInstalledFont && request.fontSource == null) {
                if (!store.removeFont()) {
                    rollback()
                    return null
                }
            }

            val committedTerminal = store.read()
            val display = request.snapshot.display
            displayStarted = true
            preferences.setMode(display.mode)
            preferences.setImagePath(committedImagePath)
            preferences.setDim(display.dim)
            preferences.setBlur(display.blur)
            preferences.setOpacity(display.opacity)
            preferences.setMarginEnabled(display.marginEnabled)
            preferences.setLinkActionSheetEnabled(display.linkActionSheet)
            preferences.setInterfaceTransparency(display.interfaceTransparency)
            preferences.setFit(display.fit)
            preferences.setTintColor(display.tintColor)
            preferences.setTintAlpha(display.tintAlpha)

            // Background install/remove is last: every other commit step has succeeded, and the
            // previous picture stays in place until this final move.
            val pendingBackground = stagedBackground
            if (pendingBackground != null) {
                val installed = backgroundImageStore.install(pendingBackground)
                if (installed == null) {
                    rollback()
                    return null
                }
                stagedBackground = null
                committedImagePath = installed
            } else if (request.removeBackgroundImage) {
                backgroundImageStore.remove(request.previousImagePath)
            }

            completed = true
            return AppearanceSnapshot(
                terminal = committedTerminal,
                display = display.copy(
                    imagePath = committedImagePath,
                    imagePresent = committedImagePath != null,
                ),
                chrome = chrome,
                layout = layout,
                components = components,
                showExtraKeysHandle = request.snapshot.showExtraKeysHandle,
                statusIndicator = statusIndicator,
            )
        } catch (_: Throwable) {
            rollback()
            return null
        } finally {
            if (!completed) rollback()
            backgroundImageStore.discard(stagedBackground)
            stagedBackground = null
        }
    }

    private fun captureDisplay(preferences: DisplayPreferences): DisplayPreferenceSnapshot =
        DisplayPreferenceSnapshot(
            mode = preferences.getMode(),
            imagePath = preferences.getImagePath(),
            dim = preferences.getDim(),
            blur = preferences.getBlur(),
            opacity = preferences.getOpacity(),
            marginEnabled = preferences.isMarginEnabled(),
            linkActionSheet = preferences.isLinkActionSheetEnabled(),
            interfaceTransparency = preferences.getInterfaceTransparency(),
            fit = preferences.getFit(),
            tintColor = preferences.getTintColor(),
            tintAlpha = preferences.getTintAlpha(),
        )

    private data class DisplayPreferenceSnapshot(
        val mode: String?,
        val imagePath: String?,
        val dim: Int,
        val blur: Int,
        val opacity: Int,
        val marginEnabled: Boolean,
        val linkActionSheet: Boolean,
        val interfaceTransparency: Int,
        val fit: WallpaperFit,
        val tintColor: Int,
        val tintAlpha: Int,
    ) {
        fun restoreTo(preferences: DisplayPreferences) {
            runCatching { preferences.setMode(mode ?: TerminalBackgroundMode.SOLID) }
            runCatching { preferences.setImagePath(imagePath) }
            runCatching { preferences.setDim(dim) }
            runCatching { preferences.setBlur(blur) }
            runCatching { preferences.setOpacity(opacity) }
            runCatching { preferences.setMarginEnabled(marginEnabled) }
            runCatching { preferences.setLinkActionSheetEnabled(linkActionSheet) }
            runCatching { preferences.setInterfaceTransparency(interfaceTransparency) }
            runCatching { preferences.setFit(fit) }
            runCatching { preferences.setTintColor(tintColor) }
            runCatching { preferences.setTintAlpha(tintAlpha) }
        }
    }
}
