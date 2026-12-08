package com.termux.app.domain.appearance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackgroundImagesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a missing path is not a usable background`() {
        assertFalse(isUsableBackgroundImage(null))
        assertFalse(isUsableBackgroundImage(temp.root.resolve("missing.jpg").absolutePath))
    }

    @Test
    fun `an existing file is a usable background`() {
        val file = temp.newFile("terminal_background.jpg")

        assertTrue(isUsableBackgroundImage(file.absolutePath))
    }
}
