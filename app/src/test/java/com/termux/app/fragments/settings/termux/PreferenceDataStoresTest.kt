package com.termux.app.fragments.settings.termux

import android.content.ContextWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PreferenceDataStoresTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun reset() {
        clearInstance(KeyboardPreferencesDataStore::class.java)
        clearInstance(DebuggingPreferencesDataStore::class.java)
    }

    private fun clearInstance(type: Class<*>) {
        val field = type.getDeclaredField("mInstance")
        field.isAccessible = true
        field.set(null, null)
    }

    @Test
    fun `stores hold the application context`() {
        val wrapper = ContextWrapper(context)
        val store = KeyboardPreferencesDataStore.getInstance(wrapper)
        val field = KeyboardPreferencesDataStore::class.java.getDeclaredField("mContext")
        field.isAccessible = true
        assertSame(wrapper.applicationContext, field.get(store))
    }

    @Test
    fun `keyboard store round-trips its leaves`() {
        val store = KeyboardPreferencesDataStore.getInstance(context)
        store.putBoolean("soft_keyboard_enabled", false)
        assertEquals(false, store.getBoolean("soft_keyboard_enabled", true))
        store.putBoolean("soft_keyboard_enabled_only_if_no_hardware", true)
        assertEquals(true, store.getBoolean("soft_keyboard_enabled_only_if_no_hardware", false))
        store.putString("extra_keys_preset", "vim")
        assertEquals("vim", store.getString("extra_keys_preset", "default"))
        store.putString("extra_keys_page2_preset", "function")
        assertEquals("function", store.getString("extra_keys_page2_preset", "default"))
    }

    @Test
    fun `debugging store round-trips the advanced leaves`() {
        val store = DebuggingPreferencesDataStore.getInstance(context)
        store.putBoolean("terminal_view_key_logging_enabled", true)
        assertEquals(true, store.getBoolean("terminal_view_key_logging_enabled", false))
        store.putBoolean("plugin_error_notifications_enabled", false)
        assertEquals(false, store.getBoolean("plugin_error_notifications_enabled", true))
        store.putBoolean("crash_report_notifications_enabled", false)
        assertEquals(false, store.getBoolean("crash_report_notifications_enabled", true))
        store.putString("log_level", "2")
        assertEquals("2", store.getString("log_level", "1"))
    }
}
