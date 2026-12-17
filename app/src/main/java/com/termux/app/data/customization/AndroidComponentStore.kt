package com.termux.app.data.customization

import androidx.core.content.edit
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.sanitized

/** Shared-preferences storage for component customization, isolated in `termux_components`. */
class AndroidComponentStore(context: android.content.Context) : ComponentStore {

    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_FILE,
        android.content.Context.MODE_PRIVATE,
    )

    override fun load(): ComponentCustomization {
        val version = runCatching { preferences.getInt(KEY_VERSION, 0) }.getOrDefault(0)
        if (version != ComponentCodec.VERSION) return ComponentCustomization()
        val sessionBar = runCatching {
            ComponentCodec.decodeSessionBar(readString(KEY_SESSION_BAR))
        }.getOrDefault(SessionBarCustomization())
        val extraKeys = runCatching {
            ComponentCodec.decodeExtraKeys(readString(KEY_EXTRA_KEYS))
        }.getOrDefault(ExtraKeysCustomization())
        return ComponentCustomization(sessionBar = sessionBar, extraKeys = extraKeys).sanitized()
    }

    override fun save(customization: ComponentCustomization): Boolean {
        val clean = customization.sanitized()
        preferences.edit(commit = true) {
            putInt(KEY_VERSION, ComponentCodec.VERSION)
            putString(KEY_SESSION_BAR, ComponentCodec.encodeSessionBar(clean.sessionBar))
            putString(KEY_EXTRA_KEYS, ComponentCodec.encodeExtraKeys(clean.extraKeys))
        }
        return true
    }

    private fun readString(key: String): String? =
        runCatching { preferences.getString(key, null) }.getOrNull()

    private companion object {
        const val PREFERENCES_FILE = "termux_components"
        const val KEY_VERSION = "components_version"
        const val KEY_SESSION_BAR = "session_bar"
        const val KEY_EXTRA_KEYS = "extra_keys"
    }
}
