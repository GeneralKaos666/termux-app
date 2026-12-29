package com.termux.app.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.BackHandler
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.data.floating.FloatStatus
import com.termux.app.data.settings.AndroidPluginPreferences
import com.termux.app.data.settings.TermuxAdvancedPreferences
import com.termux.app.data.settings.TermuxKeyboardPreferences
import com.termux.app.domain.customization.nightModeName
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsEntry
import com.termux.app.domain.settings.SettingsTarget
import com.termux.app.models.UserAction
import com.termux.app.settings.leafSettings
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.appearance.AppearanceTab
import com.termux.app.ui.backup.BackupActivity
import com.termux.app.ui.settings.AdvancedState
import com.termux.app.ui.settings.KeyboardState
import com.termux.app.ui.settings.PluginSettingsScreen
import com.termux.app.ui.settings.PluginSettingsState
import com.termux.app.ui.settings.SettingsScreenHost
import com.termux.app.ui.settings.SettingsState
import com.termux.app.ui.settings.SettingsSummaries
import com.termux.app.ui.settings.buildSettingsSummaries
import com.termux.app.ui.settings.floatActionRes
import com.termux.app.ui.settings.floatDisplayState
import com.termux.app.ui.settings.floatSummaryRes
import com.termux.app.ui.settings.settingsCatalog
import com.termux.app.ui.snippets.SnippetsActivity
import com.termux.app.ui.studio.StudioTab
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.activities.ReportActivity
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.android.AndroidUtils
import com.termux.shared.android.PackageUtils
import com.termux.shared.file.FileUtils
import com.termux.shared.interact.ShareUtils
import com.termux.shared.logger.Logger
import com.termux.shared.models.ReportInfo
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxUtils
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.theme.NightMode

/**
 * The single Settings entry: one Compose screen, its companion app sub-screens, and the About and
 * Donate actions. Every row persists immediately; there is no Apply step.
 */
class SettingsActivity : AppCompatActivity() {

    internal lateinit var settingsState: SettingsState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The customization store owns brightness; the property is only the initial seed.
        val customization = (application as? com.termux.app.TermuxApplication)?.customizationRepository
        AppCompatActivityUtils.setNightMode(
            this,
            customization?.state?.value?.chrome?.mode?.nightModeName()
                ?: NightMode.TRUE.getName(),
            true,
        )

        val plugins = AndroidPluginPreferences(this)
        val availablePlugins = plugins.available()
        val summaries = loadSummaries()
        settingsState = SettingsState(
            plugins = availablePlugins,
            showDonate = showDonate(),
            searchEntries = searchEntries(availablePlugins),
            keyboardSummary = summaries.keyboard,
            advancedSummary = summaries.advanced,
        )
        val state = settingsState

        setContent {
            TermuxShellTheme {
                var pluginScreen by rememberSaveable { mutableStateOf<PluginKind?>(null) }

                BackHandler(enabled = pluginScreen != null) { pluginScreen = null }

                SettingsScreenHost(
                    state = state,
                    sections = settingsCatalog(state.plugins),
                    pluginScreen = pluginScreen,
                    onNavigate = { target, key ->
                        handleTarget(target, key, plugins) { pluginScreen = it }
                    },
                    onBack = { finish() },
                    pluginContent = { kind ->
                        val pluginState = remember(kind) {
                            PluginSettingsState(kind, plugins.preferences(kind))
                        }
                        PluginSettingsScreen(
                            state = pluginState,
                            onBack = { pluginScreen = null },
                            onHelp = {
                                HelpActivity.start(this@SettingsActivity, HelpTopicId.COMPANION_APPS)
                            },
                        )
                    },
                )
            }
        }

        lifecycleScope.launch {
            FloatStatus.state.collect { refreshSummaries() }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSummaries()
    }

    /** Refreshes the hub's live Keyboard and Advanced summaries after returning from a screen. */
    internal fun refreshSummaries() {
        if (!::settingsState.isInitialized) return
        settingsState.updateSummaries(loadSummaries())
    }

