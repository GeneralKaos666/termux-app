package com.termux.app.data.customization

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.shared.logger.Logger

/** Shared-preferences storage for component customization, isolated in `termux_components`. */
class AndroidComponentStore internal constructor(
    private val preferences: SharedPreferences,
) : ComponentStore {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(
            PREFERENCES_FILE,
            Context.MODE_PRIVATE,
        ),
    )

    override fun load(): ComponentCustomization {
        val version = runCatching { preferences.getInt(KEY_VERSION, 0) }
            .onFailure {
                Logger.logDebug(LOG_TAG, "Failed to read component preferences version; using defaults")
            }
            .getOrDefault(0)
        if (version != ComponentCodec.VERSION) {
            Logger.logDebug(
                LOG_TAG,
                "Unsupported component preferences version $version; using defaults",
            )
            return ComponentCustomization()
        }
        val sessionBar = runCatching {
            ComponentCodec.decodeSessionBar(readString(KEY_SESSION_BAR))
        }.onFailure {
            Logger.logDebug(LOG_TAG, "Failed to load session bar component preferences; using defaults")
        }.getOrDefault(SessionBarCustomization())
        val extraKeys = runCatching {
            ComponentCodec.decodeExtraKeys(readString(KEY_EXTRA_KEYS))
        }.onFailure {
            Logger.logDebug(LOG_TAG, "Failed to load extra keys component preferences; using defaults")
        }.getOrDefault(ExtraKeysCustomization())
        // The codec already sanitizes each decoded component; do not sanitize again here.
        return ComponentCustomization(sessionBar = sessionBar, extraKeys = extraKeys)
    }

    // Must return commit()'s boolean result so the repository keeps prior state on a failed write;
    // the KTX edit() extension returns Unit and discards that result.
    @SuppressLint("UseKtx")
    override fun save(customization: ComponentCustomization): Boolean {
        val editor = preferences.edit()
        editor.putInt(KEY_VERSION, ComponentCodec.VERSION)
        editor.putString(KEY_SESSION_BAR, ComponentCodec.encodeSessionBar(customization.sessionBar))
        editor.putString(KEY_EXTRA_KEYS, ComponentCodec.encodeExtraKeys(customization.extraKeys))
        return editor.commit()
    }

    private fun readString(key: String): String? =
        runCatching { preferences.getString(key, null) }
            .onFailure {
                Logger.logDebug(LOG_TAG, "Failed to read component preference \"$key\"; using defaults")
            }
            .getOrNull()

    private companion object {
        const val LOG_TAG = "AndroidComponentStore"
        const val PREFERENCES_FILE = "termux_components"
        const val KEY_VERSION = "components_version"
        const val KEY_SESSION_BAR = "session_bar"
        const val KEY_EXTRA_KEYS = "extra_keys"
    }
}
