package com.termux.app.domain.appearance

import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FontWeightTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `weight sanitizes to the nearest hundred in range`() {
        assertEquals(300, sanitizeFontWeight(10))
        assertEquals(400, sanitizeFontWeight(449))
        assertEquals(500, sanitizeFontWeight(450))
        assertEquals(700, sanitizeFontWeight(999))
    }

    @Test
    fun `store roundtrips the weight`() {
        val preferences = WeightPreferences()
        val store = AppearanceStore(
            colorsFile = File(temp.root, "colors.properties"),
            fontFile = File(temp.root, "font.ttf"),
            preferences = preferences,
        )
        val appearance = store.read().copy(fontWeight = 600)
        store.write(appearance)
        assertEquals(600, store.read().fontWeight)
    }
}

private class WeightPreferences : AppearancePreferences {
    private var weight = 400

    override fun getFontSize(): Int = 14
    override fun setFontSize(size: Int) = Unit
    override fun getCursorStyleOverride(): Int? = null
    override fun getDefaultCursorStyle(): Int? = null
    override fun setCursorStyle(style: Int?) = Unit
    override fun getCursorBlinkRateOverride(): Int? = null
    override fun setCursorBlinkRate(rate: Int?) = Unit
    override fun getLigatures(): Boolean = true
    override fun setLigatures(enabled: Boolean) = Unit
    override fun getFontWeight(): Int = weight
    override fun setFontWeight(weight: Int) {
        this.weight = weight
    }
}
