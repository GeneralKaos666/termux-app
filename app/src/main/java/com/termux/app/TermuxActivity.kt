package com.termux.app

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.ContextMenu
import android.view.ContextMenu.ContextMenuInfo
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.RelativeLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.termux.R
import com.termux.app.activities.HelpActivity
import com.termux.app.activities.SettingsActivity
import com.termux.app.api.file.FileReceiverActivity
import com.termux.app.data.ui.AndroidUiPreferences
import com.termux.app.data.AndroidWallpaperSource
import com.termux.app.data.WallpaperSource
import com.termux.app.data.appearance.AppearanceStyling
import com.termux.app.data.snippets.SnippetStore
import com.termux.app.data.ui.UiPreferenceKeys
import com.termux.app.domain.appearance.buildPreviewLines
import com.termux.app.domain.appearance.isUsableBackgroundImage
import com.termux.app.domain.customization.KeycapStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorPayload
import com.termux.app.domain.customization.statusindicator.StatusIndicatorRules
import com.termux.app.domain.customization.keycapVisualsEnabled
import com.termux.app.domain.customization.paletteShortcutEnabled
import com.termux.app.domain.customization.resolveMargins
import com.termux.app.domain.customization.nightModeName
import com.termux.app.domain.customization.scaledExtraKeysHeight
import com.termux.app.domain.sessions.SessionActivityTracker
import com.termux.app.domain.sessions.SessionIdAllocator
import com.termux.app.terminal.applyChromeNightMode
import com.termux.app.domain.sessions.SessionOutputTracker
import com.termux.app.domain.sessions.SessionSnapshot
import com.termux.app.domain.sessions.sessionTitle
import com.termux.app.domain.sessions.FOREGROUND_LABEL_REFRESH_MS
import com.termux.app.domain.sessions.ForegroundCommandCache
import com.termux.app.domain.sessions.shouldReadForegroundLabel
import com.termux.app.domain.sessions.tabSubtitle
import com.termux.app.domain.terminal.canOpenLink
import com.termux.app.terminal.FirstRunFlow
import com.termux.app.terminal.SessionActions
import com.termux.app.terminal.StatusIndicatorRouter
import com.termux.app.terminal.SessionBarDispatchResult
import com.termux.app.terminal.ShellChromeController
import com.termux.app.terminal.dispatchSessionBarWrite
import com.termux.app.terminal.TerminalBackgroundController
import com.termux.app.terminal.TerminalBackgroundPrefs
import com.termux.app.terminal.TermuxActivityRootView
import com.termux.app.terminal.TermuxTerminalSessionActivityClient
import com.termux.app.terminal.TermuxTerminalViewClient
import com.termux.app.terminal.io.FullScreenWorkAround
import com.termux.app.terminal.io.TermuxTerminalExtraKeys
import com.termux.app.ui.ShellChromeState
import com.termux.app.ui.ShellHostActions
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.SnackbarState
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.background.TerminalBackgroundState
import com.termux.app.ui.firstrun.BootstrapStage
import com.termux.app.ui.firstrun.FirstRunState
import com.termux.app.ui.statusindicator.StatusIndicatorState
import com.termux.app.ui.installTerminalShellHost
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.palette.PaletteState
import com.termux.app.ui.palette.isPaletteShortcut
import com.termux.app.ui.search.SearchController
import com.termux.app.ui.search.SearchSession
import com.termux.app.ui.sessions.SessionRow
import com.termux.app.ui.restoreTerminalFocusAfterSearch
import com.termux.app.ui.sessions.SessionsState
import com.termux.app.ui.sessions.presentSessionsBar
import com.termux.app.ui.snippets.SnippetChipsState
import com.termux.app.ui.terminal.LinkActionState
import com.termux.app.ui.terminal.TerminalAction
import com.termux.app.ui.terminal.TerminalActionsState
import com.termux.app.ui.theme.ShellDialogTheming
import com.termux.app.ui.theme.selectionToolbarStyleRes
import com.termux.app.ui.theme.currentComponentCustomization
import com.termux.app.ui.theme.currentResolvedComponentStyles
import com.termux.app.ui.theme.shellColors
import com.termux.app.ui.theme.toNativeExtraKeysStyle
import com.termux.shared.activities.ReportActivity
import com.termux.shared.activity.ActivityUtils
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.android.PermissionUtils
import com.termux.shared.data.DataUtils
import com.termux.shared.data.IntentUtils
import com.termux.shared.interact.ShareUtils
import com.termux.shared.logger.Logger
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_ACTIVITY
import com.termux.shared.termux.TermuxUtils
import com.termux.shared.termux.crash.TermuxCrashUtils
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import com.termux.shared.termux.theme.TermuxThemeUtils
import com.termux.shared.theme.NightMode
import com.termux.shared.view.ViewUtils
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import java.util.ArrayList
import java.util.Arrays
import java.util.HashMap

/**
 * A terminal emulator activity.
 *
 *
 * See
 *  * http://www.mongrel-phones.com.au/default/how_to_make_a_local_service_and_bind_to_it_in_android
 *  * https://code.google.com/p/android/issues/detail?id=6426
 *
 * about memory leaks.
 */
class TermuxActivity : AppCompatActivity(), ServiceConnection {

    /**
     * The connection to the [TermuxService]. Requested in [.onCreate] with a call to
     * [.bindService], and obtained and stored in
     * [.onServiceConnected].
     */
    private var mTermuxService: TermuxService? = null

    /**
     * The [TerminalView] shown in  [TermuxActivity] that displays the terminal.
     */
    lateinit var mTerminalView: TerminalView
        private set

    /**
     *  The [com.termux.view.TerminalViewClient] interface implementation to allow for communication between
     *  [TerminalView] and [TermuxActivity].
     */
    private var mTermuxTerminalViewClient: TermuxTerminalViewClient? = null

    /**
     *  The [com.termux.terminal.TerminalSessionClient] interface implementation to allow for communication between
     *  [TerminalSession] and [TermuxActivity].
     */
    private var mTermuxTerminalSessionActivityClient: TermuxTerminalSessionActivityClient? = null

    /**
     * Termux app shared preferences manager.
     */
    private lateinit var mPreferences: TermuxAppSharedPreferences

    /**
     * Termux app SharedProperties loaded from termux.properties
     */
    private lateinit var mProperties: TermuxAppSharedProperties

    /**
     * The root view of the [TermuxActivity].
     */
    private lateinit var mTermuxActivityRootView: TermuxActivityRootView

    /**
     * The space at the bottom of [TermuxActivityRootView] of the [TermuxActivity].
     */
    private var mTermuxActivityBottomSpaceView: View? = null

    /**
     * The terminal extra keys view: the first key grid, and the primary one for the rest of the
     * activity ([TermuxTerminalViewClient.readExtraKeysSpecialButton] reads
     * modifier state through it; both grids share one state map, see [ShellChromeController]).
     */
    private var mShellChromeController: ShellChromeController? = null

    /**
     * The second key grid, which renders its own `extra-keys-page2` layout. It stays composed next
     * to the page-one grid while the bar is up, so both views are alive at the same time.
     */

    /**
     * The modifier (CTRL/ALT/SHIFT/FN) state map shared by both key grids, so a modifier toggled on
     * one page applies on the other. Created from the first grid to be inflated and handed to every
     * grid after that; `ExtraKeysView.reload()` only clears the buttons of the instance it
     * runs on, so the two grids can share it.
     */

    /**
     * The client for the [.mExtraKeysView].
     */
    private var mTermuxTerminalExtraKeys: TermuxTerminalExtraKeys? = null

    /**
     * The Compose-observable snapshot of the sessions shown in the top sessions bar.
     */
    private var mSessionsState: SessionsState? = null

    /**
     * Assigns each live [TerminalSession] the stable id shown by the Compose sessions bar.
     * TerminalSession objects do not change identity across list mutations or title refreshes, so
     * the id stays stable for the lifetime of a session and the bar's LazyRow keys never shift.
     * Ids are never reused within an activity lifetime.
     */
    private val mSessionIds = SessionIdAllocator()

    /** Stable-id marks for sessions that produced output while they were not the active tab. */
    private val mSessionOutputTracker = SessionOutputTracker()

    /** Recent terminal output per session, used for the busy status icon. */
    private val mSessionActivityTracker = SessionActivityTracker()

    /**
     * The foreground-command label last computed for a session, keyed by its stable id and the pid it
     * was computed for. The `/proc` read runs off the main thread, so the bar renders from this cache
     * and re-renders when a label arrives.
     */
    private val mSessionLabels: MutableMap<Int, Pair<Int, String?>> = HashMap()
    private val mSessionLabelRequests: MutableSet<Int> = HashSet()

    /** When the label in [mSessionLabels] was read, on the elapsed-realtime clock. */
    private val mSessionLabelReadAt: MutableMap<Int, Long> = HashMap()

    /**
     * Whether the bootstrap prefix looks installed. The check lists a directory, so it is cached and
     * refreshed off the frame path instead of running on every sessions-bar refresh.
     */
    private var mBootstrapInstalled = true
    private var mBootstrapCheckInFlight = false

    /** Last foreground-command read per process; the tab bar refreshes faster than `/proc` changes. */
    private val mForegroundCommands = ForegroundCommandCache(clock = { SystemClock.elapsedRealtime() })

    /**
     * Reverse map from the stable session id back to its session, rebuilt on every refresh.
     */
    private val mSessionsById: MutableMap<Int, TermuxSession> = HashMap()

    /**
     * Compose-observable snackbar requests shown by the shell host.
     */
    private var mSnackbarState: SnackbarState? = null

    /**
     * Compose-observable terminal background picture (null = solid background colour).
     */

    /**
     * Compose-observable transparency of the shell chrome bars (sessions tab bar, extra-keys bar).
     */
    private var mShellChromeState: ShellChromeState? = null

    /** Compose-observable session status indicator events shown by the shell overlay. */
    private var mStatusIndicatorState: StatusIndicatorState? = null
    private var mLastOrientation: Int = Configuration.ORIENTATION_UNDEFINED

    /** Routes session status indicator events into [showStatusIndicator]. */
    private val mStatusIndicatorRouter = StatusIndicatorRouter { event, session ->
        showStatusIndicator(event, session)
    }

    /**
     * Source of wallpaper and custom background bitmaps.
     */
    private lateinit var mWallpaperSource: WallpaperSource

    /**
     * Loads the terminal background picture and owns the in-flight decode state.
     */
    private var mTerminalBackgroundController: TerminalBackgroundController? = null

