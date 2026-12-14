package com.termux.app

import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode
import java.io.File

/** The AndroidView-removal focus crash workaround must be installed before the activity starts. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxApplicationTest {

    @get:Rule
    val temp = TemporaryFolder()

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `compose unfocusable-view bypass is disabled`() {
        RuntimeEnvironment.getApplication()
        assertFalse(ComposeUiFlags.isBypassUnfocusableComposeViewEnabled)
    }

    @Test
    fun `user colour schemes are loaded into the customization repository`() {
        val context = RuntimeEnvironment.getApplication()
        val schemeDirectory = temp.newFolder("colors")
        File(schemeDirectory, "test-scheme.properties")
            .writeText("background=#123456\nforeground=#eeeeee\n")

        val repository = createCustomizationRepository(
            context = context,
            rawNightMode = null,
            colorSchemesDirectory = schemeDirectory,
        )

        assertTrue(repository.colorSchemes.value.any { it.name == "test-scheme" })
    }
}
