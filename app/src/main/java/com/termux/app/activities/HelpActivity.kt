package com.termux.app.activities

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.termux.R
import com.termux.app.TermuxApplication
import com.termux.app.data.help.HelpCatalog
import com.termux.app.data.help.HelpCompanions
import com.termux.app.data.help.HelpDefaults
import com.termux.app.domain.customization.nightModeName
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpNavState
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.HelpSearch
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.domain.help.ManPageReaderState
import com.termux.app.ui.help.HelpHomeScreen
import com.termux.app.ui.help.HelpManPagesScreen
import com.termux.app.ui.help.HelpReaderScreen
import com.termux.app.ui.help.HelpStateHolder
import com.termux.app.ui.help.HelpTopicScreen
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.app.ui.theme.barIconsShouldBeLight
import com.termux.app.ui.theme.shellColors
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.theme.NightMode

/**
 * Composition root for the offline Help hub. Owns navigation state and local integration (companion
 * package checks, external browser intents, later the manpage service session) and renders the
 * state-only Compose screens.
 */
class HelpActivity : AppCompatActivity() {

    internal lateinit var stateHolder: HelpStateHolder

    private var manPages by mutableStateOf<List<ManPageEntry>>(emptyList())
    private var manPageScanLoading by mutableStateOf(false)
    private var manPageScanFailed by mutableStateOf(false)
    private var serviceAvailable by mutableStateOf(false)
    private var readerState by mutableStateOf<ManPageReaderState>(ManPageReaderState.Idle)
    private lateinit var companionStatuses: List<HelpCompanionStatus>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val customization = (application as? TermuxApplication)?.customizationRepository
        AppCompatActivityUtils.setNightMode(
            this,
            customization?.state?.value?.chrome?.mode?.nightModeName()
                ?: NightMode.TRUE.getName(),
            true,
        )

        val colors = shellColors(this)
        window.setBackgroundDrawable(ColorDrawable(colors.background))
        @Suppress("DEPRECATION")
        window.statusBarColor = colors.background
        @Suppress("DEPRECATION")
        window.navigationBarColor = colors.background
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !barIconsShouldBeLight(colors.background, colors.background)
            isAppearanceLightNavigationBars = !barIconsShouldBeLight(colors.background, colors.background)
        }

        stateHolder = if (savedInstanceState != null) {
            HelpStateHolder(savedInstanceState)
        } else {
            HelpStateHolder(
                savedState = null,
                initialNavigation = HelpNavState.forLaunch(
                    intent.getStringExtra(EXTRA_HELP_TOPIC),
                ),
            )
        }
        companionStatuses = queryCompanionStatuses()
        readerState = ManPageReaderState.EmptyIndex

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!stateHolder.back()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        setContent {
            TermuxShellTheme {
                val route = stateHolder.navigation.current
                when (route) {
                    HelpRoute.Home -> {
                        val query = stateHolder.homeQuery
                        HelpHomeScreen(
                            topics = HelpCatalog.topics,
                            query = query,
                            searchResults = HelpSearch.search(query, HelpCatalog.topics, manPages),
                            installedManPageCount = manPages.size,
                            manPageScanLoading = manPageScanLoading,
                            onQueryChange = { stateHolder.homeQuery = it },
                            onTopicClick = { stateHolder.openTopic(it) },
                            onPageClick = { entry ->
                                readerState = ManPageReaderState.Loading
                                stateHolder.openManPage(entry.key)
                            },
                            onOpenManPages = { stateHolder.openManPages() },
                            onOpenWiki = { openExternal(HelpDefaults.wikiUrl) },
                            onRetryScan = {},
                            onBack = { navigateBack() },
                        )
                    }

                    is HelpRoute.Topic -> {
                        val topic = HelpCatalog.find(route.id)
                        if (topic != null) {
                            HelpTopicScreen(
                                topic = topic,
                                directEntry = route.directEntry,
                                companionStatuses = companionStatuses,
                                onRelatedTopic = { stateHolder.openTopic(it) },
                                onExternalLink = { openExternal(it) },
                                onBrowseAllHelp = { stateHolder.openHomeRoot() },
                                onBack = { navigateBack() },
                            )
                        }
                    }

                    HelpRoute.ManPages -> {
                        HelpManPagesScreen(
                            pages = manPages,
                            query = stateHolder.manPageQuery,
                            section = stateHolder.manPageSection,
                            loading = manPageScanLoading,
                            scanFailed = manPageScanFailed,
                            serviceAvailable = serviceAvailable,
                            onQueryChange = { stateHolder.manPageQuery = it },
                            onSectionChange = { stateHolder.manPageSection = it },
                            onPageClick = { entry ->
                                readerState = ManPageReaderState.Loading
                                stateHolder.openManPage(entry.key)
                            },
                            onRetryScan = {},
                            onBack = { navigateBack() },
                        )
                    }

                    is HelpRoute.ManPageReader -> {
                        HelpReaderScreen(
                            title = "${route.key.name}(${route.key.section})",
                            state = readerState,
                            backgroundArgb = colors.background,
                            foregroundArgb = colors.onBackground,
                            accentArgb = colors.primary,
                            onRetry = {},
                            onBack = { navigateBack() },
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        stateHolder.save(outState)
        super.onSaveInstanceState(outState)
    }

    private fun navigateBack() {
        if (!stateHolder.back()) finish()
    }

    private fun queryCompanionStatuses(): List<HelpCompanionStatus> =
        HelpCompanions.apps.map { app ->
            val installed = try {
                packageManager.getPackageInfo(app.packageName, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
            HelpCompanionStatus(app.id, installed)
        }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.help_no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        navigateBack()
        return true
    }

    companion object {
        const val EXTRA_HELP_TOPIC = "com.termux.app.help.EXTRA_TOPIC"

        fun intent(context: Context, topic: HelpTopicId? = null): Intent =
            Intent(context, HelpActivity::class.java).apply {
                if (topic != null) putExtra(EXTRA_HELP_TOPIC, topic.wire)
            }

        fun start(context: Context, topic: HelpTopicId? = null) {
            context.startActivity(intent(context, topic))
        }
    }
}
