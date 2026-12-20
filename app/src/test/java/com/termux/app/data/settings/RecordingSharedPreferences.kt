package com.termux.app.data.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import org.robolectric.RuntimeEnvironment

/** In-memory [SharedPreferences] that records whether writes used commit() or apply(). */
internal class RecordingSharedPreferences(
    initial: Map<String, Any?> = emptyMap(),
) : SharedPreferences {

    val values: MutableMap<String, Any?> = initial.toMutableMap()
    var commits = 0
    var applies = 0

    override fun getAll(): Map<String, *> = values.toMap()

    override fun getString(key: String, defValue: String?): String? =
        values[key] as? String ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
        values[key] as? Set<String> ?: defValues

    override fun getInt(key: String, defValue: Int): Int =
        values[key] as? Int ?: defValue

    override fun getLong(key: String, defValue: Long): Long =
        values[key] as? Long ?: defValue

    override fun getFloat(key: String, defValue: Float): Float =
        values[key] as? Float ?: defValue

    override fun getBoolean(key: String, defValue: Boolean): Boolean =
        values[key] as? Boolean ?: defValue

    override fun contains(key: String): Boolean = values.containsKey(key)

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val updates = linkedMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        private var clear = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor = set(key, value)
        override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor = set(key, values)
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = set(key, value)
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = set(key, value)
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = set(key, value)
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = set(key, value)
        override fun remove(key: String): SharedPreferences.Editor {
            updates.remove(key)
            removals += key
            return this
        }
        override fun clear(): SharedPreferences.Editor {
            clear = true
            updates.clear()
            removals.clear()
            return this
        }
        override fun commit(): Boolean {
            commits++
            applyChanges()
            return true
        }
        override fun apply() {
            applies++
            applyChanges()
        }
        private fun set(key: String, value: Any?): SharedPreferences.Editor {
            removals -= key
            updates[key] = value
            return this
        }
        private fun applyChanges() {
            if (clear) values.clear()
            for (key in removals) values.remove(key)
            for ((key, value) in updates) {
                if (value == null) values.remove(key) else values[key] = value
            }
        }
    }
}

/**
 * A Context whose package contexts expose separate private and MODE_MULTI_PROCESS stores, so tests
 * can verify the multi-process preference flags without a second Android process.
 */
internal class RecordingPackageContext(
    private val stores: Map<String, Pair<RecordingSharedPreferences, RecordingSharedPreferences>>,
) : ContextWrapper(RuntimeEnvironment.getApplication()) {

    override fun getApplicationContext(): Context = this

    override fun createPackageContext(packageName: String, flags: Int): Context {
        val store = stores[packageName]
            ?: throw android.content.pm.PackageManager.NameNotFoundException(packageName)
        return PackageContext(packageName, store.first, store.second)
    }

    private inner class PackageContext(
        private val packageName: String,
        private val privateStore: RecordingSharedPreferences,
        private val multiProcessStore: RecordingSharedPreferences,
    ) : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun getApplicationContext(): Context = this

        override fun getPackageName(): String = packageName

        @Suppress("DEPRECATION")
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
            if ((mode and Context.MODE_MULTI_PROCESS) != 0) multiProcessStore else privateStore
    }
}
