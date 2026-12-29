package com.termux.app.terminal

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.media.AudioAttributes
import android.media.SoundPool
import com.termux.R
import com.termux.app.TermuxActivity
import com.termux.app.TermuxService
import com.termux.app.data.appearance.AppearancePreferenceKeys
import com.termux.app.domain.appearance.DEFAULT_FONT_WEIGHT
import com.termux.app.domain.appearance.sanitizeFontWeight
import com.termux.app.data.appearance.CursorPreferences
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.view.WindowCompat
import com.termux.app.ui.theme.ShellDialogTheming
import com.termux.app.ui.theme.barBackingColor
import com.termux.app.ui.theme.barIconsShouldBeLight
import com.termux.app.ui.theme.shellAccentColor
import com.termux.app.ui.theme.shellColors
import com.termux.shared.interact.ShareUtils
import com.termux.shared.logger.Logger
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.interact.TextInputDialogUtils
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import com.termux.shared.termux.terminal.TermuxTerminalSessionClientBase
import com.termux.shared.termux.terminal.io.BellHandler
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.terminal.TextStyle
import com.termux.view.TerminalView
import com.termux.view.textselection.HandleTint
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Properties

/** The [TerminalSessionClient] implementation that may require an [Activity] for its interface methods. */
class TermuxTerminalSessionActivityClient(activity: TermuxActivity) : TermuxTerminalSessionClientBase() {

    private val mActivity: TermuxActivity = activity

    /** Resolves the cursor style the terminal should use: the appearance pref, else `termux.properties`. */
    private val mCursorPreferences: CursorPreferences

    private var mBellSoundPool: SoundPool? = null

    private var mBellSoundId = 0

    /** Routes session lifecycle events to the activity's status indicator overlay. */
    private val mStatusIndicatorRouter = StatusIndicatorRouter { event, session ->
        mActivity.showStatusIndicator(event, session)
    }

    init {
        mCursorPreferences = CursorPreferences(activity)
    }

    /**
     * Should be called when mActivity.onCreate() is called
     */
    fun onCreate() {
        // Set terminal fonts and colors
        checkForFontAndColors()
    }

    /**
     * Should be called when mActivity.onStart() is called
     */
    fun onStart() {
        // The service has connected, but data may have changed since we were last in the foreground.
        // Get the session stored in shared preferences stored by {@link #onStop} if its valid,
        // otherwise get the last session currently running.
        if (mActivity.getTermuxService() != null) {
            setCurrentSession(getCurrentStoredSessionOrLast())
            termuxSessionListNotifyUpdated()
        }

        // The current terminal session may have changed while being away, force
        // a refresh of the displayed terminal.
        mActivity.getTerminalView().onScreenUpdated()
    }

    /**
     * Should be called when mActivity.onResume() is called
     */
    fun onResume() {
        // Just initialize the mBellSoundPool and load the sound, otherwise bell might not run
        // the first time bell key is pressed and play() is called, since sound may not be loaded
        // quickly enough before the call to play(). https://stackoverflow.com/questions/35435625
        loadBellSoundPool()
    }

    /**
     * Should be called when mActivity.onStop() is called
     */
    fun onStop() {
        // Store current session in shared preferences so that it can be restored later in
        // {@link #onStart} if needed.
        setCurrentStoredSession()

        // Release mBellSoundPool resources, specially to prevent exceptions like the following to be thrown
        // java.util.concurrent.TimeoutException: android.media.SoundPool.finalize() timed out after 10 seconds
        // Bell is not played in background anyways
        // Related: https://stackoverflow.com/a/28708351/14686958
        releaseBellSoundPool()
    }

    /**
     * Should be called when mActivity.reloadActivityStyling() is called
     */
    fun onReloadActivityStyling() {
        // Set terminal fonts and colors
        checkForFontAndColors()

        // Re-read the cursor style: the emulator only reads it when the session client is set or the
        // emulator is reset, so a change from the appearance screen has to be pushed here.
        val emulator = mActivity.getTerminalView().mEmulator
        if (emulator != null) emulator.setCursorStyle()
    }


    override fun onTextChanged(changedSession: TerminalSession) {
        if (!mActivity.isVisible()) return

        mActivity.recordSessionOutput(changedSession)
        if (mActivity.getCurrentSession() === changedSession) mActivity.getTerminalView().onScreenUpdated()
    }

