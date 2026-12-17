package com.termux.app.data.customization

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.shared.logger.Logger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AndroidComponentStoreTest {

    private lateinit var context: Context
    private lateinit var store: AndroidComponentStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences().edit().clear().commit()
        store = AndroidComponentStore(context)
    }

    @Test
    fun `missing preferences load defaults`() {
        assertEquals(ComponentCustomization(), store.load())
    }

    @Test
    fun `saved customization roundtrips through preferences`() {
        val customization = ComponentCustomization(
            sessionBar = SessionBarCustomization(
                style = SessionBarStyle(bar = PartStyle(fill = 0xFF112233.toInt(), transparencyPercent = 35)),
                controls = listOf(
                    SessionBarControl(
                        id = "custom.run",
                        action = SessionBarAction.RunCommand("echo ok"),
                        slot = SessionBarSlot.TRAILING,
                        label = "Run",
                    ),
                ),
            ),
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(keyNormal = PartStyle(fill = 0xFF445566.toInt(), size = 14f)),
                page1 = ExtraKeysPage(
                    listOf(
                        listOf(
                            ExtraKeySpec(value = "ESC", label = "Esc", popup = ExtraKeySpec(value = "TAB")),
                            ExtraKeySpec(value = "/"),
                        ),
                    ),
                ),
            ),
        )

        assertTrue(store.save(customization))
        assertEquals(ComponentCodec.VERSION, preferences().getInt("components_version", -1))
        assertEquals(customization, store.load())
    }

    @Test
    fun `save returns the commit result`() {
        assertTrue(
            AndroidComponentStore(FakePreferences(commitResult = true))
                .save(ComponentCustomization()),
        )
        assertFalse(
            AndroidComponentStore(FakePreferences(commitResult = false))
                .save(ComponentCustomization()),
        )
    }

    @Test
    fun `wrong version ignores stored keys and returns defaults`() {
        val sessionBar = SessionBarCustomization(
            style = SessionBarStyle(bar = PartStyle(fill = 0xFF112233.toInt())),
        )
        val extraKeys = ExtraKeysCustomization(
            style = ExtraKeysStyle(keyNormal = PartStyle(fill = 0xFF445566.toInt())),
        )
        preferences().edit()
            .putInt("components_version", 99)
            .putString("session_bar", ComponentCodec.encodeSessionBar(sessionBar))
            .putString("extra_keys", ComponentCodec.encodeExtraKeys(extraKeys))
            .commit()

        assertEquals(ComponentCustomization(), store.load())

        preferences().edit().remove("components_version").commit()
        assertEquals(ComponentCustomization(), store.load())
    }

    @Test
    fun `one corrupt component does not break the other`() {
        val extraKeys = ExtraKeysCustomization(
            style = ExtraKeysStyle(keyNormal = PartStyle(fill = 0xFF445566.toInt())),
            page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec(value = "CTRL", label = "Ctrl")))),
        )
        preferences().edit()
            .putInt("components_version", ComponentCodec.VERSION)
            .putString("session_bar", "{bad")
            .putString("extra_keys", ComponentCodec.encodeExtraKeys(extraKeys))
            .commit()

        val loaded = store.load()
        assertEquals(SessionBarCustomization(), loaded.sessionBar)
        assertEquals(extraKeys, loaded.extraKeys)
    }


    @Test
    fun `unsupported version logs the fallback without leaking stored payload`() {
        val previousLevel = Logger.getLogLevel()
        Logger.setLogLevel(null, Logger.LOG_LEVEL_DEBUG)
        try {
            preferences().edit()
                .putInt("components_version", 99)
                .putString("session_bar", "secret-token")
                .commit()
            ShadowLog.clear()

            assertEquals(ComponentCustomization(), store.load())

            val logs = ShadowLog.getLogs()
            assertTrue(logs.any { it.msg?.contains("Unsupported component preferences version 99") == true })
            assertTrue(logs.none { it.msg?.contains("secret-token") == true })
        } finally {
            Logger.setLogLevel(null, previousLevel)
        }
    }
    private fun preferences() = context.getSharedPreferences("termux_components", Context.MODE_PRIVATE)
}

private class FakePreferences(private val commitResult: Boolean) : SharedPreferences {
    private val fakeEditor = object : SharedPreferences.Editor {
        override fun putString(key: String?, value: String?): SharedPreferences.Editor = this
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = this
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = this
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = this
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = this
        override fun remove(key: String?): SharedPreferences.Editor = this
        override fun clear(): SharedPreferences.Editor = this
        override fun commit(): Boolean = commitResult
        override fun apply() = Unit
    }

    override fun getAll(): MutableMap<String, *> = mutableMapOf<String, Any>()
    override fun getString(key: String?, defValue: String?): String? = defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int): Int = defValue
    override fun getLong(key: String?, defValue: Long): Long = defValue
    override fun getFloat(key: String?, defValue: Float): Float = defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = defValue
    override fun contains(key: String?): Boolean = false
    override fun edit(): SharedPreferences.Editor = fakeEditor
    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit
}
