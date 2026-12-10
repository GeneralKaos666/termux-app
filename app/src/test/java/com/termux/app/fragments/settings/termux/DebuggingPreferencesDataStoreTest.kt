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

/**
 * The Advanced screen still renders from XML, so its data store is still live. The Keyboard store
 * went away with the XML keyboard screen, and its coverage moved to `KeyboardStateTest`.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class DebuggingPreferencesDataStoreTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun reset() {
        val field = DebuggingPreferencesDataStore::class.java.getDeclaredField("mInstance")
        field.isAccessible = true
        field.set(null, null)
    }

    @Test
    fun `store holds the application context`() {
        val wrapper = ContextWrapper(context)
        val store = DebuggingPreferencesDataStore.getInstance(wrapper)
        val field = DebuggingPreferencesDataStore::class.java.getDeclaredField("mContext")
        field.isAccessible = true
        assertSame(wrapper.applicationContext, field.get(store))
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
