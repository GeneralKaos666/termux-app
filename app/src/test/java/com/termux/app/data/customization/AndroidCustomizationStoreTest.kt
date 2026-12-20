package com.termux.app.data.customization

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.termux.app.data.appearance.AppearancePreferenceKeys
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutLimits
import com.termux.app.domain.customization.KeycapStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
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
    fun `a divided keycap style roundtrips and unknown names fall back`() {
        store.saveLayout(LayoutSettings(keycapStyle = KeycapStyle.DIVIDED))
        assertEquals(KeycapStyle.DIVIDED, store.load(AppearanceMode.DARK).layout.keycapStyle)

        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit().putString("layout_keycap_style", "zigzag").commit()
        assertEquals(KeycapStyle.FLAT, store.load(AppearanceMode.DARK).layout.keycapStyle)
    }

    @Test
    fun `corner style, radius, outline and transparency roundtrip`() {
        val layout = LayoutSettings(
            cornerStyle = CornerStyle.CUT,
            cornerRadiusDp = 8,
            outlineColor = 0xFF112233.toInt(),
            cornerTransparencyPercent = 45,
        )
        store.saveLayout(layout)
        val loaded = store.load(AppearanceMode.DARK)
        assertEquals(CornerStyle.CUT, loaded.layout.cornerStyle)
        assertEquals(8, loaded.layout.cornerRadiusDp)
        assertEquals(0xFF112233.toInt(), loaded.layout.outlineColor)
        assertEquals(45, loaded.layout.cornerTransparencyPercent)
    }

    @Test
    fun `invalid corner settings load defaults and clamp`() {
        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("layout_corner_style", "not-a-style")
            .putInt("layout_corner_radius_dp", 999)
            .putInt("layout_corner_transparency", 999)
            .commit()
        val loaded = store.load(AppearanceMode.DARK)
        assertEquals(CornerStyle.ROUNDED, loaded.layout.cornerStyle)
        assertEquals(LayoutLimits.MAX_CORNER_RADIUS_DP, loaded.layout.cornerRadiusDp)
        assertEquals(LayoutLimits.MAX_CORNER_TRANSPARENCY_PERCENT, loaded.layout.cornerTransparencyPercent)
    }

    @Test
    fun `clearing the outline colour removes the key`() {
        store.saveLayout(LayoutSettings(outlineColor = 0xFF00FF00.toInt()))
        store.saveLayout(LayoutSettings(outlineColor = null))
        val preferences = context.getSharedPreferences(
            AppearancePreferenceKeys.PREFERENCES_FILE,
            Context.MODE_PRIVATE,
        )
        assertFalse(preferences.contains("layout_outline_color"))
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

    @Test
    fun `status indicator settings roundtrip and absent key defaults`() {
        assertEquals(StatusIndicatorSettings(), store.load(AppearanceMode.DARK).statusIndicator)

        val statusIndicator = StatusIndicatorSettings(
            enabled = false,
            template = "{title}",
            anchor = com.termux.app.domain.customization.statusindicator.StatusIndicatorAnchor.BOTTOM_START,
            offsetXdp = 8,
            offsetYdp = -8,
            backgroundArgb = 0xFF102030.toInt(),
            durationMs = 4000,
        )
        store.saveStatusIndicator(statusIndicator)
        assertEquals(statusIndicator, store.load(AppearanceMode.DARK).statusIndicator)
    }

    @Test
    fun `corrupt status indicator preference uses defaults`() {
        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("status_indicator", "{bad")
            .commit()
        assertEquals(StatusIndicatorSettings(), store.load(AppearanceMode.DARK).statusIndicator)
    }

    @Test
    fun `legacy indicator preference loads and migrates on save`() {
        val legacy = StatusIndicatorSettings(template = "{name}", durationMs = 3000)
        val preferences = context.getSharedPreferences(
            AppearancePreferenceKeys.PREFERENCES_FILE,
            Context.MODE_PRIVATE,
        )
        preferences.edit()
            .putString("indicator", StatusIndicatorCodec.encode(legacy))
            .commit()

        assertEquals(legacy, store.load(AppearanceMode.DARK).statusIndicator)

        val migrated = legacy.copy(durationMs = 5000)
        store.saveStatusIndicator(migrated)
        assertFalse(preferences.contains("indicator"))
        assertEquals(migrated, store.load(AppearanceMode.DARK).statusIndicator)
        assertEquals(
            StatusIndicatorCodec.encode(migrated),
            preferences.getString("status_indicator", null),
        )
    }

    @Test
    fun `new status indicator preference wins over legacy indicator key`() {
        val legacy = StatusIndicatorSettings(template = "legacy")
        val current = StatusIndicatorSettings(template = "current")
        context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("indicator", StatusIndicatorCodec.encode(legacy))
            .putString("status_indicator", StatusIndicatorCodec.encode(current))
            .commit()
        assertEquals(current, store.load(AppearanceMode.DARK).statusIndicator)
    }
}