    /**
     * Drives the first-run overlay (overlay visibility + install progress).
     */
    private var mFirstRunFlow: FirstRunFlow? = null

    /** Visibility state of the first-run onboarding overlay, read when gating session events. */
    private var mFirstRunState: FirstRunState? = null

    /** State of the command palette overlay; owned here so its shortcut can open it from a key event. */
    private var mPaletteState: PaletteState? = null

    /** State holding snippets for palette/session-bar actions, reloaded when the snippet editor closes. */
    private var mSnippetChipsState: SnippetChipsState? = null

    /** The link action sheet, shown when a tapped link asks the user what to do with it. */
    private var mLinkActionState: LinkActionState? = null

    /** The terminal More menu, replacing the platform context menu. */
    private var mTerminalActionsState: TerminalActionsState? = null
    private var mUiPreferences: AndroidUiPreferences? = null
    private var mSnippetStore: SnippetStore? = null

    /**
     * Whether the first session to be created after the bootstrap install should be a failsafe session.
     */
    private var mLaunchFailsafe = false

    /**
     * The extra-keys preset last applied to the first key grid, used to detect Settings changes on
     * resume.
     */

    /**
     * The second extra-keys page's preset last applied to the second key grid, used to detect
     * Settings changes on resume.
     */

    /**
     * The appearance revision last applied to the terminal, used to detect an appearance change made
     * while this activity was not visible (from the Style screen or Settings) on resume.
     */
    private var mAppliedAppearanceRevision = 0L

    /**
     * The action to run if the user presses undo on the current snackbar, or `null`.
     */
    private var mSnackbarUndoAction: Runnable? = null

    /** Find-bar state; Compose observes it through [SearchSession.state]. */
    private lateinit var mSearchSession: SearchSession

    private val mSearchController = object : SearchController {
        private val screen get() = getCurrentSession()?.emulator?.screen

        override fun search(query: String, ignoreCase: Boolean, useRegex: Boolean, wholeWord: Boolean) =
            screen?.search(query, ignoreCase, useRegex, wholeWord) ?: emptyList()

        override fun validateRegex(query: String): String? = screen?.validateSearchRegex(query)

        override fun applyHighlights(matches: List<com.termux.terminal.SearchMatch>, activeIndex: Int) {
            if (this@TermuxActivity::mTerminalView.isInitialized) {
                mTerminalView.setSearchHighlights(matches, activeIndex)
            }
        }

        override fun clearHighlights() {
            if (this@TermuxActivity::mTerminalView.isInitialized) mTerminalView.clearSearchHighlights()
        }

        override fun scrollTo(match: com.termux.terminal.SearchMatch) {
            if (this@TermuxActivity::mTerminalView.isInitialized) mTerminalView.scrollToSearchMatch(match)
        }
    }

    /** Closes the find bar on a session change and returns focus to the terminal. */
    fun closeSearchIfOpen() {
        if (!this::mSearchSession.isInitialized || !mSearchSession.state.visible) return
        mSearchSession.close()
        if (this::mTerminalView.isInitialized) restoreTerminalFocusAfterSearch(mTerminalView)
    }

