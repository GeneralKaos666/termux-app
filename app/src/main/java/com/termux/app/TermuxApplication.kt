package com.termux.app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import com.termux.BuildConfig
import com.termux.shared.errors.Error
import com.termux.shared.logger.Logger
import com.termux.shared.termux.TermuxBootstrap
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.crash.TermuxCrashUtils
import com.termux.shared.termux.file.TermuxFileUtils
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import com.termux.app.data.appearance.AndroidAppearancePreferences
import com.termux.app.data.appearance.ColorSchemeDirectory
import com.termux.app.data.appearance.TermuxDisplayPreferences
import com.termux.app.data.ui.AndroidUiPreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.customization.AndroidComponentStore
import com.termux.app.data.customization.AndroidCustomizationStore
import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.domain.customization.nightModeName
import com.termux.app.ui.theme.installTermuxThemeBridge
import com.termux.app.ui.theme.shellColors
import com.termux.app.ui.theme.shellLayout
import com.termux.app.ui.theme.toTermuxThemeColors
import com.termux.shared.theme.TermuxThemeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.termux.shared.termux.shell.TermuxShellManager
import com.termux.shared.termux.shell.am.TermuxAmSocketServer
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment
import com.termux.shared.termux.theme.TermuxThemeUtils
import java.io.File

class TermuxApplication : Application() {

    /** The app-wide chrome and layout settings, read by every Compose host. */
    lateinit var customizationRepository: CustomizationRepository
        private set

    /** The app-wide session-bar and extra-keys customization, read by Compose and Studio. */
    lateinit var componentCustomizationRepository: ComponentCustomizationRepository
        private set

    /** Application-lifetime scope for configuration observers. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate() {
        // Upstream Compose bug 469958424: removing an AndroidView while it owns focus can start a
        // focus search that remeasures a LazyLayout after its owner is detached, crashing activity
        // destruction with "LayoutNode should be attached to an owner". The flag must be set before
        // super.onCreate() so the Compose runtime sees it.
        ComposeUiFlags.isBypassUnfocusableComposeViewEnabled = false

        super.onCreate()

        val context = applicationContext

        // Set crash handler for the app
        TermuxCrashUtils.setDefaultCrashHandler(this)

        // Set log config for the app
        setLogConfig(context)

        Logger.logDebug("Starting Application")

        // Set TermuxBootstrap.TERMUX_APP_PACKAGE_MANAGER and TermuxBootstrap.TERMUX_APP_PACKAGE_VARIANT
        TermuxBootstrap.setTermuxPackageManagerAndVariant(BuildConfig.TERMUX_PACKAGE_VARIANT)

        // Init app wide SharedProperties loaded from termux.properties
        val properties = TermuxAppSharedProperties.init(context)

        // Init the app-wide customization store. The raw property value, not the mapped getter,
        // distinguishes an explicit night-mode from an absent one.
        customizationRepository = createCustomizationRepository(
            context = context,
            rawNightMode = properties.getPropertyValue(
                TermuxPropertyConstants.KEY_NIGHT_MODE,
                null,
                true,
            ),
        )
        CustomizationProvider.repository = customizationRepository
        componentCustomizationRepository = ComponentCustomizationRepository(AndroidComponentStore(context))
        CustomizationProvider.componentRepository = componentCustomizationRepository
        // Recursive directory read: keep it off the main thread so Application.onCreate does not
        // block on the user's colors directory.
        appScope.launch(Dispatchers.IO) {
            customizationRepository.refreshColorSchemes()
        }
        // Publish the palette synchronously first, then keep it current as the user edits chrome.
        TermuxThemeProvider.setColors(shellColors(this).toTermuxThemeColors(shellLayout()))
        installTermuxThemeBridge(this, customizationRepository, appScope)
        TermuxThemeUtils.setAppNightMode(customizationRepository.state.value.chrome.mode.nightModeName())

        // Init app wide shell manager
        TermuxShellManager.init(context)

        // Check and create termux files directory. If failed to access it like in case of secondary
        // user or external sd card installation, then don't run files directory related code
        var error: Error? = TermuxFileUtils.isTermuxFilesDirectoryAccessible(this, true, true)
        val isTermuxFilesDirectoryAccessible = error == null
        if (isTermuxFilesDirectoryAccessible) {
            Logger.logInfo(LOG_TAG, "Termux files directory is accessible")

            error = TermuxFileUtils.isAppsTermuxAppDirectoryAccessible(true, true)
            if (error != null) {
                Logger.logErrorExtended(LOG_TAG, "Create apps/termux-app directory failed\n" + error)
                return
            }

            // Setup termux-am-socket server
            TermuxAmSocketServer.setupTermuxAmSocketServer(context)
        } else {
            Logger.logErrorExtended(LOG_TAG, "Termux files directory is not accessible\n" + error)
        }

        // Init TermuxShellEnvironment constants and caches after everything has been setup including termux-am-socket server
        TermuxShellEnvironment.init(this)

        if (isTermuxFilesDirectoryAccessible) {
            TermuxShellEnvironment.writeEnvironmentToFile(this)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // A day/night switch changes the resolved scheme even when no flow emits.
        TermuxThemeProvider.setColors(shellColors(this).toTermuxThemeColors(shellLayout()))
    }

    companion object {
        private const val LOG_TAG = "TermuxApplication"

        @JvmStatic
        fun setLogConfig(context: Context) {
            Logger.setDefaultLogTag(TermuxConstants.TERMUX_APP_NAME)

            // Load the log level from shared preferences and set it to the Logger.CURRENT_LOG_LEVEL
            val preferences = TermuxAppSharedPreferences.build(context) ?: return
            preferences.setLogLevel(null, preferences.getLogLevel())
        }
    }

}

internal fun createCustomizationRepository(
    context: Context,
    rawNightMode: String?,
    colorSchemesDirectory: File = File(
        TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE.parentFile,
        ColorSchemeDirectory.DIRECTORY_NAME,
    ),
): CustomizationRepository = CustomizationRepository(
    store = AndroidCustomizationStore(context),
    defaultMode = CustomizationRepository.modeForRawNightMode(rawNightMode),
    readTerminalColorsAvailable = { TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE.isFile },
    // The scheme directory is read recursively; load it off the main thread by the caller. The
    // initial paint only needs the applied terminal colours.
    readColorSchemes = { ColorSchemeDirectory.load(colorSchemesDirectory) },
    readTerminalColors = {
        AppearanceStore(
            colorsFile = TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE,
            fontFile = TermuxConstants.TERMUX_FONT_FILE,
            preferences = AndroidAppearancePreferences(context),
        ).read().colors
    },
    initialTransparency = TermuxAppSharedPreferences.build(context)?.let { appPreferences ->
        TermuxDisplayPreferences(appPreferences, AndroidUiPreferences(context))
            .getInterfaceTransparency()
    } ?: 30,
)
