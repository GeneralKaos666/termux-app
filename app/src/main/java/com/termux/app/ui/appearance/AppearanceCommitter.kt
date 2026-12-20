package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.appearance.BackgroundImageStore
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.FontValidator
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.sanitized
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.statusindicator.sanitized as sanitizedStatusIndicator
import com.termux.app.domain.customization.sanitized
import java.io.File

/** Writes the non-terminal customization stores during one Appearance Apply. */
internal interface AppearanceCustomizationWriter {
    fun writeChrome(settings: ChromeThemeSettings)
    fun writeLayout(settings: LayoutSettings)
    fun writeInterfaceTransparency(percent: Int)
    fun writeComponents(customization: ComponentCustomization): Boolean
    fun writeShowExtraKeysHandle(show: Boolean)
    fun writeStatusIndicator(settings: StatusIndicatorSettings)
}

/**
 * Commits every staged Appearance value in one Apply.
 *
 * Returns the committed snapshot on success or `null` when any write fails; callers keep the draft
 * dirty so retrying is safe because each underlying write is idempotent.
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
    )

    fun commit(request: Request): AppearanceSnapshot? {
        var stagedBackground: File? = null
        return try {
            // Validate and stage the fallible assets before touching any persisted state.
            val fontError = request.fontSource?.let(FontValidator::validate)
            if (fontError != null) return null
            if (request.pendingBackgroundImage != null) {
                stagedBackground = request.pendingBackgroundImage.inputStream().use { input ->
                    backgroundImageStore.stageFrom(input, isDecodableImage)
                } ?: return null
            }
            var committedImagePath = if (request.removeBackgroundImage) {
                null
            } else {
                request.previousImagePath
            }

            val chrome = request.snapshot.chrome.sanitized()
            val layout = request.snapshot.layout.sanitized()
            val components = request.snapshot.components.sanitized()
            val statusIndicator = request.snapshot.statusIndicator.sanitizedStatusIndicator()
            // Customization stores have no rollback API, so check the only replace call that can
            // reject first, and persist customizations before mutating files and preferences.
            if (!writer.writeComponents(components)) return null
            writer.writeChrome(chrome)
            writer.writeLayout(layout)
            writer.writeInterfaceTransparency(request.snapshot.display.interfaceTransparency)
            writer.writeShowExtraKeysHandle(request.snapshot.showExtraKeysHandle)
            writer.writeStatusIndicator(statusIndicator)

            val writeResult = store.write(request.snapshot.terminal, request.fontSource)
            if (writeResult.fontError != null) return null

            stagedBackground?.let { staged ->
                committedImagePath = backgroundImageStore.install(staged)
                    ?: return null
                stagedBackground = null
            }
            if (request.removeInstalledFont && request.fontSource == null) {
                if (!store.removeFont()) return null
            }
            if (request.removeBackgroundImage) {
                backgroundImageStore.remove(request.previousImagePath)
            }

            val display = request.snapshot.display
            displayPreferences?.let { preferences ->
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
            }

            AppearanceSnapshot(
                terminal = store.read(),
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
            null
        } finally {
            backgroundImageStore.discard(stagedBackground)
        }
    }
}