    private val mShellHostCallbacks: ShellHostCallbacks = ShellHostActions(object : ShellHostActions.Host {
        override fun closeSearchIfOpen() = this@TermuxActivity.closeSearchIfOpen()
        override fun selectSession(id: Int) = selectSessionById(id)
        override fun renameSession(id: Int) = renameSessionById(id)
        override fun closeSession(id: Int) = closeSessionById(id)
        override fun moveSession(id: Int, toIndex: Int) = moveSessionById(id, toIndex)
        override fun addNewSession(): TerminalSession? {
            return mTermuxTerminalSessionActivityClient?.addNewSession(false, null)
        }
        override fun showNewFloatSession() {
            getTermuxService()?.getFloatController()?.showNewSession()
        }
        override fun currentSession(): TerminalSession? = getCurrentSession()
        override fun postDelayed(delayMs: Long, action: Runnable) {
            Handler(Looper.getMainLooper()).postDelayed(action, delayMs)
        }
        override fun writeToSession(session: TerminalSession, text: String) = session.write(text)
        override fun openPalette() {
            mPaletteState?.open()
        }
        override fun handleSessionBarAction(action: SessionBarAction) {
            val session = getCurrentSession()
            val result = dispatchSessionBarWrite(
                action = action,
                snippets = mSnippetChipsState?.items.orEmpty(),
                hasRunningSession = session?.isRunning() == true,
            ) { session?.write(it) }
            when (result) {
                SessionBarDispatchResult.MissingSnippet ->
                    mSnackbarState?.post(getString(R.string.session_bar_snippet_missing))
                SessionBarDispatchResult.NoRunningSession ->
                    mSnackbarState?.post(getString(R.string.session_bar_no_running_session))
                SessionBarDispatchResult.Written,
                SessionBarDispatchResult.NotCustomAction,
                -> Unit
            }
        }
        override fun openAppearance() = launchAppearanceScreen()
        override fun openSettings() {
            ActivityUtils.startActivity(this@TermuxActivity, Intent(this@TermuxActivity, SettingsActivity::class.java))
        }
        override fun toggleKeys() = toggleTerminalToolbar()
        override fun pasteFromClipboard() {
            mTermuxTerminalSessionActivityClient?.onPasteTextFromClipboard(getCurrentSession())
        }
        override fun openSearch() {
            // Hand the IME to the find field: the platform terminal view must stop being
            // focusable, not merely call clearFocus(), or key events keep landing there.
            mTerminalView.clearFocus()
            mTerminalView.isFocusable = false
            mTerminalView.isFocusableInTouchMode = false
            val shellHost = findViewById<ComposeView>(R.id.terminal_shell_host)
            shellHost.isFocusable = true
            shellHost.isFocusableInTouchMode = true
            shellHost.requestFocus()
            mSearchSession.open()
        }
        override fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView) {
            if (page == ExtraKeysState.PAGE_KEYS_2) setExtraKeysView2(view) else setExtraKeysView(view)

            val extraKeys = mTermuxTerminalExtraKeys ?: return
            view.setExtraKeysViewClient(extraKeys)
            val layout = customizationLayout()
            val keycapStyle = layout?.keycapStyle ?: KeycapStyle.FLAT
            mShellChromeController?.applyStyling(
                buttonTextAllCaps = mProperties.shouldExtraKeysTextBeAllCaps(),
                keycapVisuals = keycapVisualsEnabled(keycapStyle),
                keycapStyle = keycapStyleConstant(keycapStyle),
                extraKeysStyle = currentNativeExtraKeysStyle(),
            )
            mAppliedComponentCustomization = currentComponentCustomization()
            view.setSpecialButtons(mShellChromeController?.specialButtonsFor(view) ?: view.getDefaultSpecialButtons(view))
            view.reload(extraKeysInfoForPage(page), scaledExtraKeysHeight(mTerminalToolbarDefaultHeight.toInt(), layout?.extraKeysScalePercent ?: 100).toFloat())

            // Applied once, only while the bar is shown, matching the old toolbar behaviour.
            if (!mFullScreenWorkAroundApplied && mProperties.isUsingFullScreen() && mProperties.isUsingFullScreenWorkAround()) {
                mFullScreenWorkAroundApplied = true
                FullScreenWorkAround.apply(this@TermuxActivity)
            }
        }
        override fun onExtraKeysViewReleased(page: Int) {
            if (page == ExtraKeysState.PAGE_KEYS_2) setExtraKeysView2(null) else setExtraKeysView(null)
        }
        override fun sendExtraKeysText(session: TerminalSession, text: String) {
            if (session.isRunning()) {
                session.write(if (text.isEmpty()) "\r" else text)
            } else {
                mTermuxTerminalSessionActivityClient?.removeFinishedSession(session)
            }
        }
        override fun runSnackbarUndo() {
            val undoAction = mSnackbarUndoAction
            if (undoAction != null) {
                undoAction.run()
                mSnackbarUndoAction = null
            }
        }
        override fun openUrl(url: String) = ShareUtils.openUrl(this@TermuxActivity, url)
        override fun copyUrl(url: String) {
            ShareUtils.copyTextToClipboard(
                this@TermuxActivity, url, getString(R.string.link_action_copied),
            )
        }
        override fun shareUrl(url: String) {
            ShareUtils.shareText(this@TermuxActivity, getString(R.string.title_share_link), url)
        }
        override fun startFirstRunInstall() = startFirstRunBootstrapInstall()
        override fun cancelFirstRunInstall() {
            mFirstRunFlow?.cancelInstall()
        }
        override fun skipFirstRun() {
            // The explicit escape from the forced install: a failsafe session is the same recovery
            // path the launcher shortcut uses. A reopened overlay already has a session, so closing
            // it must not add a second one. The missing-bootstrap banner remains the way back in.
            mFirstRunFlow?.hide()
            if (mTermuxService?.isTermuxSessionsEmpty() != false) {
                mLaunchFailsafe = true
                addSessionAfterBootstrap()
            }
        }
    })

    /**
     * The [TermuxActivity] broadcast receiver for various things like terminal style configuration changes.
     */
    private val mTermuxActivityBroadcastReceiver = TermuxActivityBroadcastReceiver()

    /**
     * The last toast shown, used cancel current toast before showing new in [.showToast].
     */
    private var mLastToast: Toast? = null

    /**
     * If between onResume() and onStop(). Note that only one session is in the foreground of the terminal view at the
     * time, so if the session causing a change is not in the foreground it should probably be treated as background.
     */
    private var mIsVisible = false

    /**
     * If onResume() was called after onCreate().
     */
    private var mIsOnResumeAfterOnCreate = false

    /**
     * If activity was restarted like due to call to [.recreate] after receiving
     * [TERMUX_ACTIVITY.ACTION_RELOAD_STYLE], system dark night mode was changed or activity
     * was killed by android.
     */
    private var mIsActivityRecreated = false

    /**
     * The [TermuxActivity] is in an invalid state and must not be run.
     */
    private var mIsInvalidState = false

    private var mNavBarHeight = 0

    private var mTerminalToolbarDefaultHeight = 0f

    /** Last layout values pushed into the extra-keys views, so onResume does not reload every time. */
    private var mAppliedLayoutSettings: LayoutSettings? = null

    /** Last component customization applied to the extra-keys views, so onResume picks up Studio saves. */
    private var mAppliedComponentCustomization: ComponentCustomization? = null

    /**
     * The Compose-observable state of the bottom extra-keys bar.
     */
    private var mExtraKeysState: ExtraKeysState? = null

    /**
     * Whether the fullscreen soft-keyboard workaround has already been applied.
     */
    private var mFullScreenWorkAroundApplied = false

    override fun onCreate(savedInstanceState: Bundle?) {
        Logger.logDebug(LOG_TAG, "onCreate")
        mIsOnResumeAfterOnCreate = true

        if (savedInstanceState != null)
            mIsActivityRecreated = savedInstanceState.getBoolean(ARG_ACTIVITY_RECREATED, false)

        // Delete ReportInfo serialized object files from cache older than 14 days
        ReportActivity.deleteReportInfoFilesOlderThanXDays(this, 14, false)

        // Load Termux app SharedProperties from disk
        mProperties = TermuxAppSharedProperties.getProperties()
        reloadProperties()

        setActivityTheme()

        super.onCreate(savedInstanceState)
        registerBackHandling()

        setContentView(R.layout.activity_termux)

        // Load termux shared preferences
        // This will also fail if TermuxConstants.TERMUX_PACKAGE_NAME does not equal applicationId
        mPreferences = TermuxAppSharedPreferences.build(this, true) ?: run {
            // An AlertDialog should have shown to kill the app, so we don't continue running activity code
            mIsInvalidState = true
            return
        }

        setMargins()

        mTermuxActivityRootView = findViewById(R.id.activity_termux_root_view)
        mTermuxActivityRootView.setActivity(this)
        mTermuxActivityBottomSpaceView = findViewById(R.id.activity_termux_bottom_space_view)
        mTermuxActivityRootView.setOnApplyWindowInsetsListener(TermuxActivityRootView.WindowInsetsListener())

        val content: View = findViewById(android.R.id.content)
        content.setOnApplyWindowInsetsListener { v, insets ->
            mNavBarHeight = WindowInsetsCompat.toWindowInsetsCompat(insets)
                .getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            insets
        }

        if (mProperties.isUsingFullScreen()) {
            WindowCompat.getInsetsController(window, window.decorView)
                .hide(WindowInsetsCompat.Type.statusBars())
        }

        setTermuxTerminalViewAndClients(savedInstanceState)

        registerForContextMenu(mTerminalView)

        FileReceiverActivity.updateFileReceiverActivityComponentsState(this)

        val serviceIntent = Intent(this, TermuxService::class.java)
        try {
            // Start the [TermuxService] and make it run regardless of who is bound to it
            startService(serviceIntent)

            // Attempt to bind to the service, this will call the [.onServiceConnected]
            // callback if it succeeds.
            if (!bindService(serviceIntent, this, 0))
                throw RuntimeException("bindService() failed")
        } catch (e: Exception) {
            // The code above may already have started the service. With no activity left to unbind
            // it, it would keep a foreground notification until the user killed the app.
            stopService(serviceIntent)
            Logger.logStackTraceWithMessage(LOG_TAG, "TermuxActivity failed to start TermuxService", e)
            Logger.showToast(
                this,
                getString(
                    if (e.message?.contains("app is in background") == true)
                        R.string.error_termux_service_start_failed_bg
                    else
                        R.string.error_termux_service_start_failed_general,
                ),
                true,
            )
            mIsInvalidState = true
            return
        }

        // Send the [TermuxConstants.BROADCAST_TERMUX_OPENED] broadcast to notify apps that Termux
        // app has been opened.
        TermuxUtils.sendTermuxOpenedBroadcast(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.orientation != mLastOrientation) {
            mLastOrientation = newConfig.orientation
            // A transient indicator belongs to the orientation it was raised in; its timer and card
            // must not survive a rotation or follow the old anchor into the new geometry.
            mStatusIndicatorState?.clear()
        }
    }

    override fun onStart() {
        super.onStart()

        Logger.logDebug(LOG_TAG, "onStart")

        if (mIsInvalidState) return

        mIsVisible = true

        mTermuxTerminalSessionActivityClient?.onStart()

        mTermuxTerminalViewClient?.onStart()

        if (mPreferences.isTerminalMarginAdjustmentEnabled())
            addTermuxActivityRootViewGlobalLayoutListener()

        registerTermuxActivityBroadcastReceiver()
    }

    override fun onResume() {
        super.onResume()

        Logger.logVerbose(LOG_TAG, "onResume")

        if (mIsInvalidState) return

        mTermuxTerminalSessionActivityClient?.onResume()

        mTermuxTerminalViewClient?.onResume()

        // Refresh the terminal background (e.g. the user changed it in Settings or the system
        // wallpaper changed while we were in the background). Wallpaper changes can occur while
        // the activity is stopped and its broadcast receiver is unregistered, so force a reload.
        syncTerminalBackground(shouldUseWallpaperTerminalBackground())

        // Pick up an interface-transparency change made in Settings.
        syncInterfaceTransparency()

        // Pick up the extra-keys chevron switch made in Settings.
        mExtraKeysState?.handleVisible = mPreferences.shouldShowExtraKeysHandle()

        // Pick up snippets saved in the snippet editor.
        refreshSnippetChips()

        // Pick up component customization (extra-key layouts/styles) saved in Studio while stopped.
        applyComponentCustomizationIfChanged()

        // Pick up layout edits made in the Appearance screen while this activity was stopped.
        setMargins()
        applyCustomLayoutIfChanged()

        // Apply an extra-keys preset change made in Settings, for either key grid. A custom
        // extra-keys / extra-keys-page2 property in the properties file keeps winning over presets
        // (see TermuxTerminalExtraKeys.setExtraKeys()).
        val extraKeysPreset = mPreferences.getExtraKeysPreset()
        val extraKeysPage2Preset = mPreferences.getExtraKeysPage2Preset()
        if (mShellChromeController?.presetChanged(extraKeysPreset, extraKeysPage2Preset) == true) {
            reloadProperties()
            mTermuxTerminalExtraKeys?.let {
                it.reloadExtraKeys()
                reloadExtraKeysViews()
                updateExtraKeysBar()
            }
        }

        // Apply an appearance change made while this activity was not visible (from the Style screen
        // or Settings). The ACTION_RELOAD_STYLE broadcast is dropped while the activity is stopped, so
        // the stored appearance revision is the reliable signal.
        if (AppearanceStyling.hasChanged(this, mAppliedAppearanceRevision)) {
            mAppliedAppearanceRevision = AppearanceStyling.revision(this)
            (application as? TermuxApplication)?.customizationRepository?.refreshTerminalColors()
            reloadActivityStyling(false)
        }

        // Check if a crash happened on last run of the app or if a plugin crashed and show a
        // notification with the crash details if it did
        TermuxCrashUtils.notifyAppCrashFromCrashLogFile(this, LOG_TAG)

        mIsOnResumeAfterOnCreate = false
    }

    override fun onStop() {
        super.onStop()

        Logger.logDebug(LOG_TAG, "onStop")

        if (mIsInvalidState) return

        mIsVisible = false

        mTermuxTerminalSessionActivityClient?.onStop()

        mTermuxTerminalViewClient?.onStop()

        removeTermuxActivityRootViewGlobalLayoutListener()

        unregisterTermuxActivityBroadcastReceiver()
    }

    override fun onDestroy() {
        super.onDestroy()

        Logger.logDebug(LOG_TAG, "onDestroy")

        if (mIsInvalidState) return

        TermuxInstaller.detach(this)

        val service = mTermuxService
        if (service != null) {
            // Do not leave service and session clients with references to activity.
            service.unsetTermuxTerminalSessionClient()
            mTermuxService = null
        }

        try {
            unbindService(this)
        } catch (e: Exception) {
            // ignore.
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        Logger.logVerbose(LOG_TAG, "onSaveInstanceState")

        super.onSaveInstanceState(outState)
        saveTerminalToolbarTextInput(outState)
        outState.putBoolean(ARG_ACTIVITY_RECREATED, true)
    }


    /**
     * Part of the [ServiceConnection] interface. The service is bound with
     * [.bindService] in [.onCreate] which will cause a call to this
     * callback method.
     */
    override fun onServiceConnected(componentName: ComponentName?, service: IBinder) {
        Logger.logDebug(LOG_TAG, "onServiceConnected")

        val termuxService = (service as TermuxService.LocalBinder).service
        mTermuxService = termuxService

        refreshSessionsBar()

        val startedIntent = intent
        setIntent(null)

        val installInFlight = TermuxInstaller.isBootstrapInstalling()
        if (mIsVisible && installInFlight) {
            // Reattaching after recreation: show the overlay with the running install's stage.
            mFirstRunFlow?.show()
            mFirstRunFlow?.beginInstall()
        }

        if (termuxService.isTermuxSessionsEmpty()) {
            if (mIsVisible) {
                mLaunchFailsafe = startedIntent?.extras?.getBoolean(TERMUX_ACTIVITY.EXTRA_FAILSAFE_SESSION, false) ?: false

                if (installInFlight) {
                    // The overlay already reattached to the running install above.
                } else if (TermuxInstaller.isBootstrapInstalled()) {
                    // Existing install: start a session straight away (setupBootstrapIfNeeded
                    // returns immediately when the prefix is present).
                    TermuxInstaller.setupBootstrapIfNeeded(this) { addSessionAfterBootstrap() }
                } else {
                    // First run: show the onboarding overlay instead of dropping straight into the
                    // bootstrap install dialog. The overlay's Install action calls
                    // startFirstRunBootstrapInstall().
                    mFirstRunFlow?.show()
                    requestStoragePermission(false)
                }
            } else {
                // The service connected while not in foreground - just bail out. Stop it first,
                // otherwise the service started in onCreate() would keep running with no activity.
                stopService(Intent(this, TermuxService::class.java))
                finishActivityIfNotFinishing()
            }
        } else {
            // If termux was started from launcher "New session" shortcut and activity is recreated,
            // then the original intent will be re-delivered, resulting in a new session being re-added
            // each time.
            if (!mIsActivityRecreated && startedIntent != null && Intent.ACTION_RUN == startedIntent.action) {
                // Android 7.1 app shortcut from res/xml/shortcuts.xml.
                val isFailSafe = startedIntent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_FAILSAFE_SESSION, false)
                mTermuxTerminalSessionActivityClient!!.addNewSession(isFailSafe, null)
            } else {
                mTermuxTerminalSessionActivityClient!!.setCurrentSession(
                    mTermuxTerminalSessionActivityClient!!.getCurrentStoredSessionOrLast(),
                )
            }
        }

        // Update the [TerminalSession] and [TerminalEmulator] clients.
        termuxService.setTermuxTerminalSessionClient(mTermuxTerminalSessionActivityClient!!)
    }

    /** Adds the first session once the bootstrap install has finished. */
    private fun addSessionAfterBootstrap() {
        if (mTermuxService == null) return // Activity might have been destroyed.
        try {
            // Failsafe is a one-shot launcher mode; a later install success must not inherit it.
            val isFailSafe = mLaunchFailsafe
            mLaunchFailsafe = false
            mTermuxTerminalSessionActivityClient!!.addNewSession(isFailSafe, null)
        } catch (e: WindowManager.BadTokenException) {
            // Activity finished - ignore.
        }
    }

    /**
     * Adds a working session after a successful install unless one already exists. A user who
     * skipped onboarding and installed later from the missing-bootstrap banner still has only the
     * limited failsafe session, so a fresh normal session opens and becomes current.
     */
    private fun addSessionAfterBootstrapIfNeeded() {
        mBootstrapInstalled = true
        mSessionsState?.bootstrapInstalled = true
        val sessions = mTermuxService?.getTermuxSessions() ?: return
        if (sessions.any { !it.executionCommand.isFailsafe }) return
        addSessionAfterBootstrap()
    }

    /**
     * `singleTask` delivers a second launcher-shortcut launch here, not to
     * [onServiceConnected]. Consume it instead of dropping the request.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val client = mTermuxTerminalSessionActivityClient
        if (Intent.ACTION_RUN == intent.action && client != null && mTermuxService != null) {
            val isFailSafe = intent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_FAILSAFE_SESSION, false)
            if (client.addNewSession(isFailSafe, null) != null) return
        }
        // Not yet connected, or the session could not be added: let onServiceConnected retry it.
        setIntent(intent)
    }

    /** Starts the bootstrap install from the first-run overlay or the missing-bootstrap banner. */
    fun startFirstRunBootstrapInstall() {
        mFirstRunFlow?.show()
        mFirstRunFlow?.beginInstall()
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        Logger.logDebug(LOG_TAG, "onServiceDisconnected")

        // Respect being stopped from the [TermuxService] notification action.
        finishActivityIfNotFinishing()
    }


    private fun reloadProperties() {
        mProperties.loadTermuxPropertiesFromDisk()

        mTermuxTerminalViewClient?.onReloadProperties()
    }


    private fun setActivityTheme() {
        // The customization store owns the chrome brightness after the night-mode migration.
        // termux.properties is only the seed, so do not re-read it here.
        val mode = (application as? TermuxApplication)?.customizationRepository
            ?.state?.value?.chrome?.mode
        if (mode != null) {
            TermuxThemeUtils.setAppNightMode(mode.nightModeName())
        }

        // Set activity night mode. If NightMode.SYSTEM is set, then android will automatically
        // trigger recreation of activity when uiMode/dark mode configuration is changed so that
        // day or night theme takes affect.
        AppCompatActivityUtils.setNightMode(this, NightMode.getAppNightMode().getName(), true)

        // The floating selection toolbar has no runtime colour hook: pick its static style from the
        // resolved shell brightness before any view is created.
        theme.applyStyle(selectionToolbarStyleRes(shellColors(this).background), true)
    }

    private fun setMargins() {
        val relativeLayout: RelativeLayout = findViewById(R.id.activity_termux_root_relative_layout)
        // The terminal margin is applied to the terminal area inside the Compose shell (see
        // ShellHost), not to the shell itself. Insetting the shell would expose a strip of the decor
        // background - which TermuxTerminalSessionActivityClient sets to the terminal background
        // colour - above the sessions bar and below the extra-keys bar, i.e. a thin line of the
        // terminal colour over the chrome.
        ViewUtils.setLayoutMarginsInDp(relativeLayout, 0, 0, 0, 0)
        val layout = customizationLayout()
        val (horizontal, vertical) = if (layout == null) {
            mProperties.getTerminalMarginHorizontal() to mProperties.getTerminalMarginVertical()
        } else {
            resolveMargins(
                layout,
                mProperties.getTerminalMarginHorizontal(),
                mProperties.getTerminalMarginVertical(),
            )
        }
        mShellChromeState?.updateTerminalMargins(horizontal, vertical)
    }


    fun addTermuxActivityRootViewGlobalLayoutListener() {
        getTermuxActivityRootView().viewTreeObserver.addOnGlobalLayoutListener(getTermuxActivityRootView())
    }

    fun removeTermuxActivityRootViewGlobalLayoutListener() {
        if (this::mTermuxActivityRootView.isInitialized)
            getTermuxActivityRootView().viewTreeObserver.removeOnGlobalLayoutListener(getTermuxActivityRootView())
    }


    // view_terminal is the root of the terminal host, so there is no parent to inflate into.
    @android.annotation.SuppressLint("InflateParams")
    private fun setTermuxTerminalViewAndClients(savedInstanceState: Bundle?) {
        // Set termux terminal view and session clients
        val sessionActivityClient = TermuxTerminalSessionActivityClient(this)
        val viewClient = TermuxTerminalViewClient(this, sessionActivityClient)
        mTermuxTerminalSessionActivityClient = sessionActivityClient
        mTermuxTerminalViewClient = viewClient

        // Set termux terminal view
        mTerminalView = layoutInflater.inflate(R.layout.view_terminal, null) as TerminalView
        mTerminalView.setTerminalViewClient(viewClient)

        // Set the extra-keys client. It is created before the Compose shell is installed because the
        // shell's extra-keys bar calls back into it as soon as its first frame is composed.
        mTermuxTerminalExtraKeys = TermuxTerminalExtraKeys(
            this, mTerminalView,
            viewClient, sessionActivityClient,
        )

        mAppliedAppearanceRevision = AppearanceStyling.revision(this)
        (application as? TermuxApplication)?.customizationRepository?.refreshTerminalColors()

        // Base height of a single extra-key row, in pixels. The total grid height scales with the
        // number of rows and the terminal-toolbar height scale factor (see updateExtraKeysBar).
        mTerminalToolbarDefaultHeight = resources.getDimensionPixelSize(R.dimen.terminal_toolbar_extra_keys_row_height).toFloat()

        // Host the terminal and the extra-keys bar through the Compose shell. The terminal view is
        // the single leaf Android view inside the Compose tree.
        val sessionsState = SessionsState()
        mSessionsState = sessionsState
        val extraKeysState = ExtraKeysState()
        mExtraKeysState = extraKeysState
        extraKeysState.visible = mPreferences.shouldShowTerminalToolbar()
        extraKeysState.handleVisible = mPreferences.shouldShowExtraKeysHandle()
        updateExtraKeysBar()

        val snackbarState = SnackbarState()
        mSnackbarState = snackbarState
        val terminalBackgroundState = TerminalBackgroundState()
        val shellChromeState = ShellChromeState()
        mShellChromeState = shellChromeState
        val statusIndicatorState = StatusIndicatorState()
        mStatusIndicatorState = statusIndicatorState
        mLastOrientation = resources.configuration.orientation
        mShellChromeController = ShellChromeController(shellChromeState) {
            if (this::mPreferences.isInitialized) mPreferences.getInterfaceTransparency() else 0
        }.apply {
            // Seed the presets before the first onResume comparison, or every start reloads the grids.
            markPresetsApplied(
                mPreferences.getExtraKeysPreset(),
                mPreferences.getExtraKeysPage2Preset(),
            )
        }
        mAppliedComponentCustomization = currentComponentCustomization()
        mWallpaperSource = AndroidWallpaperSource(this)
        mTerminalBackgroundController = TerminalBackgroundController(
            scope = lifecycleScope,
            state = terminalBackgroundState,
            prefs = { terminalBackgroundPrefs() },
            loader = { wallpaperMode, blur ->
                mWallpaperSource.downscaleForBlur(
                    if (wallpaperMode) mWallpaperSource.systemWallpaper() else mWallpaperSource.customImage(mPreferences.getTerminalBackgroundImagePath()), blur,
                )
            },
            isDestroyed = { isDestroyed },
        )
        // The shell chrome state now exists, so the terminal margins (read in setMargins()) can be
        // pushed into the Compose shell. The earlier setMargins() call in onCreate() only zeroed the
        // layout margins, because this state did not exist yet.
        setMargins()
        syncInterfaceTransparency()
        val firstRunState = FirstRunState()
        mFirstRunState = firstRunState
        mFirstRunFlow = FirstRunFlow(
            firstRunState,
            { onStage, onDone, onFailed, onCancelled ->
                TermuxInstaller.setupBootstrapIfNeeded(
                    this,
                    object : TermuxInstaller.BootstrapProgressListener {
                        override fun onStage(stage: BootstrapStage) {
                            runOnUiThread { onStage(stage) }
                        }

                        override fun onFailure(reason: String?) {
                            // Without this the overlay would keep showing progress after the installer gave up.
                            runOnUiThread { onFailed(reason) }
                        }

                        override fun onCancelled() {
                            runOnUiThread { onCancelled() }
                        }
                    },
                    Runnable { onDone() },
                    // The Compose overlay owns progress and error UI on this path.
                    false,
                )
            },
            ::addSessionAfterBootstrapIfNeeded,
            { TermuxInstaller.cancelBootstrapInstall() },
        )
        // Only a cold start shows the intro; rotation and process restore go straight to the shell.
        shellChromeState.splashVisible = savedInstanceState == null
        val paletteState = PaletteState()
        mPaletteState = paletteState
        val uiPreferences = AndroidUiPreferences(this)
        mUiPreferences = uiPreferences
        mSnippetStore = SnippetStore(uiPreferences)
        val snippetChipsState = SnippetChipsState()
        mSnippetChipsState = snippetChipsState
        val linkActionState = LinkActionState()
        mLinkActionState = linkActionState
        val terminalActionsState = TerminalActionsState()
        mTerminalActionsState = terminalActionsState
        refreshSnippetChips()

        val savedTextInput = savedInstanceState?.getString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT)

        mSearchSession = SearchSession(mSearchController, lifecycleScope, debounceMs = 150)
        val terminalShellHost: ComposeView = findViewById(R.id.terminal_shell_host)
        installTerminalShellHost(
            terminalShellHost, mTerminalView, sessionsState,
            extraKeysState, snackbarState, terminalBackgroundState, shellChromeState, firstRunState,
            paletteState, snippetChipsState, linkActionState, savedTextInput, mShellHostCallbacks,
            mSearchSession, terminalActionsState, statusIndicatorState,
        )

        mTermuxTerminalViewClient?.onCreate()

        mTermuxTerminalSessionActivityClient?.onCreate()
    }

    /** Reloads snippets from the store for the command palette and session-bar actions. */
    private fun refreshSnippetChips() {
        val chipsState = mSnippetChipsState ?: return
        val snippetStore = mSnippetStore ?: return
        val uiPreferences = mUiPreferences ?: return
        chipsState.items = snippetStore.load()
    }

    /**
     * Rebuilds the top sessions bar snapshot from the service session list and the currently
     * attached session. Called on service connect and whenever the session list or titles change.
     */
    fun refreshSessionsBar() {
        refreshBootstrapInstalled()
        val sessionsState = mSessionsState ?: return
        sessionsState.bootstrapInstalled = mBootstrapInstalled

        val sessions = mTermuxService?.getTermuxSessions()
        val currentSession = getCurrentSession()

        // Sessions removed by the service (plugin exit, auto-close) never pass through
        // removeFinishedSession, so prune any id whose session is no longer in the list.
        val liveSessions = sessions?.mapNotNull { it.getTerminalSession() }?.toSet().orEmpty()
        if (mSessionsById.isNotEmpty()) {
            val stale = mSessionsById.filterValues { it.getTerminalSession() !in liveSessions }
            for ((id, termuxSession) in stale) {
                mSessionsById.remove(id)
                mSessionLabels.remove(id)
                mSessionLabelRequests.remove(id)
                mSessionLabelReadAt.remove(id)
                mSessionOutputTracker.remove(id)
                mSessionActivityTracker.remove(id)
                termuxSession.getTerminalSession()?.let { mSessionIds.forget(it) }
            }
        }

        mSessionsById.clear()
        if (sessions == null) {
            val model = presentSessionsBar(
                emptyList(), mBootstrapInstalled, mSessionOutputTracker.unseen(),
            )
            sessionsState.starterCommands = model.starterCommands
            sessionsState.sessions = model.items
            return
        }

        val rows = ArrayList<SessionRow>()

        for (i in sessions.indices) {
            val termuxSession = sessions[i]
            val terminalSession: TerminalSession? = termuxSession.getTerminalSession()
            if (terminalSession == null) continue

            val stableId = mSessionIds.idFor(terminalSession)
            mSessionsById[stableId] = termuxSession
            val isActive = terminalSession === currentSession

            val running = terminalSession.isRunning()
            val labelPid = if (running) terminalSession.getPid() else 0
            val cached = mSessionLabels[stableId]
            val foregroundCommand = if (cached != null && cached.first == labelPid) cached.second else null
            val now = SystemClock.elapsedRealtime()
            val readAt = mSessionLabelReadAt[stableId]
            val stale = shouldReadForegroundLabel(cached, labelPid, readAt, now)
            if (stale && mSessionLabelRequests.add(stableId)) {
                // `/proc/<pid>/stat` is file I/O; never read it on the frame path.
                lifecycleScope.launch {
                    val label = try {
                        withContext(Dispatchers.IO) { mForegroundCommands.command(labelPid) }
                    } finally {
                        mSessionLabelRequests.remove(stableId)
                    }
                    if (isDestroyed || !mSessionsById.containsKey(stableId)) return@launch
                    mSessionLabelReadAt[stableId] = SystemClock.elapsedRealtime()
                    val previous = mSessionLabels[stableId]
                    mSessionLabels[stableId] = labelPid to label
                    // Only a changed label needs a repaint; a timed re-read of the same command
                    // must not make the bar refresh itself forever.
                    if (previous != (labelPid to label)) refreshSessionsBar()
                }
            }
            // Nothing else refreshes the bar while a command runs quietly, so keep one poll going
            // for running sessions; it stops on its own once the activity is not visible.
            if (labelPid > 0) scheduleSessionLabelRefresh()

            val busy = foregroundCommand != null || mSessionActivityTracker.isActive(stableId)
            rows.add(
                SessionRow(
                    snapshot = SessionSnapshot(
                        terminalSession.mSessionName,
                        terminalSession.getTitle(),
                        running,
                        terminalSession.getExitStatus(),
                        busy = busy,
                    ),
                    stableId = stableId,
                    active = isActive,
                    subtitle = tabSubtitle(
                        terminalSession.getCwd(),
                        TermuxConstants.TERMUX_HOME_DIR_PATH,
                        if (isActive) foregroundCommand else null,
                    ),
                ),
            )
        }

        val model = presentSessionsBar(
            rows, mBootstrapInstalled, mSessionOutputTracker.unseen(),
        )
        sessionsState.starterCommands = model.starterCommands
        sessionsState.sessions = model.items
    }

    /** Re-checks whether the bootstrap prefix is installed, without touching the frame path. */
    private fun refreshBootstrapInstalled() {
        if (mBootstrapCheckInFlight) return
        mBootstrapCheckInFlight = true
        lifecycleScope.launch {
            val installed = withContext(Dispatchers.IO) { TermuxInstaller.isBootstrapInstalled() }
            mBootstrapCheckInFlight = false
            if (isDestroyed) return@launch
            if (installed != mBootstrapInstalled) {
                mBootstrapInstalled = installed
                refreshSessionsBar()
            }
        }
    }

    /** Set while a trailing label refresh is queued, so a burst of refreshes posts only one. */
    private var mSessionLabelRefreshScheduled = false

    /**
     * Schedules the next label read for the active session. A command that starts or stops without
     * producing output would otherwise leave the tab subtitle frozen, so the read repeats while the
     * screen is visible; the coroutine does not re-arm itself when the activity is not.
     */
    private fun scheduleSessionLabelRefresh() {
        if (mSessionLabelRefreshScheduled) return
        mSessionLabelRefreshScheduled = true
        lifecycleScope.launch {
            delay(FOREGROUND_LABEL_REFRESH_MS)
            mSessionLabelRefreshScheduled = false
            if (!isDestroyed && isVisible()) refreshSessionsBar()
        }
    }

    /** Returns the session with the given stable bar id, or `null` if it was closed. */
    private fun getTermuxSessionById(id: Int): TermuxSession? {
        return mSessionsById[id]
    }

    /** Drops the stable id and cached label of a session that will no longer be shown. */
    fun forgetSessionId(session: TerminalSession) {
        val id = mSessionIds.forget(session) ?: return
        mSessionsById.remove(id)
        mSessionLabels.remove(id)
        mSessionLabelRequests.remove(id)
        mSessionLabelReadAt.remove(id)
        mSessionOutputTracker.remove(id)
        mSessionActivityTracker.remove(id)
    }

    /**
     * Records output from [session] for the sessions bar. Every session feeds the recent-activity
     * tracker so the status icon can show work; only a non-active session gets the unseen mark, and
     * an already-marked one skips the extra state write.
     */
    fun recordSessionOutput(session: TerminalSession) {
        if (mSessionsState == null) return
        val id = mSessionIds.idFor(session)
        val becameActive = mSessionActivityTracker.recordOutput(id)
        if (becameActive) {
            scheduleSessionLabelRefresh()
            refreshSessionsBar()
        }
        if (session == getCurrentSession()) {
            clearUnseenForSessionId(id)
            return
        }
        if (mSessionOutputTracker.hasUnseen(id)) return
        mSessionOutputTracker.recordOutput(id, false)
        mSessionsState?.markUnseen(id)
    }

    /** Clears the unseen mark when any path makes [session] current, not only a tab tap. */
    fun clearUnseenForCurrentSession(session: TerminalSession?) {
        if (session == null) return
        clearUnseenForSessionId(mSessionIds.idFor(session))
    }

    private fun clearUnseenForSessionId(id: Int) {
        val marked = mSessionOutputTracker.hasUnseen(id) ||
            mSessionsState?.sessions?.any { it.id == id && it.unseenOutput } == true
        if (!marked) return
        mSessionOutputTracker.clear(id)
        mSessionsState?.markSelected(id)
    }

    private fun selectSessionById(id: Int) {
        mSessionOutputTracker.clear(id)
        mSessionsState?.markSelected(id)
        val client = mTermuxTerminalSessionActivityClient ?: return
        val termuxSession = getTermuxSessionById(id) ?: return
        val terminalSession = termuxSession.getTerminalSession() ?: return
        client.setCurrentSession(terminalSession)
    }

    private fun renameSessionById(id: Int) {
        val client = mTermuxTerminalSessionActivityClient ?: return
        val termuxSession = getTermuxSessionById(id) ?: return
        val session: TerminalSession = termuxSession.getTerminalSession() ?: return

        val oldName = session.mSessionName
        client.renameSession(session, Runnable {
            mSnackbarUndoAction = Runnable {
                mTermuxTerminalSessionActivityClient?.renameSession(session, oldName)
                refreshSessionsBar()
            }
            mSnackbarState?.post(getString(R.string.msg_session_renamed), getString(R.string.action_undo))
        })
    }

    private fun closeSessionById(id: Int) {
        val client = mTermuxTerminalSessionActivityClient ?: return
        val termuxSession = getTermuxSessionById(id) ?: return
        val session: TerminalSession = termuxSession.getTerminalSession() ?: return

        if (SessionActions.needsCloseConfirmation(session.isRunning())) {
            showCloseSessionDialog(session, id)
        } else {
            removeSessionTracking(id)
            client.closeSession(session)
            mSnackbarState?.post(getString(R.string.msg_session_closed))
        }
    }

    private fun removeSessionTracking(id: Int) {
        mSessionOutputTracker.remove(id)
        mSessionActivityTracker.remove(id)
    }

    private fun moveSessionById(id: Int, toIndex: Int) {
        val service = mTermuxService ?: return
        val termuxSession = getTermuxSessionById(id) ?: return
        val terminalSession: TerminalSession = termuxSession.getTerminalSession() ?: return

        val fromIndex = service.getIndexOfSession(terminalSession)
        val target = SessionActions.moveTarget(fromIndex, toIndex) ?: return
        service.moveTermuxSession(fromIndex, target)
        refreshSessionsBar()
    }


    /**
     * Updates the Compose extra-keys bar state from the active key sets: each grid's height is the
     * per-row height times its own number of rows and the configured height scale factor.
     */
    private fun updateExtraKeysBar() {
        val extraKeysState = mExtraKeysState ?: return

        val appScale = customizationLayout()?.extraKeysScalePercent ?: 100
        val rowHeight = mTerminalToolbarDefaultHeight *
            mProperties.getTerminalToolbarHeightScaleFactor() * appScale / 100f

        val rows = mTermuxTerminalExtraKeys?.getExtraKeysInfo()?.getMatrix()?.size ?: 0
        extraKeysState.gridHeightPx = Math.round(rowHeight * rows)

        val rowsPage2 = mTermuxTerminalExtraKeys?.getExtraKeysInfoPage2()?.getMatrix()?.size ?: 0
        extraKeysState.grid2HeightPx = Math.round(rowHeight * rowsPage2)
    }

    /** The current app layout settings, or null before the application repository exists. */
    private fun customizationLayout(): LayoutSettings? =
        (application as? TermuxApplication)?.customizationRepository?.state?.value?.layout

    /**
     * Applies the configured terminal background to the Compose state. In solid mode the picture is
     * cleared; in wallpaper mode the system wallpaper is decoded on a background thread and pushed
     * in when ready. The dim, blur and opacity are applied immediately.
     *
     * @param forceReload Reload the picture even if one is already showing (e.g. the wallpaper changed).
     */
    fun syncTerminalBackground(forceReload: Boolean) {
        if (!this::mPreferences.isInitialized) return
        mTerminalBackgroundController?.sync(forceReload)
    }

    /** Snapshots the terminal background preferences for [TerminalBackgroundController]. */
    private fun terminalBackgroundPrefs() = TerminalBackgroundPrefs(
        wallpaperMode = mPreferences.shouldUseWallpaperTerminalBackground(),
        imageMode = shouldUseCustomImageTerminalBackground(),
        dim = mPreferences.getTerminalBackgroundDim(),
        blur = mPreferences.getTerminalBackgroundBlur(),
        opacity = mPreferences.getTerminalBackgroundOpacity(),
        fit = displayPreferences()?.getFit() ?: com.termux.app.domain.appearance.WallpaperFit.CROP,
        tintColor = displayPreferences()?.getTintColor() ?: 0xFF000000.toInt(),
        tintAlpha = displayPreferences()?.getTintAlpha() ?: 0,
    )

    private fun displayPreferences(): com.termux.app.data.appearance.TermuxDisplayPreferences? {
        if (!this::mPreferences.isInitialized) return null
        val ui = mUiPreferences ?: return null
        return com.termux.app.data.appearance.TermuxDisplayPreferences(mPreferences, ui)
    }

    /**
     * Applies the configured interface transparency (0-100) to the Compose shell chrome state, so
     * the sessions tab bar and the extra-keys bar fade over the terminal background.
     */
    fun syncInterfaceTransparency() {
        mShellChromeController?.syncTransparency()
        if (this::mPreferences.isInitialized) {
            (application as? TermuxApplication)?.customizationRepository
                ?.updateChromeTransparency(mPreferences.getInterfaceTransparency())
        }
    }


    /** Whether the system wallpaper is configured as the terminal background. */
    fun shouldUseWallpaperTerminalBackground(): Boolean {
        return this::mPreferences.isInitialized && mPreferences.shouldUseWallpaperTerminalBackground()
    }

    /** Whether a custom image is configured and its file still exists. */
    fun shouldUseCustomImageTerminalBackground(): Boolean {
        return this::mPreferences.isInitialized &&
            mPreferences.shouldUseCustomImageTerminalBackground() &&
            isUsableBackgroundImage(mPreferences.getTerminalBackgroundImagePath())
    }

    fun toggleTerminalToolbar() {
        val extraKeysState = mExtraKeysState ?: return

        val showNow = mPreferences.toogleShowTerminalToolbar()
        Logger.showToast(this, (if (showNow) getString(R.string.msg_enabling_terminal_toolbar) else getString(R.string.msg_disabling_terminal_toolbar)), true)
        extraKeysState.visible = showNow
        if (!showNow) setExtraKeysTextInputVisible(false)
    }

    /** Shows or hides the inline text-send field, moving focus where the soft keyboard follows it. */
    private fun setExtraKeysTextInputVisible(visible: Boolean) {
        val extraKeysState = mExtraKeysState ?: return

        extraKeysState.textInputVisible = visible
        if (!visible && this::mTerminalView.isInitialized) mTerminalView.requestFocus()
    }

    private fun saveTerminalToolbarTextInput(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return

        val textInput = mExtraKeysState?.textInputDraft.orEmpty()
        if (textInput.isNotEmpty()) savedInstanceState.putString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT, textInput)
    }


    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Ctrl+Shift+K opens the palette. Plain Ctrl+K and Ctrl+Alt+K are left to the shell, where
        // they reach readline as kill-line. Handled here rather than per-view so it works whether
        // the terminal or the extra-keys bar has focus.
        if (mPaletteState != null &&
            !getProperties().areHardwareKeyboardShortcutsDisabled() &&
            event.action == KeyEvent.ACTION_DOWN &&
            paletteShortcutEnabled(
                customizationLayout()?.paletteTrigger
                    ?: com.termux.app.domain.customization.PaletteTrigger.BOTH,
            ) &&
            isPaletteShortcut(
                event.keyCode, event.isCtrlPressed,
                event.isShiftPressed, event.isAltPressed,
            )
        ) {
            // A second press while the palette is up must not reopen it: open() resets the query,
            // so the user's filter would be wiped by a stray keypress.
            if (mPaletteState?.visible == false) mPaletteState?.open()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun registerBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Back dismisses the palette instead of leaving the activity while it is up.
                if (mPaletteState?.visible == true) {
                    mPaletteState?.close()
                    return
                }
                finishActivityIfNotFinishing()
            }
        })
    }

    fun finishActivityIfNotFinishing() {
        // prevent duplicate calls to finish() if called from multiple places
        if (!isFinishing) {
            finish()
        }
    }

    /** Show a toast and dismiss the last one if still visible. */
    fun showToast(text: String?, longDuration: Boolean) {
        if (text == null || text.isEmpty()) return
        mLastToast?.cancel()
        mLastToast = Toast.makeText(this, text, if (longDuration) Toast.LENGTH_LONG else Toast.LENGTH_SHORT)
        mLastToast?.setGravity(Gravity.TOP, 0, 0)
        mLastToast?.show()
    }


    override fun onCreateContextMenu(menu: ContextMenu, v: View, menuInfo: ContextMenuInfo?) {
        val currentSession = getCurrentSession() ?: return

        val autoFillEnabled = mTerminalView.isAutoFillEnabled()

        menu.add(Menu.NONE, CONTEXT_MENU_SELECT_URL_ID, Menu.NONE, R.string.action_select_url)
        menu.add(Menu.NONE, CONTEXT_MENU_SHARE_TRANSCRIPT_ID, Menu.NONE, R.string.action_share_transcript)
        if (!DataUtils.isNullOrEmpty(mTerminalView.getStoredSelectedText()))
            menu.add(Menu.NONE, CONTEXT_MENU_SHARE_SELECTED_TEXT, Menu.NONE, R.string.action_share_selected_text)
        if (autoFillEnabled)
            menu.add(Menu.NONE, CONTEXT_MENU_AUTOFILL_USERNAME, Menu.NONE, R.string.action_autofill_username)
        if (autoFillEnabled)
            menu.add(Menu.NONE, CONTEXT_MENU_AUTOFILL_PASSWORD, Menu.NONE, R.string.action_autofill_password)
        menu.add(Menu.NONE, CONTEXT_MENU_RESET_TERMINAL_ID, Menu.NONE, R.string.action_reset_terminal)
        menu.add(Menu.NONE, CONTEXT_MENU_KILL_PROCESS_ID, Menu.NONE, getString(R.string.action_kill_process, currentSession.getPid())).setEnabled(currentSession.isRunning())
        menu.add(Menu.NONE, CONTEXT_MENU_STYLING_ID, Menu.NONE, R.string.action_style_terminal)
        menu.add(Menu.NONE, CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON, Menu.NONE, R.string.action_toggle_keep_screen_on).setCheckable(true).setChecked(mPreferences.shouldKeepScreenOn())
        menu.add(Menu.NONE, CONTEXT_MENU_HELP_ID, Menu.NONE, R.string.action_open_help)
        menu.add(Menu.NONE, CONTEXT_MENU_SETTINGS_ID, Menu.NONE, R.string.action_open_settings)
        menu.add(Menu.NONE, CONTEXT_MENU_REPORT_ID, Menu.NONE, R.string.action_report_issue)
    }

    /** Hook system menu to show context menu instead. */
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        mTerminalView.showContextMenu()
        return false
    }

    override fun onContextItemSelected(item: MenuItem): Boolean =
        handleContextAction(item.itemId) || super.onContextItemSelected(item)

    /**
     * Opens the terminal's More menu in the Compose shell.
     *
     * Returns false when the shell is not ready or there is no session, so the terminal view falls
     * back to the platform context menu during startup.
     */
    fun showTerminalActionsMenu(): Boolean {
        val state = mTerminalActionsState ?: return false
        val session = getCurrentSession() ?: return false
        val actions = mutableListOf<TerminalAction>()

        fun add(
            label: String,
            id: Int,
            enabled: Boolean = true,
            checked: Boolean = false,
            checkable: Boolean = false,
        ) {
            actions += TerminalAction("menu-$id", label, enabled, checked, checkable) { handleContextAction(id) }
        }

        add(getString(R.string.action_select_url), CONTEXT_MENU_SELECT_URL_ID)
        add(getString(R.string.action_share_transcript), CONTEXT_MENU_SHARE_TRANSCRIPT_ID)
        if (!DataUtils.isNullOrEmpty(mTerminalView.getStoredSelectedText())) {
            add(getString(R.string.action_share_selected_text), CONTEXT_MENU_SHARE_SELECTED_TEXT)
        }
        if (mTerminalView.isAutoFillEnabled()) {
            add(getString(R.string.action_autofill_username), CONTEXT_MENU_AUTOFILL_USERNAME)
            add(getString(R.string.action_autofill_password), CONTEXT_MENU_AUTOFILL_PASSWORD)
        }
        add(getString(R.string.action_reset_terminal), CONTEXT_MENU_RESET_TERMINAL_ID)
        add(
            getString(R.string.action_kill_process, session.getPid()),
            CONTEXT_MENU_KILL_PROCESS_ID,
            enabled = session.isRunning(),
        )
        add(getString(R.string.action_style_terminal), CONTEXT_MENU_STYLING_ID)
        add(
            getString(R.string.action_toggle_keep_screen_on),
            CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON,
            checked = mPreferences.shouldKeepScreenOn(),
            checkable = true,
        )
        add(getString(R.string.action_open_help), CONTEXT_MENU_HELP_ID)
        add(getString(R.string.action_open_settings), CONTEXT_MENU_SETTINGS_ID)
        add(getString(R.string.action_report_issue), CONTEXT_MENU_REPORT_ID)

        state.show(actions)
        return true
    }

    private fun handleContextAction(itemId: Int): Boolean {
        val session = getCurrentSession()

        return when (itemId) {
            CONTEXT_MENU_SELECT_URL_ID -> {
                mTermuxTerminalViewClient!!.showUrlSelection()
                true
            }
            CONTEXT_MENU_SHARE_TRANSCRIPT_ID -> {
                mTermuxTerminalViewClient!!.shareSessionTranscript()
                true
            }
            CONTEXT_MENU_SHARE_SELECTED_TEXT -> {
                mTermuxTerminalViewClient!!.shareSelectedText()
                true
            }
            CONTEXT_MENU_AUTOFILL_USERNAME -> {
                mTerminalView.requestAutoFillUsername()
                true
            }
            CONTEXT_MENU_AUTOFILL_PASSWORD -> {
                mTerminalView.requestAutoFillPassword()
                true
            }
            CONTEXT_MENU_RESET_TERMINAL_ID -> {
                onResetTerminalSession(session)
                true
            }
            CONTEXT_MENU_KILL_PROCESS_ID -> {
                showKillSessionDialog(session)
                true
            }
            CONTEXT_MENU_STYLING_ID -> {
                launchAppearanceScreen()
                true
            }
            CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON -> {
                toggleKeepScreenOn()
                true
            }
            CONTEXT_MENU_HELP_ID -> {
                ActivityUtils.startActivity(this, Intent(this, HelpActivity::class.java))
                true
            }
            CONTEXT_MENU_SETTINGS_ID -> {
                ActivityUtils.startActivity(this, Intent(this, SettingsActivity::class.java))
                true
            }
            CONTEXT_MENU_REPORT_ID -> {
                mTermuxTerminalViewClient!!.reportIssueFromTranscript()
                true
            }
            else -> false
        }
    }

    override fun onContextMenuClosed(menu: Menu) {
        super.onContextMenuClosed(menu)
        // onContextMenuClosed() is triggered twice if back button is pressed to dismiss instead of tap for some reason
        mTerminalView.onContextMenuClosed(menu)
    }

    private fun showKillSessionDialog(session: TerminalSession?) {
        if (session == null) return

        val b = MaterialAlertDialogBuilder(this)
        b.setIcon(android.R.drawable.ic_dialog_alert)
        b.setMessage(getString(R.string.title_confirm_kill_process, session.mSessionName))
        b.setPositiveButton(R.string.dialog_kill) { dialog, id ->
            dialog.dismiss()
            session.finishIfRunning()
        }
        b.setNegativeButton(R.string.dialog_cancel, null)
        val dialog = b.show()
        ShellDialogTheming.apply(dialog, shellColors(this), flatBackground = true)
    }

    private fun showCloseSessionDialog(session: TerminalSession?, id: Int) {
        if (session == null) return

        val b = MaterialAlertDialogBuilder(this)
        b.setIcon(android.R.drawable.ic_dialog_alert)
        b.setMessage(getString(R.string.title_confirm_close_session, session.mSessionName))
        b.setPositiveButton(R.string.dialog_close) { dialog, _ ->
            dialog.dismiss()
            removeSessionTracking(id)
            mTermuxTerminalSessionActivityClient!!.closeSession(session)
            mSnackbarState?.post(getString(R.string.msg_session_closed))
        }
        b.setNegativeButton(R.string.dialog_cancel, null)
        val dialog = b.show()
        ShellDialogTheming.apply(dialog, shellColors(this), flatBackground = true)
    }

    private fun onResetTerminalSession(session: TerminalSession?) {
        if (session != null) {
            session.reset()
            showToast(resources.getString(R.string.msg_terminal_reset), true)

            mTermuxTerminalSessionActivityClient?.onResetTerminalSession()
        }
    }

    /**
     * Shows the visual bell: the sessions bar lights up for a moment and a snackbar names the
     * event. The snackbar itself is throttled by [SnackbarState.showBell], so a
     * program ringing on every prompt cannot bury the terminal.
     */
    fun showBellFlash() {
        mShellChromeState?.flashBell()
        mSnackbarState?.showBell(getString(R.string.msg_bell))
        mStatusIndicatorRouter.onBell(getCurrentSession())
    }

    /** Posts a session lifecycle [event] to the overlay when settings, visibility and rules allow. */
    fun showStatusIndicator(event: StatusIndicatorEvent, session: TerminalSession?) {
        val statusIndicator = (application as TermuxApplication).customizationRepository.state.value.statusIndicator
        if (!StatusIndicatorRules.shouldPostStatusIndicator(
                event = event,
                settings = statusIndicator,
                legacyDisabled = getProperties().areTerminalSessionChangeToastsDisabled(),
                hasSession = session != null,
                activityVisible = isVisible(),
                splashVisible = mShellChromeState?.splashVisible == true,
                firstRunOverlayVisible = mFirstRunState?.visible == true,
            )
        ) return
        val activeSession = session ?: return
        val service = getTermuxService() ?: return
        val index = service.getIndexOfSession(activeSession)
        if (index < 0) return
        val state = mStatusIndicatorState ?: return
        val sessionId = mSessionIds.idFor(activeSession)
        val terminalTitle = activeSession.getTitle()
        state.show(
            StatusIndicatorPayload(
                index = index + 1,
                id = sessionId,
                count = service.getTermuxSessionsSize(),
                name = sessionTitle(sessionId, activeSession.mSessionName, terminalTitle),
                title = terminalTitle,
                cwd = runCatching { activeSession.cwd }.getOrNull(),
                event = event,
                timestampMs = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * Opens [url] directly, or shows the link action sheet when the user asked to confirm first.
     * Called from the terminal view client for both a tapped URL and a link click.
     */
    fun openUrlOrShowLinkActions(url: String) {
        val askFirst = mUiPreferences?.getBoolean(UiPreferenceKeys.LINK_ACTION_SHEET, true) ?: true
        val linkActionState = mLinkActionState
        if (!askFirst || linkActionState == null) {
            // Even without the confirmation sheet, only hand schemes with a real external
            // handler to ACTION_VIEW: terminal output is untrusted.
            if (canOpenLink(url)) ShareUtils.openUrl(this, url)
            return
        }
        linkActionState.show(url)
    }

    private fun launchAppearanceScreen() {
        val intent = Intent(this, AppearanceActivity::class.java)
        // Hand the current output to the preview so a scheme is judged against real text rather
        // than a fixed sample; without a session the screen keeps its sample.
        val session = getCurrentSession()
        val emulator = session?.getEmulator()
        if (emulator != null) {
            val lines: List<String> = buildPreviewLines(
                emulator.screen.transcriptText,
            )
            intent.putStringArrayListExtra(AppearanceActivity.EXTRA_PREVIEW_LINES, ArrayList(lines))
        }
        ActivityUtils.startActivity(this, intent)
    }

    private fun toggleKeepScreenOn() {
        if (mTerminalView.keepScreenOn) {
            mTerminalView.keepScreenOn = false
            mPreferences.setKeepScreenOn(false)
        } else {
            mTerminalView.keepScreenOn = true
            mPreferences.setKeepScreenOn(true)
        }
    }


    /**
     * For processes to access primary external storage (/sdcard, /storage/emulated/0, ~/storage/shared),
     * termux needs to be granted legacy WRITE_EXTERNAL_STORAGE or MANAGE_EXTERNAL_STORAGE permissions
     * if targeting targetSdkVersion 30 (android 11) and running on sdk 30 (android 11) and higher.
     */
    fun requestStoragePermission(isPermissionCallback: Boolean) {
        // Called on the main thread from the activity lifecycle; the permission API requires it.
        // Symlink setup starts its own worker.
        val requestCode = if (isPermissionCallback) -1 else PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION

        // If permission is granted, then also setup storage symlinks.
        if (PermissionUtils.checkAndRequestLegacyOrManageExternalStoragePermission(
                this, requestCode, !isPermissionCallback,
            )
        ) {
            if (isPermissionCallback)
                Logger.logInfoAndShowToast(
                    this, LOG_TAG,
                    getString(com.termux.shared.R.string.msg_storage_permission_granted_on_request),
                )

            TermuxInstaller.setupStorageSymlinks(this)
        } else {
            if (isPermissionCallback)
                Logger.logInfoAndShowToast(
                    this, LOG_TAG,
                    getString(com.termux.shared.R.string.msg_storage_permission_not_granted_on_request),
                )
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        Logger.logVerbose(LOG_TAG, "onActivityResult: requestCode: " + requestCode + ", resultCode: " + resultCode + ", data: " + IntentUtils.getIntentString(data))
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        Logger.logVerbose(LOG_TAG, "onRequestPermissionsResult: requestCode: " + requestCode + ", permissions: " + Arrays.toString(permissions) + ", grantResults: " + Arrays.toString(grantResults))
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true)
        }
    }


    fun getNavBarHeight(): Int {
        return mNavBarHeight
    }

    fun getTermuxActivityRootView(): TermuxActivityRootView {
        return mTermuxActivityRootView
    }

    fun getTermuxActivityBottomSpaceView(): View? {
        return mTermuxActivityBottomSpaceView
    }

    fun getExtraKeysView(): ExtraKeysView? {
        return mShellChromeController?.viewFor(ExtraKeysState.PAGE_KEYS)
    }

    fun getTermuxTerminalExtraKeys(): TermuxTerminalExtraKeys? {
        return mTermuxTerminalExtraKeys
    }

    fun setExtraKeysView(extraKeysView: ExtraKeysView?) {
        if (extraKeysView == null)
            mShellChromeController?.detach(ExtraKeysState.PAGE_KEYS)
        else
            mShellChromeController?.attach(ExtraKeysState.PAGE_KEYS, extraKeysView)
    }

    fun getExtraKeysView2(): ExtraKeysView? {
        return mShellChromeController?.viewFor(ExtraKeysState.PAGE_KEYS_2)
    }

    fun setExtraKeysView2(extraKeysView: ExtraKeysView?) {
        if (extraKeysView == null)
            mShellChromeController?.detach(ExtraKeysState.PAGE_KEYS_2)
        else
            mShellChromeController?.attach(ExtraKeysState.PAGE_KEYS_2, extraKeysView)
    }

    /**
     * Returns the key layout a key-grid page renders: the `extra-keys` layout for
     * [ExtraKeysState.PAGE_KEYS] and the independent `extra-keys-page2` layout for
     * [ExtraKeysState.PAGE_KEYS_2].
     */
    private fun extraKeysInfoForPage(page: Int): ExtraKeysInfo? {
        val extraKeys = mTermuxTerminalExtraKeys ?: return null
        if (page == ExtraKeysState.PAGE_KEYS_2) return extraKeys.getExtraKeysInfoPage2()
        return extraKeys.getExtraKeysInfo()
    }


    /** Reloads every live key grid with the layout of its own page. */
    private fun reloadExtraKeysViews() {
        val extraKeys = mTermuxTerminalExtraKeys
        val layout = customizationLayout()
        val scale = layout?.extraKeysScalePercent ?: 100
        val keycapStyle = layout?.keycapStyle ?: KeycapStyle.FLAT
        mShellChromeController?.applyStylingAndReload(
            buttonTextAllCaps = mProperties.shouldExtraKeysTextBeAllCaps(),
            keycapVisuals = keycapVisualsEnabled(keycapStyle),
            keycapStyle = keycapStyleConstant(keycapStyle),
            info = extraKeys?.getExtraKeysInfo(),
            infoPage2 = extraKeys?.getExtraKeysInfoPage2(),
            heightPx = scaledExtraKeysHeight(mTerminalToolbarDefaultHeight.toInt(), scale).toFloat(),
            extraKeysStyle = currentNativeExtraKeysStyle(),
        )
    }

    /** The native extra-keys DTO for the current resolved styles and component overrides. */
    private fun currentNativeExtraKeysStyle(): com.termux.shared.termux.extrakeys.ExtraKeysStyle? =
        currentResolvedComponentStyles(this).extraKeys
            .toNativeExtraKeysStyle(currentComponentCustomization().extraKeys.style)

    /** Reloads layouts, properties and style when Studio saved component customization. */
    private fun applyComponentCustomizationIfChanged() {
        val current = currentComponentCustomization()
        if (current == mAppliedComponentCustomization) return
        mAppliedComponentCustomization = current
        reloadProperties()
        mTermuxTerminalExtraKeys?.reloadExtraKeys()
        reloadExtraKeysViews()
        updateExtraKeysBar()
    }

    /** The `ExtraKeysView` constant for a customization [KeycapStyle]. */
    private fun keycapStyleConstant(style: KeycapStyle): Int = when (style) {
        KeycapStyle.FLAT -> com.termux.shared.termux.extrakeys.ExtraKeysView.KEYCAP_STYLE_FLAT
        KeycapStyle.OUTLINED -> com.termux.shared.termux.extrakeys.ExtraKeysView.KEYCAP_STYLE_OUTLINED
        KeycapStyle.ELEVATED -> com.termux.shared.termux.extrakeys.ExtraKeysView.KEYCAP_STYLE_ELEVATED
        KeycapStyle.DIVIDED -> com.termux.shared.termux.extrakeys.ExtraKeysView.KEYCAP_STYLE_DIVIDED
    }

    /** Applies layout values that need native view updates (extra-key height and keycap style). */
    private fun applyCustomLayoutIfChanged() {
        val layout = customizationLayout() ?: return
        if (layout == mAppliedLayoutSettings) return
        mAppliedLayoutSettings = layout
        updateExtraKeysBar()
        // The style must reach the grids before the reload, or the rebuilt keys keep the old look.
        reloadExtraKeysViews()
        mTermuxService?.refreshFloatBubbleSizeIfCreated()
    }

    fun getTerminalToolbarDefaultHeight(): Float {
        return mTerminalToolbarDefaultHeight
    }

    fun isTerminalViewSelected(): Boolean {
        return !isTerminalToolbarTextInputViewSelected()
    }

    fun isTerminalToolbarTextInputViewSelected(): Boolean {
        return mExtraKeysState?.textInputVisible == true
    }


    fun termuxSessionListNotifyUpdated() {
        refreshSessionsBar()
    }

    fun isVisible(): Boolean {
        return mIsVisible
    }

    fun isOnResumeAfterOnCreate(): Boolean {
        return mIsOnResumeAfterOnCreate
    }

    fun isActivityRecreated(): Boolean {
        return mIsActivityRecreated
    }


    fun getTermuxService(): TermuxService? {
        return mTermuxService
    }

    fun getTerminalView(): TerminalView {
        return mTerminalView
    }

    fun getTermuxTerminalViewClient(): TermuxTerminalViewClient? {
        return mTermuxTerminalViewClient
    }

    fun getTermuxTerminalSessionClient(): TermuxTerminalSessionActivityClient? {
        return mTermuxTerminalSessionActivityClient
    }

    fun getCurrentSession(): TerminalSession? {
        return if (this::mTerminalView.isInitialized)
            mTerminalView.getCurrentSession()
        else
            null
    }

    fun getPreferences(): TermuxAppSharedPreferences {
        return mPreferences
    }

    fun getProperties(): TermuxAppSharedProperties {
        return mProperties
    }


    private fun registerTermuxActivityBroadcastReceiver() {
        // The three internal actions are sent only by this app, so the kernel must not deliver a
        // matching broadcast from another app. The wallpaper change is sent by the system, so it is
        // registered separately as exported.
        ContextCompat.registerReceiver(
            this, mTermuxActivityBroadcastReceiver, internalActivityFilter(),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this, mTermuxActivityBroadcastReceiver, systemActivityFilter(),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    private fun unregisterTermuxActivityBroadcastReceiver() {
        unregisterReceiver(mTermuxActivityBroadcastReceiver)
    }

    // EXTRA_RELOAD_STYLE is deprecated but old plugin apps still send it.
    @Suppress("DEPRECATION")
    private fun fixTermuxActivityBroadcastReceiverIntent(intent: Intent) {
        val extraReloadStyle = intent.getStringExtra(TERMUX_ACTIVITY.EXTRA_RELOAD_STYLE)
        if ("storage" == extraReloadStyle) {
            intent.removeExtra(TERMUX_ACTIVITY.EXTRA_RELOAD_STYLE)
            intent.action = TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS
        }
    }

    inner class TermuxActivityBroadcastReceiver : BroadcastReceiver() {
        @Suppress("DEPRECATION")
        override fun onReceive(context: Context, intent: Intent?) {
            if (intent == null) return

            if (mIsVisible) {
                fixTermuxActivityBroadcastReceiverIntent(intent)

                when (intent.action) {
                    TERMUX_ACTIVITY.ACTION_NOTIFY_APP_CRASH -> {
                        Logger.logDebug(LOG_TAG, "Received intent to notify app crash")
                        TermuxCrashUtils.notifyAppCrashFromCrashLogFile(context, LOG_TAG)
                        return
                    }
                    TERMUX_ACTIVITY.ACTION_RELOAD_STYLE -> {
                        Logger.logDebug(LOG_TAG, "Received intent to reload styling")
                        reloadActivityStyling(intent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, true))
                        return
                    }
                    TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS -> {
                        Logger.logDebug(LOG_TAG, "Received intent to request storage permissions")
                        requestStoragePermission(false)
                        return
                    }
                    Intent.ACTION_WALLPAPER_CHANGED -> {
                        Logger.logDebug(LOG_TAG, "Received intent that the system wallpaper changed")
                        syncTerminalBackground(true)
                        return
                    }
                }
            }
        }
    }

    private fun reloadActivityStyling(recreateActivity: Boolean) {
        if (this::mProperties.isInitialized) {
            reloadProperties()

            reloadExtraKeysViews()

            // The customization store owns chrome brightness; the property is only the initial seed.
            // The AppCompat delegate must follow too, or the XML/dialog/extra-key surfaces keep the
            // previous mode after a change made in the Appearance screen.
            (application as? TermuxApplication)?.customizationRepository?.state?.value?.chrome?.mode?.let {
                applyChromeNightMode(this, it)
            }
        }

        setMargins()
        updateExtraKeysBar()
        syncTerminalBackground(true)

        FileReceiverActivity.updateFileReceiverActivityComponentsState(this)

        mTermuxTerminalSessionActivityClient?.onReloadActivityStyling()

        mTermuxTerminalViewClient?.onReloadActivityStyling()

        // To change the activity theme, activity needs to be recreated.
        // It will destroy the activity, including all stored variables and views, and onCreate()
        // will be called again. Extra keys input text, terminal sessions and transcripts will be preserved.
        if (recreateActivity) {
            Logger.logDebug(LOG_TAG, "Recreating activity")
            recreate()
        }
    }

    companion object {
        private const val CONTEXT_MENU_SELECT_URL_ID = 0
        private const val CONTEXT_MENU_SHARE_TRANSCRIPT_ID = 1
        private const val CONTEXT_MENU_SHARE_SELECTED_TEXT = 10
        private const val CONTEXT_MENU_AUTOFILL_USERNAME = 11
        private const val CONTEXT_MENU_AUTOFILL_PASSWORD = 2
        private const val CONTEXT_MENU_RESET_TERMINAL_ID = 3
        private const val CONTEXT_MENU_KILL_PROCESS_ID = 4
        private const val CONTEXT_MENU_STYLING_ID = 5
        private const val CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON = 6
        private const val CONTEXT_MENU_HELP_ID = 7
        private const val CONTEXT_MENU_SETTINGS_ID = 8
        private const val CONTEXT_MENU_REPORT_ID = 9

        private const val ARG_TERMINAL_TOOLBAR_TEXT_INPUT = "terminal_toolbar_text_input"
        private const val ARG_ACTIVITY_RECREATED = "activity_recreated"

        private const val LOG_TAG = "TermuxActivity"

        @JvmStatic
        fun updateTermuxActivityStyling(context: Context, recreateActivity: Boolean) {
            // Make sure that terminal styling is always applied.
            val stylingIntent = Intent(TERMUX_ACTIVITY.ACTION_RELOAD_STYLE)
            stylingIntent.putExtra(TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, recreateActivity)
            context.sendBroadcast(stylingIntent)
        }

        @JvmStatic
        fun startTermuxActivity(context: Context) {
            ActivityUtils.startActivity(context, newInstance(context))
        }

        @JvmStatic
        fun newInstance(context: Context): Intent {
            val intent = Intent(context, TermuxActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            return intent
        }
    }
}