    private fun loadSummaries(): SettingsSummaries {
        val floating = FloatStatus.snapshot()
        val floatState = floatDisplayState(
            windowShown = floating.windowShown,
            bubbleVisible = floating.bubbleVisible,
            sessionRunning = floating.sessionRunning,
        )
        val floatSummary = getString(floatSummaryRes(floatState))
        val floatAction = getString(floatActionRes(floatState))
        val preferences = TermuxAppSharedPreferences.build(this)
            ?: return SettingsSummaries(
                keyboard = null,
                advanced = null,
                floatSummary = floatSummary,
                floatAction = floatAction,
            )
        val keyboard = KeyboardState(TermuxKeyboardPreferences(preferences))
        val advanced = AdvancedState(TermuxAdvancedPreferences(applicationContext, preferences))
        return buildSettingsSummaries(
            softKeyboardEnabled = keyboard.softKeyboardEnabled,
            onlyIfNoHardware = keyboard.softKeyboardOnlyIfNoHardware,
            logLevel = advanced.logLevel,
            formatKeyboard = { getString(it) },
            formatLogLevel = { Logger.getLogLevelLabel(this, it, true) },
            formatAdvanced = { getString(R.string.settings_advanced_summary_log_level, it) },
        ).copy(floatSummary = floatSummary, floatAction = floatAction)
    }

    private fun handleTarget(
        target: SettingsTarget,
        key: String,
        plugins: AndroidPluginPreferences,
        openPlugin: (PluginKind) -> Unit,
    ) {
        when (target) {
            is SettingsTarget.Plugin -> openPlugin(target.kind)
            is SettingsTarget.Destination -> handleDestination(target.kind)
            is SettingsTarget.Activity -> {
                val intent = if (target.type == AppearanceActivity::class.java) {
                    appearanceIntent(this, key)
                } else {
                    Intent(this, target.type)
                }
                startActivity(intent)
            }
        }
    }

    private fun handleDestination(destination: SettingsDestination) {
        when (destination) {
            SettingsDestination.APPEARANCE -> openActivity(AppearanceActivity::class.java)
            SettingsDestination.SNIPPETS -> openActivity(SnippetsActivity::class.java)
            SettingsDestination.KEYBOARD -> openActivity(KeyboardActivity::class.java)
            SettingsDestination.ADVANCED -> openActivity(AdvancedActivity::class.java)
            SettingsDestination.BACKUP -> openActivity(BackupActivity::class.java)
            SettingsDestination.FLOAT -> toggleFloat()
            SettingsDestination.STUDIO_SESSION_BAR,
            SettingsDestination.STUDIO_EXTRA_KEYS -> {
                studioTabFor(destination)?.let {
                    startActivity(appearanceStudioIntent(this, it))
                }
            }
            SettingsDestination.HELP -> HelpActivity.start(this)
            SettingsDestination.ABOUT -> openAbout()
            SettingsDestination.DONATE -> ShareUtils.openUrl(this, TermuxConstants.TERMUX_DONATE_URL)
        }
    }

    private fun openActivity(type: Class<*>) {
        startActivity(Intent(this, type))
    }

    private fun toggleFloat() {
        val toggleIntent = Intent(applicationContext, TermuxService::class.java)
            .setAction(TermuxService.ACTION_TOGGLE_FLOAT)
        applicationContext.startForegroundService(toggleIntent)
    }

    /**
     * The search catalog: every section row plus the leaf controls, resolved once.
     *
     * Leaf entries keep their activity target and gain the Appearance tab extra, so searching
     * "font size" lands on the right tab rather than the default one.
     */
    private fun searchEntries(plugins: Set<PluginKind>): List<SettingsEntry> {
        val rows = settingsCatalog(plugins).flatMap { section ->
            section.rows.map { row ->
                SettingsEntry(
                    key = row.key,
                    title = getString(row.titleRes),
                    summary = getString(row.summaryRes),
                    target = row.target,
                )
            }
        }
        return rows + leafSettings { getString(it) }
    }

