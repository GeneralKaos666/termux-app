package com.termux.view

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.AttributeSet
import android.util.Log
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.Menu
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityManager
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Scroller
import androidx.annotation.RequiresApi
import com.termux.terminal.SearchMatch
import com.termux.terminal.TerminalBuffer
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.view.textselection.TextSelectionCursorController

/** View displaying and interacting with a [TerminalSession]. */
class TerminalView(context: Context, attributes: AttributeSet?) : View(context, attributes) {

    /** The currently displayed terminal session, whose emulator is [mEmulator]. */
    @JvmField
    var mTermSession: TerminalSession? = null

    /** Our terminal emulator whose session is [mTermSession]. */
    @JvmField
    var mEmulator: TerminalEmulator? = null

    @JvmField
    var mRenderer: TerminalRenderer? = null

    /** Whether ligatures are requested; carried across the renderer rebuilds in setTextSize/setTypeface. */
    private var mLigaturesEnabled = true

    lateinit var mClient: TerminalViewClient

    /** Text-selection lifecycle, created lazily with its controller. */
    internal val selection = TextSelectionDelegate(this) { mClient }

    private var mChoreographer: Choreographer? = null

    /** Observes the system animator scale so a change while attached stops or resumes the cursor. */
    private var mAnimatorScaleObserver: ContentObserver? = null

    /** The controller posts one stable lambda; this adapter maps it to a Choreographer callback. */
    private var mCursorFrameAction: (() -> Unit)? = null
    private val mCursorFrameCallback = Choreographer.FrameCallback { mCursorFrameAction?.invoke() }

    private val mCursorFrameScheduler = object : FrameScheduler {
        override fun post(callback: () -> Unit) {
            mCursorFrameAction = callback
            val choreographer = mChoreographer ?: Choreographer.getInstance().also { mChoreographer = it }
            choreographer.postFrameCallback(mCursorFrameCallback)
        }

        override fun remove(callback: () -> Unit) {
            if (mCursorFrameAction !== callback) return
            mCursorFrameAction = null
            mChoreographer?.removeFrameCallback(mCursorFrameCallback)
        }
    }

    /** Owns the cursor fade/glide state; the view only supplies Android glue and invalidation. */
    internal val cursorBlink: CursorBlinkController = CursorBlinkController(
        mCursorFrameScheduler,
        { SystemClock.uptimeMillis() },
    ) { oldRow, oldCol, newRow, newCol ->
        cursorBlink.markCursorOnlyFrame()
        invalidateCursor(oldRow, oldCol, newRow, newCol)
    }

    init {
        cursorBlink.animatorScale = readAnimatorDurationScale()
    }

    /** The top row of text to display; the clamp rules live in [TerminalViewport]. */
    private val mViewport = TerminalViewport()

    /** Search hits in absolute rows, plus the index of the active one. */
    private var mSearchMatches: List<SearchMatch> = emptyList()
    private var mSearchActiveIndex = -1

    /** Owns the kitty animation ticker; the view only supplies geometry and invalidation. */
    private val mAnimator = TerminalAnimator(object : TerminalAnimator.Host {
        override val emulator: TerminalEmulator? get() = mEmulator
        override val topRow: Int get() = mViewport.topRow
        override val canScheduleTick: Boolean
            get() = isAttachedToWindow && windowVisibility == View.VISIBLE
        override val viewWidth: Int get() = width
        override val viewHeight: Int get() = height
        override val fontLineSpacing: Float get() = mRenderer!!.mFontLineSpacing.toFloat()
        override val fontLineSpacingAndAscent: Float get() = mRenderer!!.mFontLineSpacingAndAscent.toFloat()
        override val fontWidth: Float get() = mRenderer!!.mFontWidth

        override fun invalidate() {
            this@TerminalView.invalidate()
        }

        override fun invalidate(left: Int, top: Int, right: Int, bottom: Int) {
            this@TerminalView.invalidate(left, top, right, bottom)
        }
    })

    @JvmField
    var mDefaultSelectors = intArrayOf(-1, -1, -1, -1)

    @JvmField
    var mScaleFactor = 1f

    @JvmField
    val mGestureRecognizer: GestureAndScaleRecognizer

    private val mGestureHandler: TerminalGestureHandler

    /** Owns key and IME handling; the view keeps the Android overrides and delegates here. */
    private val mKeyHandler = TerminalKeyHandler(object : TerminalKeyHandler.Host {
        override val view: View get() = this@TerminalView
        override val client: TerminalViewClient get() = mClient
        override val session: TerminalSession? get() = mTermSession
        override val emulator: TerminalEmulator? get() = mEmulator
        override var combiningAccent: Int
            get() = mCombiningAccent
            set(value) {
                mCombiningAccent = value
            }

        override fun isSelectingText(): Boolean = this@TerminalView.isSelectingText()
        override fun stopTextSelectionMode() = this@TerminalView.stopTextSelectionMode()
        override fun invalidate() {
            this@TerminalView.invalidate()
        }

        override fun doScroll(event: MotionEvent, rowsDown: Int) = this@TerminalView.doScroll(event, rowsDown)
        override fun superKeyDown(keyCode: Int, event: KeyEvent): Boolean = superOnKeyDown(keyCode, event)
        override fun superKeyUp(keyCode: Int, event: KeyEvent): Boolean = superOnKeyUp(keyCode, event)
    })

    /** Keep track of where mouse touch event started which we report as mouse scroll. */
    private var mMouseScrollStartX = -1
    private var mMouseScrollStartY = -1

    /** Keep track of the time when a touch event leading to sending mouse scroll events started. */
    private var mMouseStartDownTime = -1L

    @JvmField
    val mScroller: Scroller

    /** What was left in from scrolling movement. */
    @JvmField
    var mScrollRemainder = 0f

    /** If non-zero, this is the last unicode code point received if that was a combining character. */
    @JvmField
    var mCombiningAccent = 0

    /**
     * The buffer's change counter as of the last completed draw, or `-1` when nothing has been
     * drawn yet (session/emulator rebind). A mismatch with the current counter forces a full repaint.
     */
    private var mLastSeenChangeCounter = -1L

