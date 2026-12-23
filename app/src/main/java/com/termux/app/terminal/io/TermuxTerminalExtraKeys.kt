package com.termux.app.terminal.io

import android.annotation.SuppressLint
import android.content.Intent
import android.view.View
import com.termux.app.TermuxActivity
import com.termux.app.activities.SettingsActivity
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.data.keys.extraKeysDisplayStyleFor
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.keys.ResolvedExtraKeysPage
import com.termux.app.domain.keys.resolveTerminalExtraKeysLayouts
import com.termux.app.terminal.TermuxTerminalSessionActivityClient
import com.termux.app.terminal.TermuxTerminalViewClient
import com.termux.shared.logger.Logger
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants
import com.termux.shared.termux.settings.properties.TermuxSharedProperties
import com.termux.shared.termux.terminal.io.TerminalExtraKeys
import com.termux.view.TerminalView
import org.json.JSONException

class TermuxTerminalExtraKeys(
    activity: TermuxActivity,
    terminalView: TerminalView,
    termuxTerminalViewClient: TermuxTerminalViewClient?,
    termuxTerminalSessionActivityClient: TermuxTerminalSessionActivityClient?,
) : TerminalExtraKeys(terminalView) {

    private var mExtraKeysInfo: ExtraKeysInfo? = null
    private var mExtraKeysInfoPage2: ExtraKeysInfo? = null

    @JvmField
    val mActivity: TermuxActivity = activity

    @JvmField
    val mTermuxTerminalViewClient: TermuxTerminalViewClient? = termuxTerminalViewClient

    @JvmField
    val mTermuxTerminalSessionActivityClient: TermuxTerminalSessionActivityClient? = termuxTerminalSessionActivityClient

    init {
        setExtraKeys()
    }

    /** Rebuilds the key matrix from the properties file and the Settings preset. */
    fun reloadExtraKeys() {
        setExtraKeys()
    }


    /**
     * Set the terminal extra keys and style.
     */
    private fun setExtraKeys() {
        mExtraKeysInfo = null
        mExtraKeysInfoPage2 = null

        // The mMap stores the extra key and style string values while loading properties
        // Check {@link #getExtraKeysInternalPropertyValueFromValue(String)} and
        // {@link #getExtraKeysStyleInternalPropertyValueFromValue(String)}
        val properties = mActivity.getProperties()
        val preferences = mActivity.getPreferences()
        val customization = CustomizationProvider.componentRepository?.state?.value?.extraKeys
            ?: ExtraKeysCustomization()

        // An explicit property in the properties file beats the selected preset; a saved app
        // layout beats both. The internal value only counts once the property is present.
        val propertyPage1 = if (properties.getPropertyValue(TermuxPropertyConstants.KEY_EXTRA_KEYS, null, true) != null) {
            properties.getInternalPropertyValue(TermuxPropertyConstants.KEY_EXTRA_KEYS, true) as String?
        } else {
            null
        }
        val propertyPage2 = if (properties.getPropertyValue(TermuxPropertyConstants.KEY_EXTRA_KEYS_PAGE2, null, true) != null) {
            properties.getInternalPropertyValue(TermuxPropertyConstants.KEY_EXTRA_KEYS_PAGE2, true) as String?
        } else {
            null
        }

        // The default preset is the built-in default, so only non-default presets contribute.
        val extraKeysLayout = resolveTerminalExtraKeysLayouts(
            customization = customization,
            propertyPage1 = propertyPage1,
            propertyPage2 = propertyPage2,
            presetPage1Id = preferences.getExtraKeysPreset(),
            presetPage2Id = preferences.getExtraKeysPage2Preset(),
        )

        var propertyExtraKeysStyle = properties.getInternalPropertyValue(
            TermuxPropertyConstants.KEY_EXTRA_KEYS_STYLE,
            true,
        ) as String? ?: TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE

        val extraKeyDisplayMap = ExtraKeysInfo.getCharDisplayMapForStyle(propertyExtraKeysStyle)
        if (ExtraKeysConstants.EXTRA_KEY_DISPLAY_MAPS.DEFAULT_CHAR_DISPLAY == extraKeyDisplayMap &&
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE != propertyExtraKeysStyle
        ) {
            Logger.logError(TermuxSharedProperties.LOG_TAG, "The style \"" + propertyExtraKeysStyle + "\" for the key \"" + TermuxPropertyConstants.KEY_EXTRA_KEYS_STYLE + "\" is invalid. Using default style instead.")
            propertyExtraKeysStyle = TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE
        }
        val extraKeysStyle = extraKeysDisplayStyleFor(customization, propertyExtraKeysStyle)

        // Each page falls back to its own default independently: one bad page must not reset the
        // other page that parsed correctly.
        mExtraKeysInfo = loadExtraKeysPage(extraKeysLayout.page1, extraKeysStyle, pageTwo = false)
        mExtraKeysInfoPage2 = loadExtraKeysPage(extraKeysLayout.page2, extraKeysStyle, pageTwo = true)
    }

    private fun loadExtraKeysPage(
        page: ResolvedExtraKeysPage,
        style: String?,
        pageTwo: Boolean,
    ): ExtraKeysInfo? {
        return try {
            ExtraKeysInfo(page.json, style, ExtraKeysConstants.CONTROL_CHARS_ALIASES)
        } catch (e: JSONException) {
            val pageNumber = if (pageTwo) 2 else 1
            Logger.showToast(
                mActivity,
                "Could not load extra keys page $pageNumber; using the default layout: " + e.toString(),
                true,
            )
            Logger.logStackTraceWithMessage(
                LOG_TAG,
                "Could not load extra keys page $pageNumber; using the default layout: ",
                e,
            )
            val defaultJson = if (pageTwo) {
                TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2
            } else {
                TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS
            }
            try {
                ExtraKeysInfo(
                    defaultJson,
                    TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
                    ExtraKeysConstants.CONTROL_CHARS_ALIASES,
                )
            } catch (e2: JSONException) {
                Logger.showToast(mActivity, "Can't create default extra keys", true)
                Logger.logStackTraceWithMessage(LOG_TAG, "Could not create default extra keys: ", e2)
                null
            }
        }
    }

    fun getExtraKeysInfo(): ExtraKeysInfo? {
        return mExtraKeysInfo
    }

    fun getExtraKeysInfoPage2(): ExtraKeysInfo? {
        return mExtraKeysInfoPage2
    }

    @SuppressLint("RtlHardcoded")
    override fun onTerminalExtraKeyButtonClick(
        view: View,
        key: String,
        ctrlDown: Boolean,
        altDown: Boolean,
        shiftDown: Boolean,
        fnDown: Boolean,
    ) {
        if ("KEYBOARD" == key) {
            mTermuxTerminalViewClient?.onToggleSoftKeyboardRequest()
        } else if ("DRAWER" == key) {
            // The navigation drawer was removed in favour of the always-visible top sessions bar.
            // The legacy key is kept as a no-op so existing user extra-keys configs keep parsing.
        } else if ("PASTE" == key) {
            mTermuxTerminalSessionActivityClient?.onPasteTextFromClipboard(null)
        } else if ("SCROLL" == key) {
            val terminalView = mTermuxTerminalViewClient!!.getActivity().getTerminalView()
            terminalView.mEmulator?.toggleAutoScrollDisabled()
        } else if ("SETTINGS" == key) {
            // The quick-actions page was replaced by this second key grid, so its Settings shortcut
            // is now an ordinary placeable key.
            mActivity.startActivity(Intent(mActivity, SettingsActivity::class.java))
        } else {
            super.onTerminalExtraKeyButtonClick(view, key, ctrlDown, altDown, shiftDown, fnDown)
        }
    }

    companion object {
        private const val LOG_TAG = "TermuxTerminalExtraKeys"
    }
}
