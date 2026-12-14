package com.termux.app

import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import com.termux.app.data.appearance.ColorSchemeDirectory
import com.termux.shared.termux.TermuxConstants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode
import java.io.File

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

    @Test
    fun `user colour schemes are loaded into the customization repository`() {
        val application = RuntimeEnvironment.getApplication() as TermuxApplication
        val schemeDirectory = File(
            requireNotNull(TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE.parentFile),
            ColorSchemeDirectory.DIRECTORY_NAME,
        )
        val schemeFile = File(schemeDirectory, "test-scheme.properties")
        schemeDirectory.mkdirs()
        schemeFile.writeText("background=#123456\nforeground=#eeeeee\n")
        try {
            application.customizationRepository.refreshColorSchemes()
            assertTrue(
                application.customizationRepository.colorSchemes.value.any { it.name == "test-scheme" },
            )
        } finally {
            schemeFile.delete()
        }
    }
}
