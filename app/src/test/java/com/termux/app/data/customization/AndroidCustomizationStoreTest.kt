package com.termux.app.data.customization

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.termux.app.data.appearance.AppearancePreferenceKeys
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.HandleShape
import com.termux.app.domain.customization.LayoutLimits
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AndroidCustomizationStoreTest {

    private lateinit var context: Context
    private lateinit var store: AndroidCustomizationStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit().clear().commit()
        store = AndroidCustomizationStore(context)
    }

    @Test
    fun `absent keys use model defaults and the supplied mode`() {
        val loaded = store.load(AppearanceMode.SYSTEM)
        assertEquals(ChromeThemeSource.FOLLOW_TERMINAL, loaded.chrome.source)
        assertEquals(AppearanceMode.SYSTEM, loaded.chrome.mode)
        assertEquals(100, loaded.layout.extraKeysScalePercent)
        assertEquals(listOf(SessionAction.FLOAT, SessionAction.PALETTE), loaded.layout.visibleSessionActions)
    }

    @Test
    fun `chrome and layout roundtrip all fields`() {
        val chrome = ChromeThemeSettings(
            source = ChromeThemeSource.BUNDLED,
            mode = AppearanceMode.LIGHT,
            presetName = "Dracula",
            accent = 0xFF123456.toInt(),
        )
        val layout = LayoutSettings(
            sessionBarPlacement = SessionBarPlacement.BOTTOM,
            sessionBarDensity = SessionBarDensity.COMPACT,
            visibleSessionActions = listOf(SessionAction.PALETTE, SessionAction.FLOAT),
            extraKeysScalePercent = 120,
            extraKeysPages = 1,
        )
        store.saveChrome(chrome)
        store.saveLayout(layout)
        val loaded = store.load(AppearanceMode.DARK)
        assertEquals(chrome, loaded.chrome)
        assertEquals(layout, loaded.layout)
    }

    @Test
    fun `handle shape and transparency roundtrip`() {
        val layout = LayoutSettings(
            handleShape = HandleShape.ROUNDED_SQUARE,
            handleTransparencyPercent = 45,
        )
        store.saveLayout(layout)
        val loaded = store.load(AppearanceMode.DARK)
        assertEquals(HandleShape.ROUNDED_SQUARE, loaded.layout.handleShape)
        assertEquals(45, loaded.layout.handleTransparencyPercent)
    }

    @Test
    fun `invalid handle shape loads the circle and transparency clamps`() {
        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("layout_handle_shape", "not-a-shape")
            .putInt("layout_handle_transparency", 999)
            .commit()
        val loaded = store.load(AppearanceMode.DARK)
        assertEquals(HandleShape.CIRCLE, loaded.layout.handleShape)
        assertEquals(LayoutLimits.MAX_HANDLE_TRANSPARENCY_PERCENT, loaded.layout.handleTransparencyPercent)
    }

    @Test
    fun `invalid enum names load defaults`() {
        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("chrome_source", "not-a-source")
            .putString("layout_session_placement", "sideways")
            .commit()
        val loaded = store.load(AppearanceMode.DARK)
        assertEquals(ChromeThemeSource.FOLLOW_TERMINAL, loaded.chrome.source)
        assertEquals(SessionBarPlacement.TOP, loaded.layout.sessionBarPlacement)
    }

    @Test
    fun `out of range numbers are sanitized on load`() {
        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit()
            .putInt("layout_extra_keys_scale", 999)
            .putInt("layout_extra_keys_pages", 0)
            .putInt("layout_margin_h", 999)
            .commit()
        val loaded = store.load(AppearanceMode.DARK)
        assertEquals(140, loaded.layout.extraKeysScalePercent)
        assertEquals(1, loaded.layout.extraKeysPages)
        assertEquals(64, loaded.layout.marginHorizontalDp)
    }

    @Test
    fun `clearing the accent removes the key`() {
        store.saveChrome(ChromeThemeSettings(accent = 0xFF00FF00.toInt()))
        store.saveChrome(ChromeThemeSettings(accent = null))
        val preferences = context.getSharedPreferences(
            AppearancePreferenceKeys.PREFERENCES_FILE,
            Context.MODE_PRIVATE,
        )
        assertFalse(preferences.contains("chrome_accent"))
    }
}
