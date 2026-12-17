package com.termux.app.data.keys

import android.content.Context
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysSourceReaderTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun preferences(): TermuxAppSharedPreferences =
        TermuxAppSharedPreferences.build(context, true)!!

    @Before
    fun resetPresets() {
        preferences().setExtraKeysPreset("default")
        preferences().setExtraKeysPage2Preset("default")
    }

    @Test
    fun `empty preferences and properties report no explicit source`() {
        val snapshot = ExtraKeysSourceReader(
            context,
            propertyLookup = { null },
            textAllCapsLookup = { true },
            extraKeysStyleLookup = { null },
        ).snapshot()

        assertFalse(snapshot.propertyPage1Present)
        assertFalse(snapshot.propertyPage2Present)
        assertFalse(snapshot.presetPage1Selected)
        assertFalse(snapshot.presetPage2Selected)
        assertNull(snapshot.presetPage1Id)
        assertNull(snapshot.presetPage2Id)
        assertTrue(snapshot.textAllCaps)
        assertEquals(TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE, snapshot.extraKeysDisplayStyle)
    }

    @Test
    fun `non-default presets are reported per page`() {
        preferences().setExtraKeysPreset("vim")
        preferences().setExtraKeysPage2Preset("function")

        val snapshot = ExtraKeysSourceReader(context, propertyLookup = { null }).snapshot()

        assertTrue(snapshot.presetPage1Selected)
        assertTrue(snapshot.presetPage2Selected)
        assertEquals("vim", snapshot.presetPage1Id)
        assertEquals("function", snapshot.presetPage2Id)
    }

    @Test
    fun `default presets are not selected`() {
        preferences().setExtraKeysPreset("default")
        preferences().setExtraKeysPage2Preset("default")

        val snapshot = ExtraKeysSourceReader(context, propertyLookup = { null }).snapshot()

        assertFalse(snapshot.presetPage1Selected)
        assertFalse(snapshot.presetPage2Selected)
    }

    @Test
    fun `property lookup presence is reported per page`() {
        val present = mapOf(
            TermuxPropertyConstants.KEY_EXTRA_KEYS to "[['A']]",
            TermuxPropertyConstants.KEY_EXTRA_KEYS_PAGE2 to "[['B']]",
        )
        val snapshot = ExtraKeysSourceReader(context, propertyLookup = { present[it] }).snapshot()

        assertTrue(snapshot.propertyPage1Present)
        assertTrue(snapshot.propertyPage2Present)

        val onlyPage1 = ExtraKeysSourceReader(
            context,
            propertyLookup = { key ->
                if (key == TermuxPropertyConstants.KEY_EXTRA_KEYS) "[['A']]" else null
            },
        ).snapshot()

        assertTrue(onlyPage1.propertyPage1Present)
        assertFalse(onlyPage1.propertyPage2Present)
    }

    @Test
    fun `shell all caps and extra keys display style properties are captured`() {
        val snapshot = ExtraKeysSourceReader(
            context,
            propertyLookup = { null },
            textAllCapsLookup = { false },
            extraKeysStyleLookup = { "arrows-only" },
        ).snapshot()

        assertFalse(snapshot.textAllCaps)
        assertEquals("arrows-only", snapshot.extraKeysDisplayStyle)

        val blankStyle = ExtraKeysSourceReader(
            context,
            propertyLookup = { null },
            textAllCapsLookup = { true },
            extraKeysStyleLookup = { "  " },
        ).snapshot()

        assertTrue(blankStyle.textAllCaps)
        assertEquals(
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
            blankStyle.extraKeysDisplayStyle,
        )
    }
}
