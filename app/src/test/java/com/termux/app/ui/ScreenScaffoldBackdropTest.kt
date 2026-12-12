package com.termux.app.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** Secondary screens sit on the lifted container role, not the near-black background. */
class ScreenScaffoldBackdropTest {

    @Test
    fun `the scaffold page uses the lifted container role`() {
        val scheme = darkColorScheme(
            background = Color(0xFF0A0A0A),
            surfaceContainerHigh = Color(0xFF23242F),
        )

        assertEquals(Color(0xFF23242F), secondaryScreenBackdrop(scheme))
    }
}