    /** The cursor cell painted by the last draw; the renderer paints the cursor into the row band. */
    private var mLastCursorRow = -1
    private var mLastCursorCol = -1

    /** Whether the last draw painted in reverse video; `CSI ? 5 h/l` changes no cell. */
    private var mLastReverseVideo = false

    /** Whether the last draw painted the cursor at all; `CSI ? 25 h/l` changes no cell. */
    private var mLastCursorVisible = false

    /** Cursor shape painted by the last draw; `DECSCUSR` changes no cell. */
    private var mLastCursorStyle = -1

    /** Palette change counter as of the last completed draw, or `-1` before the first draw. */
    private var mLastPaletteChangeCounter = -1

    /** Reused to avoid allocating a [Rect] on every [onDraw]. */
    private val mClipBounds = Rect()

    /**
     * The current AutoFill type returned for [View.getAutofillType] by [getAutofillType].
     *
     * The default is [View.AUTOFILL_TYPE_NONE] so that AutoFill UI, like toolbar above keyboard
     * is not shown automatically, like on Activity starts/View create. This value should be updated
     * to required value, like [View.AUTOFILL_TYPE_TEXT] before calling
     * [AutofillManager.requestAutofill] so that AutoFill UI shows. The updated value
     * set will automatically be restored to [View.AUTOFILL_TYPE_NONE] in
     * [autofill] so that AutoFill UI isn't shown anymore by calling [resetAutoFill].
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private var mAutoFillType = View.AUTOFILL_TYPE_NONE

    /**
     * The current AutoFill type returned for [View.getImportantForAutofill] by
     * [getImportantForAutofill].
     *
     * The default is [View.IMPORTANT_FOR_AUTOFILL_NO] so that view is not considered important
     * for AutoFill. This value should be updated to required value, like
     * [View.IMPORTANT_FOR_AUTOFILL_YES] before calling [AutofillManager.requestAutofill]
     * so that Android and apps consider the view as important for AutoFill to process the request.
     * The updated value set will automatically be restored to [View.IMPORTANT_FOR_AUTOFILL_NO] in
     * [autofill] by calling [resetAutoFill].
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private var mAutoFillImportance = View.IMPORTANT_FOR_AUTOFILL_NO

    /**
     * The current AutoFill hints returned for [View.getAutofillHints] by [getAutofillHints].
     *
     * The default is an empty `string[]`. This value should be updated to required value. The
     * updated value set will automatically be restored an empty `string[]` in
     * [autofill] by calling [resetAutoFill].
     */
    private var mAutoFillHints = emptyArray<String>()

    private val mAccessibilityEnabled: Boolean

    init {
        mScroller = Scroller(context)

        mGestureHandler = TerminalGestureHandler(context, object : TerminalGestureHandler.Host {
            override val emulator: TerminalEmulator? get() = mEmulator
            override val client: TerminalViewClient get() = mClient
            override val cellHeight: Int get() = mRenderer!!.mFontLineSpacing
            override val viewportTopRow: Int get() = mViewport.topRow
            override val scroller: Scroller get() = mScroller
            override var scrollRemainder: Float
                get() = mScrollRemainder
                set(value) { mScrollRemainder = value }
            override var scaleFactor: Float
                get() = mScaleFactor
                set(value) { mScaleFactor = value }

            override fun isSelectingText(): Boolean = this@TerminalView.isSelectingText()
            override fun stopTextSelection() = stopTextSelectionMode()
            override fun startTextSelection(event: MotionEvent) = startTextSelectionMode(event)
            override fun requestViewFocus(): Boolean = requestFocus()
            override fun columnAndRow(event: MotionEvent, relativeToScroll: Boolean): IntArray =
                getColumnAndRow(event, relativeToScroll)
            override fun linkAt(row: Int, column: Int): String? = mEmulator?.let { getLinkUriAt(it, row, column) }
            override fun sendMouseEvent(event: MotionEvent, button: Int, pressed: Boolean) =
                sendMouseEventCode(event, button, pressed)
            override fun scroll(event: MotionEvent, rows: Int) = doScroll(event, rows)
            override fun showContextMenu() { this@TerminalView.showContextMenu() }
            override fun pasteFromClipboard() {
                val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clipData: ClipData? = clipboardManager.primaryClip
                if (clipData != null) {
                    val clipItem: ClipData.Item? = clipData.getItemAt(0)
                    if (clipItem != null) {
                        val text = clipItem.coerceToText(context)
                        if (!TextUtils.isEmpty(text)) mEmulator!!.paste(text.toString())
                    }
                }
            }
            override fun updateSelectionToolbar(event: MotionEvent) = updateFloatingToolbarVisibility(event)
            override fun hapticFeedback() { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
            override fun post(action: Runnable) { this@TerminalView.post(action) }
        })
        mGestureRecognizer = mGestureHandler.recognizer

        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        mAccessibilityEnabled = am.isEnabled
    }

    /**
     * @param client The [TerminalViewClient] interface implementation to allow
     *                           for communication between [TerminalView] and its client.
     */
    fun setTerminalViewClient(client: TerminalViewClient) {
        this.mClient = client
    }

    /**
     * Sets whether terminal view key logging is enabled or not.
     *
     * @param value The boolean value that defines the state.
     */
    fun setIsTerminalViewKeyLoggingEnabled(value: Boolean) {
        TERMINAL_VIEW_KEY_LOGGING_ENABLED = value
    }

    /**
     * Attach a [TerminalSession] to this view.
     *
     * @param session The [TerminalSession] this view will be displaying.
     */
    fun attachSession(session: TerminalSession): Boolean {
        if (session === mTermSession) return false

        mTermSession = session
        mEmulator = null
        mCombiningAccent = 0
        // Matches belong to the previous session; drawing them here would be meaningless.
        clearSearchHighlights()
        mAnimator.reset()
        resetDirtyRepaintState()

        // The emulator's cached value will be read in `updateSize()` when emulator is set.
        setTopRow(0, false)

        updateSize()

        // Wait with enabling the scrollbar until we have a terminal to get scroll position from.
        isVerticalScrollBarEnabled = true
        mAnimator.reconcileAnimations()

        return true
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) mAnimator.reconcileAnimations() else mAnimator.stopTicking()
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        return mKeyHandler.onCreateInputConnection(outAttrs)
    }