    override fun onTitleChanged(updatedSession: TerminalSession) {
        if (!mActivity.isVisible()) return

        if (updatedSession !== mActivity.getCurrentSession()) {
            // Only show the status indicator for other sessions than the current one, since the user
            // probably consciously caused the title change to change in the current session
            // and doesn't want an annoying status indicator for that.
            mStatusIndicatorRouter.onTitleChanged(updatedSession, mActivity.getCurrentSession())
        }

        termuxSessionListNotifyUpdated()
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        val service = mActivity.getTermuxService()

        if (service == null || service.wantsToStop()) {
            // The service wants to stop as soon as possible.
            mActivity.finishActivityIfNotFinishing()
            return
        }

        val index = service.getIndexOfSession(finishedSession)

        // For plugin commands that expect the result back, we should immediately close the session
        // and send the result back instead of waiting fo the user to press enter.
        // The plugin can handle/show errors itself.
        var isPluginExecutionCommandWithPendingResult = false
        val termuxSession: TermuxSession? = service.getTermuxSession(index)
        if (termuxSession != null) {
            isPluginExecutionCommandWithPendingResult = termuxSession.executionCommand.isPluginExecutionCommandWithPendingResult()
            if (isPluginExecutionCommandWithPendingResult)
                Logger.logVerbose(LOG_TAG, "The \"" + finishedSession.mSessionName + "\" session will be force finished automatically since result in pending.")
        }

        val explicitlyClosed = mStatusIndicatorRouter.onSessionFinished(
            finishedSession,
            index,
            finishedSession === mActivity.getCurrentSession(),
        )

        if (explicitlyClosed) {
            // The user closed this session from the sessions bar while it was running, so drop it
            // now that the process has exited instead of keeping it as a finished session.
            removeFinishedSession(finishedSession)
        } else if (mActivity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
            // On Android TV devices we need to use older behaviour because we may
            // not be able to have multiple launcher icons.
            if (service.getTermuxSessionsSize() > 1 || isPluginExecutionCommandWithPendingResult) {
                removeFinishedSession(finishedSession)
            }
        } else {
            // Once we have a separate launcher icon for the failsafe session, it
            // should be safe to auto-close session on exit code '0' or '130'.
            if (finishedSession.getExitStatus() == 0 || finishedSession.getExitStatus() == 130 || isPluginExecutionCommandWithPendingResult) {
                removeFinishedSession(finishedSession)
            }
        }
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
        if (!mActivity.isVisible()) return

        ShareUtils.copyTextToClipboard(mActivity, text)
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        if (!mActivity.isVisible()) return

        val text = ShareUtils.getTextStringFromClipboardIfSet(mActivity, true)
        // The terminal view has no emulator until the service binds, so a paste from the palette
        // before then must not dereference it.
        pasteText(mActivity.getTerminalView().mEmulator, text)
    }

    override fun onBell(session: TerminalSession) {
        if (!mActivity.isVisible()) return

        when (mActivity.getProperties().getBellBehaviour()) {
            TermuxPropertyConstants.IVALUE_BELL_BEHAVIOUR_VIBRATE -> BellHandler.getInstance(mActivity).doBell()
            TermuxPropertyConstants.IVALUE_BELL_BEHAVIOUR_BEEP -> {
                loadBellSoundPool()
                mBellSoundPool?.play(mBellSoundId, 1f, 1f, 1, 0, 1f)
            }
            TermuxPropertyConstants.IVALUE_BELL_BEHAVIOUR_IGNORE -> {
                // Ignore the bell character.
            }
            TermuxPropertyConstants.IVALUE_BELL_BEHAVIOUR_VISUAL -> mActivity.showBellFlash()
        }
    }

    override fun onColorsChanged(changedSession: TerminalSession) {
        if (mActivity.getCurrentSession() === changedSession)
            updateBackgroundColor()
    }

    override fun onTerminalCursorStateChange(enabled: Boolean) {
        // Do not start cursor blinking thread if activity is not visible
        if (enabled && !mActivity.isVisible()) {
            Logger.logVerbose(LOG_TAG, "Ignoring call to start cursor blinking since activity is not visible")
            return
        }

        // If cursor is to enabled now, then start cursor blinking if blinking is enabled
        // otherwise stop cursor blinking
        mActivity.getTerminalView().setTerminalCursorBlinkerState(enabled, false)
    }

