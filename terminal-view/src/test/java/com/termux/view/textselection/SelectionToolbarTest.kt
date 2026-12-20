package com.termux.view.textselection

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.widget.PopupWindow
import com.termux.view.SelectionToolbarStyle
import com.termux.view.TerminalView
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class SelectionToolbarTest {

    @Test
    fun `selection toolbar popup does not take window focus`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val anchor = TerminalView(activity, null)
        activity.setContentView(anchor)
        val toolbar = SelectionToolbar(
            anchor = anchor,
            style = SelectionToolbarStyle(ColorDrawable(Color.DKGRAY), Color.WHITE),
            selectionRect = { it.set(0, 0, 0, 0) },
            items = listOf(SelectionToolbar.Item(1, android.R.string.ok)),
            onAction = {},
        )
        val popup = SelectionToolbar::class.java.getDeclaredField("popup").run {
            isAccessible = true
            get(toolbar) as PopupWindow
        }

        assertFalse(
            "selection toolbar must not steal window focus from the terminal",
            popup.isFocusable,
        )
    }
}