    override fun computeVerticalScrollRange(): Int {
        val emulator = mEmulator ?: return 1
        return mViewport.scrollRange(emulator.screen.activeRows)
    }

    override fun computeVerticalScrollExtent(): Int {
        val emulator = mEmulator ?: return 1
        return mViewport.scrollExtent(emulator.mRows)
    }

    override fun computeVerticalScrollOffset(): Int {
        val emulator = mEmulator ?: return 1
        return mViewport.scrollOffset(emulator.screen.activeRows, emulator.mRows)
    }

    fun onScreenUpdated() {
        onScreenUpdated(false)
    }

    fun onScreenUpdated(skipScrollingIn: Boolean) {
        val emulator = mEmulator ?: return
        var skipScrolling = skipScrollingIn

        // Captured before the clamp below, so a clamp-induced viewport move counts as a scroll.
        val topRowBefore = mViewport.topRow

        val rowsInHistory = emulator.screen.activeTranscriptRows
        if (mViewport.topRow < -rowsInHistory) setTopRow(-rowsInHistory)

        if (isSelectingText() || emulator.isAutoScrollDisabled) {
            // Do not scroll when selecting text.
            val rowShift = emulator.scrollCounter
            if (-mViewport.topRow + rowShift > rowsInHistory) {
                // .. unless we're hitting the end of history transcript, in which
                // case we abort text selection and scroll to end.
                if (isSelectingText())
                    stopTextSelectionMode()

                if (emulator.isAutoScrollDisabled) {
                    setTopRow(-rowsInHistory)
                    skipScrolling = true
                }
            } else {
                skipScrolling = true
                setTopRow(mViewport.topRow - rowShift)
                decrementYTextSelectionCursors(rowShift)
            }
        }

        if (!skipScrolling && mViewport.topRow != 0) {
            // Scroll down if not already there.
            if (mViewport.topRow < -3) {
                // Awaken scroll bars only if scrolling a noticeable amount
                // - we do not want visible scroll bars during normal typing
                // of one row at a time.
                awakenScrollBars()
            }
            setTopRow(0)
        }

        emulator.clearScrollCounter()

        val screen: TerminalBuffer = emulator.screen
        val topRowChanged = (mViewport.topRow != topRowBefore)
        // The renderer paints the cursor into the row band, and reverse video (CSI ? 5 h/l) changes no
        // cell, so neither would dirty a row or tick the change counter: compare against the last draw.
        val overlayChanged = emulator.cursorRow != mLastCursorRow ||
            emulator.cursorCol != mLastCursorCol ||
            emulator.isReverseVideo != mLastReverseVideo ||
            emulator.shouldCursorBeVisible() != mLastCursorVisible ||
            emulator.cursorStyle != mLastCursorStyle ||
            emulator.mColors.changeCounter != mLastPaletteChangeCounter

        val decision = RowInvalidation.decide(
            mLastSeenChangeCounter,
            screen.changeCounter, topRowChanged || overlayChanged,
            RowInvalidation.dirtyByIndex(screen, mViewport.topRow, emulator.mRows),
            emulator.mRows, height,
            mRenderer!!.mFontLineSpacing, mRenderer!!.mFontLineSpacingAndAscent,
        )

        if (decision.kind == RowInvalidation.Result.FULL) {
            invalidate()
        } else if (decision.kind == RowInvalidation.Result.RANGE) {
            invalidate(0, decision.topPx, width, decision.bottomPx)
        }
        // Result.NONE: nothing visible changed, so deliberately do not invalidate.

        if (mAccessibilityEnabled) contentDescription = getText()
        mAnimator.reconcileAnimations()
    }

    /**
     * Repaints when the palette changed since the last draw, and is a no-op otherwise. A palette-only
     * change (OSC 4/10/11/12/104) dirties no row and ticks no change counter, so it never reaches
     * [onScreenUpdated]; the hosting activity calls this from its
     * `onColorsChanged` path instead of a blanket [invalidate].
     */
    fun onPaletteChanged() {
        val emulator = mEmulator ?: return
        if (emulator.mColors.changeCounter != mLastPaletteChangeCounter) {
            invalidate()
        }
    }

    /** This must be called by the hosting activity in [Activity.onContextMenuClosed]
     * when context menu for the [TerminalView] is started by
     * TextSelectionCursorController.ACTION_MORE is closed. */
    fun onContextMenuClosed(menu: Menu) {
        selection.onContextMenuClosed(menu)
    }

    /**
     * Sets the colour the text-selection handles are drawn in, and applies it to handles that
     * already exist.
     *
     * @param color an opaque ARGB colour, or 0 to keep the drawables' built-in colour.
     */
    fun setSelectionHandleTint(color: Int) {
        selection.handleTint = color
    }

    fun getSelectionHandleTint(): Int = selection.handleTint

    /**
     * Sets the text size, which in turn sets the number of rows and columns.
     *
     * @param textSize the new font size, in density-independent pixels.
     */
    fun setTextSize(textSize: Int) {
        mRenderer = TerminalRenderer(
            textSize,
            if (mRenderer == null) Typeface.MONOSPACE else mRenderer!!.mTypeface, mLigaturesEnabled,
        )
        updateSize()
        invalidate()
    }

    fun setTypeface(newTypeface: Typeface?) {
        mRenderer = TerminalRenderer(mRenderer!!.mTextSize, newTypeface, mLigaturesEnabled)
        updateSize()
        invalidate()
    }

    /**
     * Sets whether the font's ligatures are used. The feature string cannot change the cell metrics, so a change
     * only needs the renderer rebuilt and the view repainted; no re-layout is requested.
     */
    fun setLigaturesEnabled(ligaturesEnabled: Boolean) {
        if (mLigaturesEnabled == ligaturesEnabled) return
        mLigaturesEnabled = ligaturesEnabled
        if (mRenderer != null) {
            mRenderer = TerminalRenderer(mRenderer!!.mTextSize, mRenderer!!.mTypeface, mLigaturesEnabled)
        }
        invalidate()
    }

    override fun onCheckIsTextEditor(): Boolean {
        return true
    }

    override fun isOpaque(): Boolean {
        return true
    }

