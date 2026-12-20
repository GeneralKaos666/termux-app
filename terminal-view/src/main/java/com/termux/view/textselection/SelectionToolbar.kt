package com.termux.view.textselection

import android.annotation.SuppressLint
import android.graphics.Rect
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.termux.view.SelectionToolbarStyle
import com.termux.view.TerminalView

internal data class SelectionToolbarPlacement(val x: Int, val y: Int)

/**
 * Places the toolbar above the selection, centred on it, and flips below when there is no room
 * above. Both axes stay inside the anchor's bounds so it can never hang off the terminal edge.
 */
internal fun placeSelectionToolbar(
    anchorLeft: Int,
    anchorTop: Int,
    anchorWidth: Int,
    anchorHeight: Int,
    selectionLeft: Int,
    selectionTop: Int,
    selectionRight: Int,
    selectionBottom: Int,
    toolbarWidth: Int,
    toolbarHeight: Int,
    gapPx: Int,
): SelectionToolbarPlacement {
    val anchorRight = anchorLeft + anchorWidth
    val anchorBottom = anchorTop + anchorHeight
    val maxX = (anchorRight - toolbarWidth).coerceAtLeast(anchorLeft)
    val centerX = anchorLeft + (selectionLeft + selectionRight) / 2
    val x = (centerX - toolbarWidth / 2).coerceIn(anchorLeft, maxX)

    val above = anchorTop + selectionTop - toolbarHeight - gapPx
    val below = anchorTop + selectionBottom + gapPx
    val maxY = (anchorBottom - toolbarHeight).coerceAtLeast(anchorTop)
    val y = if (above in anchorTop..maxY) above else below.coerceIn(anchorTop, maxY)
    return SelectionToolbarPlacement(x, y)
}

/**
 * The floating Copy / Paste / More toolbar shown for a terminal text selection.
 *
 * The platform ActionMode floating toolbar hardcodes its own rounded background and cannot read
 * the app's corner setting, so the app supplies the styled background and colours through
 * [SelectionToolbarStyle]. This keeps the three actions, their placement and dismissal behaviour.
 */
internal class SelectionToolbar(
    private val anchor: TerminalView,
    style: SelectionToolbarStyle,
    private val selectionRect: (Rect) -> Unit,
    items: List<Item>,
    private val onAction: (Int) -> Unit,
) {
    data class Item(val actionId: Int, val labelRes: Int, val enabled: Boolean = true)

    private val density = anchor.resources.displayMetrics.density
    private val rect = Rect()
    private val location = IntArray(2)
    private val content: LinearLayout
    private val popup: PopupWindow
    private val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        updatePosition()
    }
    private var measuredWidth = 0
    private var measuredHeight = 0

    init {
        content = LinearLayout(anchor.context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = style.background
            clipToPadding = false
        }

        items.forEach { item ->
            val text = anchor.context.getString(item.labelRes)
            val button = TextView(anchor.context).apply {
                this.text = text
                contentDescription = text
                setTextColor(style.textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                isSingleLine = true
                includeFontPadding = false
                minHeight = dp(48)
                minimumWidth = dp(48)
                setPadding(dp(16), 0, dp(16), 0)
                isEnabled = item.enabled
                alpha = if (item.enabled) 1f else 0.38f
                setOnClickListener { onAction(item.actionId) }
                val itemBackground = resolveSelectableBackground()
                if (itemBackground != null) background = itemBackground
            }
            content.addView(
                button,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }

        popup = PopupWindow(anchor.context).apply {
            width = ViewGroup.LayoutParams.WRAP_CONTENT
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            // A focusable popup becomes a second IME client window in the same process. On
            // Android 16 that can hit an InputMethodManager focus-race NPE and kill the app
            // when the selection toolbar opens; touches still reach the buttons unfocused.
            isFocusable = false
            isTouchable = true
            isOutsideTouchable = true
            isClippingEnabled = false
            animationStyle = 0
            elevation = 4f * density
            windowLayoutType = WindowManager.LayoutParams.TYPE_APPLICATION_SUB_PANEL
            setBackgroundDrawable(null)
            contentView = content
        }
        anchor.addOnLayoutChangeListener(layoutListener)
    }

    private fun dp(value: Int): Int = Math.round(value * density)

    @SuppressLint("ResourceType")
    private fun resolveSelectableBackground() = run {
        val value = TypedValue()
        if (!anchor.context.theme.resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless,
                value,
                true,
            )
        ) {
            null
        } else if (value.resourceId != 0) {
            anchor.context.getDrawable(value.resourceId)
        } else {
            null
        }
    }

    private fun measure() {
        content.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        measuredWidth = content.measuredWidth.coerceAtLeast(dp(48))
        measuredHeight = content.measuredHeight.coerceAtLeast(dp(48))
    }

    private fun placement(): SelectionToolbarPlacement {
        selectionRect(rect)
        anchor.getLocationInWindow(location)
        return placeSelectionToolbar(
            anchorLeft = location[0],
            anchorTop = location[1],
            anchorWidth = anchor.width,
            anchorHeight = anchor.height,
            selectionLeft = rect.left,
            selectionTop = rect.top,
            selectionRight = rect.right,
            selectionBottom = rect.bottom,
            toolbarWidth = measuredWidth,
            toolbarHeight = measuredHeight,
            gapPx = dp(8),
        )
    }

    fun show() {
        if (!anchor.isAttachedToWindow) return
        if (measuredWidth == 0 || measuredHeight == 0) measure()
        val point = placement()
        if (popup.isShowing) {
            popup.update(point.x, point.y, measuredWidth, measuredHeight)
        } else {
            popup.showAtLocation(anchor, Gravity.NO_GRAVITY, point.x, point.y)
        }
    }

    fun updatePosition() {
        if (!popup.isShowing) return
        if (measuredWidth == 0 || measuredHeight == 0) measure()
        val point = placement()
        popup.update(point.x, point.y, measuredWidth, measuredHeight)
    }

    fun hide() {
        if (popup.isShowing) popup.dismiss()
    }

    fun dismiss() {
        hide()
        anchor.removeOnLayoutChangeListener(layoutListener)
        popup.contentView = null
    }
}