    private fun showDonate(): Boolean {
        val digest = PackageUtils.getSigningCertificateSHA256DigestForPackage(this)
        return shouldShowDonate(digest)
    }

    private fun openAbout() {
        lifecycleScope.launch {
            val title = getString(R.string.about_preference_title)
            val reportInfo = withContext(Dispatchers.IO) {
                val aboutString = StringBuilder()
                aboutString.append(
                    TermuxUtils.getAppInfoMarkdownString(
                        this@SettingsActivity,
                        TermuxUtils.AppInfoMode.TERMUX_AND_PLUGIN_PACKAGES,
                    ),
                )
                aboutString.append("\n\n")
                    .append(AndroidUtils.getDeviceInfoMarkdownString(this@SettingsActivity, true))
                aboutString.append("\n\n")
                    .append(TermuxUtils.getImportantLinksMarkdownString(this@SettingsActivity))

                val userActionName = UserAction.ABOUT.getName()
                ReportInfo(
                    userActionName,
                    TermuxConstants.TERMUX_APP.TERMUX_SETTINGS_ACTIVITY_NAME, title,
                ).apply {
                    setReportString(aboutString.toString())
                    setReportSaveFileLabelAndPath(
                        userActionName,
                        Environment.getExternalStorageDirectory().toString() + "/" +
                            FileUtils.sanitizeFileName(
                                TermuxConstants.TERMUX_APP_NAME + "-" + userActionName + ".log",
                                true,
                                true,
                            ),
                    )
                }
            }
            if (!isDestroyed && !isFinishing) {
                ReportActivity.startReportActivity(this@SettingsActivity, reportInfo)
            }
        }
    }

}

/** Builds the Appearance launch intent for a leaf search result [key]. */
internal fun appearanceIntent(context: Context, key: String): Intent =
    Intent(context, AppearanceActivity::class.java).apply {
        putExtra(AppearanceActivity.EXTRA_INITIAL_TAB, appearanceTabFor(key).name)
        putExtra(AppearanceActivity.EXTRA_TARGET_KEY, key)
    }

/** Builds the Appearance launch intent for a Studio destination, opening Bar & keys on its tab. */
internal fun appearanceStudioIntent(context: Context, tab: StudioTab): Intent =
    Intent(context, AppearanceActivity::class.java).apply {
        putExtra(AppearanceActivity.EXTRA_INITIAL_TAB, AppearanceTab.BAR_KEYS.name)
        putExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB, tab.name)
    }

/** The Appearance tab a leaf search result belongs to. */
internal fun appearanceTabFor(key: String): AppearanceTab = when {
    key == "leaf.appearance.status_indicator" -> AppearanceTab.STATUS_INDICATOR
    key == "leaf.layout.margins" -> AppearanceTab.TERMINAL
    key.startsWith("leaf.chrome.") -> AppearanceTab.INTERFACE
    key.startsWith("leaf.layout.") -> AppearanceTab.LAYOUT
    else -> AppearanceTab.TERMINAL
}

/** The Studio tab a settings destination opens, or `null` when it is not a Studio destination. */
internal fun studioTabFor(destination: SettingsDestination): StudioTab? = when (destination) {
    SettingsDestination.STUDIO_SESSION_BAR -> StudioTab.SESSION_BAR
    SettingsDestination.STUDIO_EXTRA_KEYS -> StudioTab.EXTRA_KEYS
    else -> null
}

/**
 * Donate is hidden for the Google Play signing certificate.
 *
 * Google Play does not allow donation links, and an unknown signing digest (no digest at all)
 * must fail closed.
 */
internal fun shouldShowDonate(signingDigest: String?): Boolean =
    signingDigest != null &&
        !signingDigest.equals(
            TermuxConstants.APK_RELEASE_GOOGLE_PLAYSTORE_SIGNING_CERTIFICATE_SHA256_DIGEST,
            ignoreCase = true,
        )