    /**
     * Get the zero indexed column and row of the terminal view for the
     * position of the event.
     *
     * @param event The event with the position to get the column and row for.
     * @param relativeToScroll If true the column number will take the scroll
     * position into account. E.g. if scrolled 3 lines up and the event
     * position is in the top left, column will be -3 if relativeToScroll is
     * true and 0 if relativeToScroll is false.
     * @return Array with the column and row.
     */
    fun getColumnAndRow(event: MotionEvent, relativeToScroll: Boolean): IntArray {
        val renderer = mRenderer!!
        val column = (event.x / renderer.mFontWidth).toInt()
        var row = ((event.y - renderer.mFontLineSpacingAndAscent) / renderer.mFontLineSpacing).toInt()
        if (relativeToScroll) {
            row += mViewport.topRow
        }
        return intArrayOf(column, row)
    }

    /** Send a single mouse event code to the terminal. */
    fun sendMouseEventCode(e: MotionEvent, button: Int, pressed: Boolean) {
        val columnAndRow = getColumnAndRow(e, false)
        var x = columnAndRow[0] + 1
        var y = columnAndRow[1] + 1
        if (pressed && (button == TerminalEmulator.MOUSE_WHEELDOWN_BUTTON || button == TerminalEmulator.MOUSE_WHEELUP_BUTTON)) {
            if (mMouseStartDownTime == e.downTime) {
                x = mMouseScrollStartX
                y = mMouseScrollStartY
            } else {
                mMouseStartDownTime = e.downTime
                mMouseScrollStartX = x
                mMouseScrollStartY = y
            }
        }
        mEmulator!!.sendMouseEvent(button, x, y, pressed)
    }

    /** Perform a scroll, either from dragging the screen or by scrolling a mouse wheel. */
    fun doScroll(event: MotionEvent, rowsDown: Int) {
        val emulator = mEmulator ?: return
        val up = rowsDown < 0
        val amount = Math.abs(rowsDown)
        for (i in 0 until amount) {
            if (emulator.isMouseTrackingActive) {
                sendMouseEventCode(event, if (up) TerminalEmulator.MOUSE_WHEELUP_BUTTON else TerminalEmulator.MOUSE_WHEELDOWN_BUTTON, true)
            } else if (emulator.isAlternateBufferActive) {
                // Send up and down key events for scrolling, which is what some terminals do to make scroll work in
                // e.g. less, which shifts to the alt screen without mouse handling.
                mKeyHandler.handleKeyCode(if (up) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN, 0)
            } else {
                mViewport.scrollBy(if (up) -1 else 1, emulator.screen.activeTranscriptRows)
                setTopRow(mViewport.topRow)
                if (!awakenScrollBars()) invalidate()
            }
        }
    }

    /** Overriding [View.onGenericMotionEvent]. */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean =
        mGestureHandler.onGenericMotionEvent(event)