    override fun setTerminalShellPid(terminalSession: TerminalSession, pid: Int) {
        val service = mActivity.getTermuxService() ?: return

        val termuxSession: TermuxSession? = service.getTermuxSessionForTerminalSession(terminalSession)
        if (termuxSession != null)
            termuxSession.executionCommand.mPid = pid
    }


    /**
     * Should be called when mActivity.onResetTerminalSession() is called
     */
    fun onResetTerminalSession() {
        // Ensure blinker starts again after reset if cursor blinking was disabled before reset like
        // with "tput civis" which would have called onTerminalCursorStateChange()
        mActivity.getTerminalView().setTerminalCursorBlinkerState(true, true)
    }


    override fun getTerminalCursorStyle(): Int? {
        return mCursorPreferences.cursorStyle()
    }


    /** Load mBellSoundPool */
    @Synchronized
    private fun loadBellSoundPool() {
        if (mBellSoundPool == null) {
            mBellSoundPool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
                AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build(),
            ).build()

            try {
                mBellSoundId = mBellSoundPool!!.load(mActivity, com.termux.shared.R.raw.bell, 1)
            } catch (e: Exception) {
                // Catch java.lang.RuntimeException: Unable to resume activity {com.termux/com.termux.app.TermuxActivity}: android.content.res.Resources$NotFoundException: File res/raw/bell.ogg from drawable resource ID
                Logger.logStackTraceWithMessage(LOG_TAG, "Failed to load bell sound pool", e)
            }
        }
    }

    /** Release mBellSoundPool resources */
    @Synchronized
    private fun releaseBellSoundPool() {
        val bellSoundPool = mBellSoundPool
        if (bellSoundPool != null) {
            bellSoundPool.release()
            mBellSoundPool = null
        }
    }


    /** Try switching to session. */
    fun setCurrentSession(session: TerminalSession?) {
        if (session == null) return

        if (mActivity.getTerminalView().attachSession(session)) {
            // A find bar belongs to one session; close it on any switch, including service-driven ones.
            mActivity.closeSearchIfOpen()
            // notify about switched session if not already displaying the session
            notifyOfSessionChange()
        }

        // We call the following even when the session is already being displayed since config may
        // be stale, like current session not selected or scrolled to.
        mActivity.clearUnseenForCurrentSession(session)
        checkAndScrollToSession(session)
        updateBackgroundColor()
    }

    fun notifyOfSessionChange() {
        if (!mActivity.isVisible()) return

        mStatusIndicatorRouter.onSwitch(mActivity.getCurrentSession())
    }

    fun switchToSession(forward: Boolean) {
        val service = mActivity.getTermuxService() ?: return

        var index = service.getIndexOfSession(mActivity.getCurrentSession())
        val size = service.getTermuxSessionsSize()
        if (forward) {
            if (++index >= size) index = 0
        } else {
            if (--index < 0) index = size - 1
        }

        val termuxSession: TermuxSession? = service.getTermuxSession(index)
        if (termuxSession != null)
            setCurrentSession(termuxSession.terminalSession)
    }

    fun switchToSession(index: Int) {
        val service = mActivity.getTermuxService() ?: return

        val termuxSession: TermuxSession? = service.getTermuxSession(index)
        if (termuxSession != null)
            setCurrentSession(termuxSession.terminalSession)
    }

    @SuppressLint("InflateParams")
    fun renameSession(sessionToRename: TerminalSession?) {
        renameSession(sessionToRename, null as Runnable?)
    }

    /** Same as [renameSession] but runs [onRenamed] once the name is set. */
    fun renameSession(sessionToRename: TerminalSession?, onRenamed: Runnable?) {
        if (sessionToRename == null) return

        val dialog = TextInputDialogUtils.textInputDialog(
            mActivity, R.string.title_rename_session, sessionToRename.mSessionName,
            R.string.action_rename_session_confirm,
            { text ->
                renameSession(sessionToRename, text)
                termuxSessionListNotifyUpdated()
                onRenamed?.run()
            },
            -1, null, -1, null, null,
        )
        ShellDialogTheming.apply(dialog, shellColors(mActivity), flatBackground = true)
    }

    fun renameSession(sessionToRename: TerminalSession?, text: String?) {
        if (sessionToRename == null) return
        sessionToRename.mSessionName = text
        val service = mActivity.getTermuxService()
        if (service != null) {
            val termuxSession: TermuxSession? = service.getTermuxSessionForTerminalSession(sessionToRename)
            if (termuxSession != null)
                termuxSession.executionCommand.shellName = text
        }
    }

    /** Adds a session and makes it current; returns it, or null when the service is unavailable. */
    fun addNewSession(isFailSafe: Boolean, sessionName: String?): TerminalSession? {
        val service = mActivity.getTermuxService() ?: return null

        if (service.getTermuxSessionsSize() >= MAX_SESSIONS) {
            val dialog = MaterialAlertDialogBuilder(mActivity)
                .setTitle(R.string.title_max_terminals_reached)
                .setMessage(R.string.msg_max_terminals_reached)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            ShellDialogTheming.apply(dialog, shellColors(mActivity), flatBackground = true)
            return null
        } else {
            val currentSession = mActivity.getCurrentSession()
            val hadSessions = service.getTermuxSessionsSize() > 0

            val workingDirectory: String?
            if (currentSession == null) {
                workingDirectory = mActivity.getProperties().getDefaultWorkingDirectory()
            } else {
                workingDirectory = currentSession.cwd
            }

            val newTermuxSession: TermuxSession? = service.createTermuxSession(null, null, null, workingDirectory, isFailSafe, sessionName)
            if (newTermuxSession == null) return null

            val newTerminalSession = newTermuxSession.terminalSession
            setCurrentSession(newTerminalSession)
            mStatusIndicatorRouter.onCreated(hadSessions, newTerminalSession)
            return newTerminalSession
        }
    }

    fun setCurrentStoredSession() {
        val currentSession = mActivity.getCurrentSession()
        if (currentSession != null)
            mActivity.getPreferences().setCurrentSession(currentSession.mHandle)
        else
            mActivity.getPreferences().setCurrentSession(null)
    }

    /** The current session as stored or the last one if that does not exist. */
    fun getCurrentStoredSessionOrLast(): TerminalSession? {
        val stored = getCurrentStoredSession()

        if (stored != null) {
            // If a stored session is in the list of currently running sessions, then return it
            return stored
        } else {
            // Else return the last session currently running
            val service = mActivity.getTermuxService() ?: return null

            val termuxSession: TermuxSession? = service.getLastTermuxSession()
            if (termuxSession != null)
                return termuxSession.terminalSession
            else
                return null
        }
    }

    private fun getCurrentStoredSession(): TerminalSession? {
        val sessionHandle = mActivity.getPreferences().getCurrentSession()
            ?: return null

        // Check if the session handle found matches one of the currently running sessions
        val service = mActivity.getTermuxService() ?: return null

        return service.getTerminalSessionForHandle(sessionHandle)
    }

    /**
     * Close a session from the sessions bar. A running session is asked to exit and is removed once
     * its process has finished, while an already finished session is removed immediately.
     */
    fun closeSession(session: TerminalSession?) {
        if (session == null) return

        val willExitLater = session.isRunning()
        mStatusIndicatorRouter.onClosed(session, willExitLater)
        if (willExitLater) {
            session.finishIfRunning()
        } else {
            removeFinishedSession(session)
        }
    }

    fun removeFinishedSession(finishedSession: TerminalSession) {
        // Return pressed with finished session - remove it.
        val service = mActivity.getTermuxService() ?: return
        val wasCurrent = mActivity.getCurrentSession() === finishedSession

        var index = service.removeTermuxSession(finishedSession)
        // The bar id and the allocator's reference must not outlive the session.
        mActivity.forgetSessionId(finishedSession)

        val size = service.getTermuxSessionsSize()
        if (size == 0) {
            // There are no sessions to show, so finish the activity.
            mActivity.finishActivityIfNotFinishing()
        } else if (wasCurrent || mActivity.getCurrentSession() == null) {
            // Closing a background tab must not pull the user out of the session they are using.
            if (index >= size) {
                index = size - 1
            }
            val termuxSession: TermuxSession? = service.getTermuxSession(index)
            if (termuxSession != null)
                setCurrentSession(termuxSession.terminalSession)
        }
    }

    fun termuxSessionListNotifyUpdated() {
        mActivity.termuxSessionListNotifyUpdated()
    }

    fun checkAndScrollToSession(session: TerminalSession) {
        if (!mActivity.isVisible()) return
        // The top sessions bar shows the active session and scrolls it into view on its own; just
        // rebuild its snapshot. Config may be stale, e.g. the current-session flag not updated.
        termuxSessionListNotifyUpdated()
    }


    fun checkForFontAndColors() {
        try {
            val colorsFile = TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE
            val fontFile = TermuxConstants.TERMUX_FONT_FILE

            val props = Properties()
            if (colorsFile.isFile) {
                FileInputStream(colorsFile).use { input -> props.load(input) }
            }

            TerminalColors.COLOR_SCHEME.updateWith(props)
            val session = mActivity.getCurrentSession()
            if (session != null && session.emulator != null) {
                session.emulator.reloadColorScheme()
            }
            updateBackgroundColor()

            val baseTypeface = if (fontFile.exists() && fontFile.length() > 0) {
                Typeface.createFromFile(fontFile)
            } else {
                Typeface.MONOSPACE
            }
            val appearancePreferences = mActivity.getSharedPreferences(
                AppearancePreferenceKeys.PREFERENCES_FILE,
                Context.MODE_PRIVATE,
            )
            val weight = sanitizeFontWeight(
                appearancePreferences.getInt(AppearancePreferenceKeys.FONT_WEIGHT, DEFAULT_FONT_WEIGHT),
            )
            val newTypeface = runCatching { Typeface.create(baseTypeface, weight, false) }
                .getOrDefault(baseTypeface)
            mActivity.getTerminalView().setTypeface(newTypeface)
            // The appearance screen owns the ligature preference; the constants are the read-site contract.
            mActivity.getTerminalView().setLigaturesEnabled(
                appearancePreferences.getBoolean(
                    AppearancePreferenceKeys.LIGATURES,
                    AppearancePreferenceKeys.LIGATURES_DEFAULT,
                ),
            )
        } catch (e: Exception) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Error in checkForFontAndColors()", e)
        }
    }

    fun updateBackgroundColor() {
        if (!mActivity.isVisible()) return
        // The selection handles follow the accent, but only while it stays visible on the terminal
        // background; HandleTint falls back to white/black when the accent would vanish.
        val current = mActivity.getCurrentSession()
        if (current != null && current.emulator != null) {
            val terminalBackground =
                current.emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]
            mActivity.getTerminalView().setSelectionHandleTint(
                HandleTint.handleTint(terminalBackground, shellAccentColor(mActivity)),
            )
        }
        if (mActivity.shouldUseWallpaperTerminalBackground() || mActivity.shouldUseCustomImageTerminalBackground()) {
            // The decor background is the wallpaper/image, not the terminal palette, so it must not be
            // repainted. Still repaint the terminal view: a palette-only change (OSC 4/10/11/12) neither
            // dirties a row nor ticks the change counter, so this callback is its only repaint signal.
            // The view compares its palette change counter and only invalidates on an actual change.
            val terminalView: TerminalView? = mActivity.getTerminalView()
            if (terminalView != null) terminalView.onPaletteChanged()
            return
        }
        val session = mActivity.getCurrentSession()
        if (session != null && session.emulator != null) {
            val terminalBackground = session.emulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]
            val window = mActivity.getWindow()
            val decor = window.decorView
            decor.setBackgroundColor(terminalBackground)
            // Transparent system bars show the terminal background painted on the decor, so their
            // icons must follow that surface rather than the chrome colour scheme.
            val chromeBackground = shellColors(mActivity).background
            @Suppress("DEPRECATION")
            val statusBarColor = window.statusBarColor
            @Suppress("DEPRECATION")
            val navigationBarColor = window.navigationBarColor
            val statusBacking = barBackingColor(
                statusBarColor,
                chromeBackground,
                (decor.background as? ColorDrawable)?.color ?: terminalBackground,
                terminalBackground,
            )
            val navigationBacking = barBackingColor(
                navigationBarColor,
                chromeBackground,
                (decor.background as? ColorDrawable)?.color ?: terminalBackground,
                terminalBackground,
            )
            WindowCompat.getInsetsController(window, decor).apply {
                isAppearanceLightStatusBars = !barIconsShouldBeLight(statusBarColor, statusBacking)
                isAppearanceLightNavigationBars = !barIconsShouldBeLight(navigationBarColor, navigationBacking)
            }
        }
    }

    companion object {
        private const val MAX_SESSIONS = 8

        private const val LOG_TAG = "TermuxTerminalSessionActivityClient"
    }
}
