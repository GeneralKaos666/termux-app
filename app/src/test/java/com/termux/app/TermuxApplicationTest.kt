package com.termux.app

import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** The AndroidView-removal focus crash workaround must be installed before the activity starts. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxApplicationTest {

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `compose unfocusable-view bypass is disabled`() {
        RuntimeEnvironment.getApplication()
        assertFalse(ComposeUiFlags.isBypassUnfocusableComposeViewEnabled)
    }
}