    @SuppressLint("ClickableViewAccessibility")
    @TargetApi(23)
    override fun onTouchEvent(event: MotionEvent): Boolean = mGestureHandler.onTouchEvent(event)

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        if (TERMINAL_VIEW_KEY_LOGGING_ENABLED)
            mClient.logInfo(LOG_TAG, "onKeyPreIme(keyCode=" + keyCode + ", event=" + event + ")")
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            cancelRequestAutoFill()
            if (isSelectingText()) {
                stopTextSelectionMode()
                return true
            } else if (mClient.shouldBackButtonBeMappedToEscape()) {
                // Intercept back button to treat it as escape:
                when (event.action) {
                    KeyEvent.ACTION_DOWN -> return onKeyDown(keyCode, event)
                    KeyEvent.ACTION_UP -> return onKeyUp(keyCode, event)
                }
            }
        } else if (mClient.shouldUseCtrlSpaceWorkaround() &&
            keyCode == KeyEvent.KEYCODE_SPACE && event.isCtrlPressed
        ) {
            /* ctrl+space does not work on some ROMs without this workaround.
               However, this breaks it on devices where it works out of the box. */
            return onKeyDown(keyCode, event)
        }
        return super.onKeyPreIme(keyCode, event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        mKeyHandler.onKeyDown(keyCode, event)

    private fun superOnKeyDown(keyCode: Int, event: KeyEvent): Boolean = super.onKeyDown(keyCode, event)

    /** Called by termux-shared's TerminalExtraKeys; do not remove. */
    fun inputCodePoint(eventSource: Int, codePointIn: Int, controlDownFromEvent: Boolean, leftAltDownFromEvent: Boolean) =
        mKeyHandler.inputCodePoint(eventSource, codePointIn, controlDownFromEvent, leftAltDownFromEvent)

    /** Routes a key code to the session; kept public for the published AAR surface. */
    fun handleKeyCode(keyCode: Int, keyMod: Int): Boolean = mKeyHandler.handleKeyCode(keyCode, keyMod)

    /** Runs the action a key code maps to; kept public for the published AAR surface. */
    fun handleKeyCodeAction(keyCode: Int, keyMod: Int): Boolean = mKeyHandler.handleKeyCodeAction(keyCode, keyMod)

    /**
     * Called when a key is released in the view.
     *
     * @param keyCode The keycode of the key which was released.
     * @param event   A [KeyEvent] describing the event.
     * @return Whether the event was handled.
     */
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        mKeyHandler.onKeyUp(keyCode, event)

    private fun superOnKeyUp(keyCode: Int, event: KeyEvent): Boolean = super.onKeyUp(keyCode, event)

    /**
     * This is called during layout when the size of this view has changed. If you were just added to the view
     * hierarchy, you're called with the old values of 0.
     */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateSize()
    }

    /** Check if the terminal size in rows and columns should be updated. */
    fun updateSize() {
        val viewWidth = width
        val viewHeight = height
        if (viewWidth == 0 || viewHeight == 0 || mTermSession == null) return

        val renderer = mRenderer!!
        // Set to 80 and 24 if you want to enable vttest.
        val newColumns = Math.max(4, (viewWidth / renderer.mFontWidth).toInt())
        val newRows = Math.max(4, (viewHeight - renderer.mFontLineSpacingAndAscent) / renderer.mFontLineSpacing)

        if (mEmulator == null || (newColumns != mEmulator!!.mColumns || newRows != mEmulator!!.mRows)) {
            mTermSession!!.updateSize(newColumns, newRows, renderer.getFontWidth().toInt(), renderer.getFontLineSpacing())
            mEmulator = mTermSession!!.emulator
            resetDirtyRepaintState()
            mClient.onEmulatorSet()

            cursorBlink.emulator = mEmulator

            // Restore cached top row value if session/emulator was switched back from a
            // different session or after activity restart. The top row value also needs to be
            // maintained after opening/closing soft keyboard.
            var topRow = 0
            val emulator = mEmulator
            if (emulator != null) {
                val rowsInHistory = emulator.screen.activeTranscriptRows
                val cachedTopRow = emulator.topRow
                if (cachedTopRow >= -rowsInHistory) {
                    topRow = cachedTopRow
                }
            }
            setTopRow(topRow)

            scrollTo(0, 0)
            invalidate()
            mAnimator.reconcileAnimations()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val emulator = mEmulator
        if (emulator == null) {
            // `.toInt()` matters: Kotlin makes an 8-digit hex literal a Long, which would select the
            // API 29 `drawColor(long)` overload and crash below it (min is 23).
            canvas.drawColor(0xFF000000.toInt())
            // The frame that was going to repaint the cursor cell never happened: do not let the flag leak
            // into the first frame after a rebind, which would skip that frame's dirty-state consumption.
            cursorBlink.consumeCursorOnlyFrame()
        } else {
            // render the terminal view and highlight any selected text
            val sel = mDefaultSelectors
            selection.selectors(sel)

            // Restrict the render to the rows the canvas clip actually covers (the dirty band), with one
            // row of slack on either side. An empty/unbounded clip falls back to the whole visible band;
            // the return value matters, because on a false return the Rect must not be trusted as current.
            val clipKnown = canvas.getClipBounds(mClipBounds) && !mClipBounds.isEmpty
            val band = RenderBand.forClip(
                mViewport.topRow, emulator.mRows, mRenderer!!.mFontLineSpacing,
                clipKnown, mClipBounds.top, mClipBounds.bottom,
            )

            updateCursorAnimationBeforeRender()
            mRenderer!!.setAnimationFrames(mAnimator.frames)
            mRenderer!!.setSearchHighlights(mSearchMatches, mSearchActiveIndex)

            // The eased position is only supplied while the cursor is actually gliding: at rest the inline path
            // draws the bar/underline behind the glyphs and across the whole cluster's cells.
            val cursorEases = cursorBlink.easing && isCursorStyleEaseable(emulator.cursorStyle)
            mRenderer!!.render(
                emulator, canvas, mViewport.topRow, sel[0], sel[1], sel[2], sel[3],
                band.firstRow, band.lastRowExclusive, cursorBlink.alpha, cursorGlowRadius(),
                if (cursorEases) cursorBlink.displayRow else -1f,
                if (cursorEases) cursorBlink.displayCol else -1f,
            )

            // Consume the dirty state only once the frame has been drawn: invalidates coalesce, so this
            // cannot be done when the update arrives. A cursor-only frame repaints just the cursor cell, so it
            // must leave the dirty flags for the next screen update; the change counter and the overlay
            // bookkeeping are advanced either way, or every later update would look like a full repaint.
            val screen = emulator.screen
            if (!cursorBlink.consumeCursorOnlyFrame()) screen.clearDirtyState()
            mLastSeenChangeCounter = screen.changeCounter
            mLastCursorRow = emulator.cursorRow
            mLastCursorCol = emulator.cursorCol
            mLastReverseVideo = emulator.isReverseVideo
            mLastCursorVisible = emulator.shouldCursorBeVisible()
            mLastCursorStyle = emulator.cursorStyle
            mLastPaletteChangeCounter = emulator.mColors.changeCounter

            // render the text selection handles
            renderTextSelection()
        }
    }

    /**
     * Advances the cursor's visual state before a frame is rendered. A bar or underline cursor keeps the
     * position it was last drawn at after the cursor moves, so the animation loop can glide it to the new
     * cell; every other style (and a hidden cursor) snaps, since a block cursor's cell inversion must stay
     * on the true cell. The emulator's cursor is never moved: selection and IME keep using the true cell.
     */
    private fun updateCursorAnimationBeforeRender() {
        val emulator = mEmulator ?: return
        cursorBlink.updateBeforeRender(
            emulator.shouldCursorBeVisible(),
            isCursorStyleEaseable(emulator.cursorStyle),
        )
    }

    /**
     * Whether system animations are enabled. When they are not (the "remove animations" setting is on),
     * the cursor stays steady and fully opaque and a bar or underline cursor snaps to its cell instead of
     * gliding, so no frame loop is started at all.
     */
    private fun animationsEnabled(): Boolean = cursorBlink.animatorScale > 0f

    /** Reads the system animator duration scale; `0` means "remove animations" is on. */
    private fun readAnimatorDurationScale(): Float {
        return Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }

    /**
     * Reacts to the system animator scale changing while the view is attached. With motion allowed the
     * blink resumes; with it removed the cursor is stopped and left steady and fully opaque at its true
     * cell. Mirrors the Compose shell's observer so both follow the setting live, with no restart.
     */
    private fun onAnimatorScaleChanged() {
        // Refresh the scale first: a change from one non-zero scale to another (0.5x to 2x) does not
        // restart the cursor, it only changes the speed the running frame loop uses.
        cursorBlink.animatorScale = readAnimatorDurationScale()
        val emulator = mEmulator ?: return
        if (animationsEnabled()) {
            if (!cursorBlink.blinkRunning) setTerminalCursorBlinkerState(true, true)
        } else {
            stopTerminalCursorBlinker()
            emulator.setCursorBlinkingEnabled(false)
        }
    }

    /** The cursor halo radius: one eighth of the line spacing, but always at least one pixel. */
    private fun cursorGlowRadius(): Float {
        return Math.max(1f, mRenderer!!.mFontLineSpacing / 8f)
    }

    /**
     * Forces the next draw to repaint in full. Called when the session/emulator is (re)bound, where the
     * previous change counter and the previously painted cursor belong to a different buffer.
     */
    private fun resetDirtyRepaintState() {
        mLastSeenChangeCounter = -1L
        mLastCursorRow = -1
        mLastCursorCol = -1
        mLastReverseVideo = false
        mLastCursorVisible = true
        mLastCursorStyle = -1
        mLastPaletteChangeCounter = -1
        cursorBlink.reset()
    }

    fun getCurrentSession(): TerminalSession? {
        return mTermSession
    }

    private fun getText(): CharSequence? {
        val emulator = mEmulator ?: return null
        return emulator.screen.getSelectedText(0, mViewport.topRow, emulator.mColumns, mViewport.topRow + emulator.mRows)
    }

    fun getCursorX(x: Float): Int {
        return TerminalGeometry.cursorColumn(x, mRenderer!!.mFontWidth)
    }

    fun getCursorY(y: Float): Int {
        return TerminalGeometry.cursorRow(y, mRenderer!!.mFontLineSpacing.toFloat(), mViewport.topRow)
    }

    fun getPointX(cx: Int): Int {
        return TerminalGeometry.pointX(cx, mEmulator!!.mColumns, mRenderer!!.mFontWidth)
    }

    fun getPointY(cy: Int): Int {
        return TerminalGeometry.pointY(cy, mViewport.topRow, mRenderer!!.mFontLineSpacing.toFloat())
    }

    fun getTopRow(): Int {
        return mViewport.topRow
    }

    fun setTopRow(topRow: Int) {
        setTopRow(topRow, true)
    }

    fun setTopRow(topRow: Int, updateEmulator: Boolean) {
        val transcriptRows = mEmulator?.screen?.activeTranscriptRows ?: 0
        mViewport.setTopRow(topRow, transcriptRows)
        if (updateEmulator && mEmulator != null) {
            mEmulator!!.setTopRow(mViewport.topRow)
        }
    }

    /** Replaces the highlight set and repaints; [activeIndex] selects the orange match. */
    fun setSearchHighlights(matches: List<SearchMatch>, activeIndex: Int) {
        mSearchMatches = matches.toList()
        mSearchActiveIndex = activeIndex
        invalidate()
    }

    fun clearSearchHighlights() {
        if (mSearchMatches.isEmpty() && mSearchActiveIndex == -1) return
        mSearchMatches = emptyList()
        mSearchActiveIndex = -1
        invalidate()
    }

    /** Scrolls the viewport so [match] is visible, centered when the transcript allows it. */
    fun scrollToSearchMatch(match: SearchMatch) {
        val emulator = mEmulator ?: return
        val transcriptRows = emulator.screen.activeTranscriptRows
        val externalRow = match.startRow - transcriptRows
        setTopRow(SearchScroll.targetTopRow(externalRow, emulator.mRows, transcriptRows))
        invalidate()
    }



    /**
     * Define functions required for AutoFill API
     */
    @RequiresApi(Build.VERSION_CODES.O)
    override fun autofill(value: AutofillValue) {
        if (value.isText) {
            mTermSession!!.write(value.textValue.toString())
        }

        resetAutoFill()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun getAutofillType(): Int {
        return mAutoFillType
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun getAutofillHints(): Array<String> {
        return mAutoFillHints
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun getAutofillValue(): AutofillValue {
        return AutofillValue.forText("")
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun getImportantForAutofill(): Int {
        return mAutoFillImportance
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @Synchronized
    private fun resetAutoFill() {
        // Restore none type so that AutoFill UI isn't shown anymore.
        mAutoFillType = View.AUTOFILL_TYPE_NONE
        mAutoFillImportance = View.IMPORTANT_FOR_AUTOFILL_NO
        mAutoFillHints = emptyArray()
    }

    fun getAutoFillManagerService(): AutofillManager? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null

        return try {
            val context = context ?: return null
            context.getSystemService(AutofillManager::class.java)
        } catch (e: Exception) {
            mClient.logStackTraceWithMessage(LOG_TAG, "Failed to get AutofillManager service", e)
            null
        }
    }

    fun isAutoFillEnabled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false

        return try {
            val autofillManager = getAutoFillManagerService()
            autofillManager != null && autofillManager.isEnabled
        } catch (e: Exception) {
            mClient.logStackTraceWithMessage(LOG_TAG, "Failed to check if Autofill is enabled", e)
            false
        }
    }

    @Synchronized
    fun requestAutoFillUsername() {
        requestAutoFill(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) arrayOf(View.AUTOFILL_HINT_USERNAME) else null,
        )
    }

    @Synchronized
    fun requestAutoFillPassword() {
        requestAutoFill(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) arrayOf(View.AUTOFILL_HINT_PASSWORD) else null,
        )
    }

    @Synchronized
    fun requestAutoFill(autoFillHints: Array<String>?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (autoFillHints == null || autoFillHints.size < 1) return

        try {
            val autofillManager = getAutoFillManagerService()
            if (autofillManager != null && autofillManager.isEnabled) {
                // Update type that will be returned by `getAutofillType()` so that AutoFill UI is shown.
                mAutoFillType = View.AUTOFILL_TYPE_TEXT
                // Update importance that will be returned by `getImportantForAutofill()` so that
                // AutoFill considers the view as important.
                mAutoFillImportance = View.IMPORTANT_FOR_AUTOFILL_YES
                // Update hints that will be returned by `getAutofillHints()` for which to show AutoFill UI.
                mAutoFillHints = autoFillHints
                autofillManager.requestAutofill(this)
            }
        } catch (e: Exception) {
            mClient.logStackTraceWithMessage(LOG_TAG, "Failed to request Autofill", e)
        }
    }

    @Synchronized
    fun cancelRequestAutoFill() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (mAutoFillType == View.AUTOFILL_TYPE_NONE) return

        try {
            val autofillManager = getAutoFillManagerService()
            if (autofillManager != null && autofillManager.isEnabled) {
                resetAutoFill()
                autofillManager.cancel()
            }
        } catch (e: Exception) {
            mClient.logStackTraceWithMessage(LOG_TAG, "Failed to cancel Autofill request", e)
        }
    }

    /**
     * Set terminal cursor blinker rate. It must be between [TERMINAL_CURSOR_BLINK_RATE_MIN]
     * and [TERMINAL_CURSOR_BLINK_RATE_MAX], otherwise it will be disabled.
     *
     * The [setTerminalCursorBlinkerState] must be called after this
     * for changes to take effect if not disabling.
     *
     * @param blinkRate The value to set.
     * @return Returns `true` if setting blinker rate was successfully set, otherwise [@code false}.
     */
    @Synchronized
    fun setTerminalCursorBlinkerRate(blinkRate: Int): Boolean {
        val result: Boolean

        // If cursor blinking rate is not valid
        if (blinkRate != 0 && (blinkRate < TERMINAL_CURSOR_BLINK_RATE_MIN || blinkRate > TERMINAL_CURSOR_BLINK_RATE_MAX)) {
            mClient.logError(LOG_TAG, "The cursor blink rate must be in between " + TERMINAL_CURSOR_BLINK_RATE_MIN + "-" + TERMINAL_CURSOR_BLINK_RATE_MAX + ": " + blinkRate)
            cursorBlink.blinkRate = 0
            result = false
        } else {
            mClient.logVerbose(LOG_TAG, "Setting cursor blinker rate to " + blinkRate)
            cursorBlink.blinkRate = blinkRate
            result = true
        }

        if (cursorBlink.blinkRate == 0) {
            mClient.logVerbose(LOG_TAG, "Cursor blinker disabled")
            stopTerminalCursorBlinker()
        }

        return result
    }

    /**
     * Sets whether cursor blinker should be started or stopped. Cursor blinker will only be
     * started if [CursorBlinkController.blinkRate] does not equal 0 and is between
     * [TERMINAL_CURSOR_BLINK_RATE_MIN] and [TERMINAL_CURSOR_BLINK_RATE_MAX].
     *
     * This should be called when the view holding this activity is resumed or stopped so that
     * cursor blinker does not run when activity is not visible. If you call this on onResume()
     * to start cursor blinking, then ensure that [mEmulator] is set, otherwise wait for the
     * [TerminalViewClient.onEmulatorSet] event after calling [attachSession]
     * for the first session added in the activity since blinking will not start if [mEmulator]
     * is not set, like if activity is started again after exiting it with double back press. Do not
     * call this directly after [attachSession] since [updateSize]
     * may return without setting [mEmulator] since width/height may be 0. Its called again in
     * [onSizeChanged]. Calling on onResume() if emulator is already set
     * is necessary, since onEmulatorSet() may not be called after activity is started after device
     * display timeout with double tap and not power button.
     *
     * It should also be called on the
     * [com.termux.terminal.TerminalSessionClient.onTerminalCursorStateChange]
     * callback when cursor is enabled or disabled so that blinker is disabled if cursor is not
     * to be shown. It should also be checked if activity is visible if blinker is to be started
     * before calling this.
     *
     * It should also be called after terminal is reset with [TerminalSession.reset] in case
     * cursor blinker was disabled before reset due to call to
     * [com.termux.terminal.TerminalSessionClient.onTerminalCursorStateChange].
     *
     * How cursor blinker starting works is by registering a [Runnable] with the looper of
     * the main thread of the app which when run, toggles the cursor blinking state and re-registers
     * itself to be called with the delay set by [CursorBlinkController.blinkRate]. When cursor
     * blinking needs to be disabled, we just cancel any callbacks registered. We don't run our own
     * "thread" and let the thread for the main looper do the work for us, whose usage is also
     * required to update the UI, since it also handles other calls to update the UI as well based
     * on a queue.
     *
     * Note that when moving cursor in text editors like nano, the cursor state is quickly
     * toggled `-> off -> on`, which would call this very quickly sequentially. So that if cursor
     * is moved 2 or more times quickly, like long hold on arrow keys, it would trigger
     * `-> off -> on -> off -> on -> ...`, and the "on" callback at index 2 is automatically
     * cancelled by next "off" callback at index 3 before getting a chance to be run. For this case
     * we log only if [TERMINAL_VIEW_KEY_LOGGING_ENABLED] is enabled, otherwise would clutter
     * the log. We don't start the blinking with a delay to immediately show cursor in case it was
     * previously not visible.
     *
     * @param start If cursor blinker should be started or stopped.
     * @param startOnlyIfCursorEnabled If set to `true`, then it will also be checked if the
     *                                 cursor is even enabled by [TerminalEmulator] before
     *                                 starting the cursor blinker.
     */
    @Synchronized
    fun setTerminalCursorBlinkerState(start: Boolean, startOnlyIfCursorEnabled: Boolean) {
        // Stop any existing cursor blinker callbacks
        stopTerminalCursorBlinker()

        val emulator = mEmulator ?: return

        emulator.setCursorBlinkingEnabled(false)

        if (start) {
            // "Remove animations" is on: keep the cursor steady and fully opaque instead of fading it,
            // and never start the frame loop.
            if (!animationsEnabled()) return
            // If cursor blinker is not enabled or is not valid
            if (cursorBlink.blinkRate < TERMINAL_CURSOR_BLINK_RATE_MIN || cursorBlink.blinkRate > TERMINAL_CURSOR_BLINK_RATE_MAX)
                return
            // If cursor blinder is to be started only if cursor is enabled
            else if (startOnlyIfCursorEnabled && !emulator.isCursorEnabled) {
                if (TERMINAL_VIEW_KEY_LOGGING_ENABLED)
                    mClient.logVerbose(LOG_TAG, "Ignoring call to start cursor blinker since cursor is not enabled")
                return
            }

            // Start cursor blinker runnable
            if (TERMINAL_VIEW_KEY_LOGGING_ENABLED)
                mClient.logVerbose(LOG_TAG, "Starting cursor blinker with the blink rate " + cursorBlink.blinkRate)
            emulator.setCursorBlinkingEnabled(true)
            // The fade replaces the hard on/off toggle: the blink state stays visible and the envelope owns the alpha.
            emulator.setCursorBlinkState(true)
            cursorBlink.emulator = mEmulator
            cursorBlink.startBlinking()
        }
    }

    /**
     * Cancel the terminal cursor blinker callbacks
     */
    private fun stopTerminalCursorBlinker() {
        if (cursorBlink.blinkRunning && TERMINAL_VIEW_KEY_LOGGING_ENABLED)
            mClient.logVerbose(LOG_TAG, "Stopping cursor blinker")
        // A faded or gliding cursor must be redrawn opaque at its true cell when the animation stops.
        val wasAnimating = cursorBlink.alpha != 1f || cursorBlink.easing
        cursorBlink.stop()
        if (wasAnimating) postInvalidate()
    }

    /**
     * Invalidates only the pixels the cursor occupies — its previous and its current cell, plus the halo — so a
     * fade or a glide does not repaint the whole view on every frame. The requested frame is flagged as
     * cursor-only, so [onDraw] leaves the dirty state for the next screen update.
     */
    private fun invalidateCursor(oldRow: Float, oldCol: Float, newRow: Float, newCol: Float) {
        if (mRenderer == null) {
            postInvalidate()
            return
        }
        val glow = cursorGlowRadius()
        val left = Math.min(oldCol, newCol) * mRenderer!!.mFontWidth - glow
        val right = (Math.max(oldCol, newCol) + 1f) * mRenderer!!.mFontWidth + glow
        val top = mRenderer!!.mFontLineSpacingAndAscent +
            (Math.min(oldRow, newRow) - mViewport.topRow) * mRenderer!!.mFontLineSpacing - glow
        val bottom = mRenderer!!.mFontLineSpacingAndAscent +
            (Math.max(oldRow, newRow) - mViewport.topRow + 1f) * mRenderer!!.mFontLineSpacing + glow
        cursorBlink.markCursorOnlyFrame()
        // Only reached from the animation runnable, which always runs on the main thread.
        invalidate(
            Math.floor(left.toDouble()).toInt(), Math.floor(top.toDouble()).toInt(),
            Math.ceil(right.toDouble()).toInt(), Math.ceil(bottom.toDouble()).toInt(),
        )
    }

    /**
     * Define functions required for text selection and its handles.
     */
    fun getTextSelectionCursorController(): TextSelectionCursorController = selection.controller()

    private fun renderTextSelection() {
        selection.render()
    }

    fun isSelectingText(): Boolean = selection.isSelecting()

    /** Get the currently selected text if selecting. */
    fun getSelectedText(): String? = selection.selectedText()

    /** Get the selected text stored before "MORE" button was pressed on the context menu. */
    fun getStoredSelectedText(): String? = selection.storedSelectedText()

    /** Unset the selected text stored before "MORE" button was pressed on the context menu. */
    fun unsetStoredSelectedText() = selection.unsetStoredSelectedText()

    fun startTextSelectionMode(event: MotionEvent) {
        selection.start(event)
    }

    fun stopTextSelectionMode() {
        selection.stop()
    }

    private fun decrementYTextSelectionCursors(decrement: Int) {
        selection.decrementCursors(decrement)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        mAnimator.reconcileAnimations()

        selection.onAttached()

        // Follow the "remove animations" setting while the view is on screen: toggling it stops or
        // resumes the cursor without the activity being recreated. Re-read the current scale now,
        // since the observer only reports later changes.
        cursorBlink.animatorScale = readAnimatorDurationScale()
        if (mAnimatorScaleObserver == null) {
            mAnimatorScaleObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    onAnimatorScaleChanged()
                }
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            mAnimatorScaleObserver!!,
        )
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        mAnimator.stopTicking()

        // A detached view still gets its frame callbacks, so stop the loop rather than fade a cursor
        // that nobody draws.
        stopTerminalCursorBlinker()

        if (mAnimatorScaleObserver != null) {
            context.contentResolver.unregisterContentObserver(mAnimatorScaleObserver!!)
        }

        selection.onDetached()
        mGestureHandler.abortFling()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        mEmulator?.sendFocusEvent(hasWindowFocus)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    fun hideFloatingToolbar() {
        selection.hideFloatingToolbar()
    }

    fun updateFloatingToolbarVisibility(event: MotionEvent) {
        selection.updateFloatingToolbarVisibility(event)
    }

    companion object {

        /** Log terminal view key and IME events. */
        internal var TERMINAL_VIEW_KEY_LOGGING_ENABLED = false

        const val TERMINAL_CURSOR_BLINK_RATE_MIN = 100
        const val TERMINAL_CURSOR_BLINK_RATE_MAX = 2000

        /**
         * The [KeyEvent] is generated from a virtual keyboard, like manually with the [KeyEvent.KeyEvent] constructor.
         */
        @JvmField
        val KEY_EVENT_SOURCE_VIRTUAL_KEYBOARD = KeyCharacterMap.VIRTUAL_KEYBOARD // -1

        /**
         * The [KeyEvent] is generated from a non-physical device, like if 0 value is returned by [KeyEvent.getDeviceId].
         */
        const val KEY_EVENT_SOURCE_SOFT_KEYBOARD = 0

        internal const val LOG_TAG = "TerminalView"

        /**
         * @return the sanitized link URI at the given screen cell, or `null` when there is no
         * dispatchable link there (no link, out of bounds, or disallowed scheme). The row is relative to
         * the scroll position, as [getColumnAndRow] produces it, so rows above
         * the visible screen resolve against scrollback. Pure, so the hit-test can be unit-tested without a
         * [MotionEvent].
         */
        @JvmStatic
        fun getLinkUriAt(emulator: TerminalEmulator, row: Int, column: Int): String? {
            val screen: TerminalBuffer = emulator.screen
            val oldestRow = -screen.activeTranscriptRows
            if (row < oldestRow || row >= emulator.mRows || column < 0 || column >= emulator.mColumns) return null
            val linkId = screen.getLinkIdAt(row, column)
            if (linkId == 0) return null
            val uri = screen.getLink(linkId)
            val sanitized = LinkUris.sanitize(uri)
            if (sanitized == null) {
                // Only a URI the registry actually holds can be rejected by the allow-list; an unknown id
                // (already garbage collected) is simply not a link any more.
                if (uri != null) Log.w(LOG_TAG, "Dropped OSC 8 hyperlink with disallowed scheme: $uri")
                return null
            }
            return sanitized
        }

        /** Whether the cursor style is drawn at an eased position; a block cursor must stay on its cell. */
        private fun isCursorStyleEaseable(cursorStyle: Int): Boolean {
            return cursorStyle == TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR ||
                cursorStyle == TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE
        }
    }
}
