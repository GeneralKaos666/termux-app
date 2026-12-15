package com.termux.view

import android.graphics.drawable.Drawable

/**
 * Look of the app's replacement for the platform floating selection toolbar.
 *
 * The terminal view does not know the app's corner or colour settings, so the client supplies a
 * ready background drawable and text colour. Returning null from
 * [TerminalViewClient.selectionToolbarStyle] keeps the platform ActionMode toolbar.
 */
class SelectionToolbarStyle(
    val background: Drawable,
    val textColor: Int,
)
