package com.termux.app.activities

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.preference.Preference
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.domain.customization.nightModeName
import com.termux.app.models.UserAction
import com.termux.app.ui.settings.ThemedPreferenceFragment
import com.termux.app.ui.theme.ShellColors
import com.termux.app.ui.theme.shellColors
import com.termux.shared.activities.ReportActivity
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.android.AndroidUtils
import com.termux.shared.android.PackageUtils
import com.termux.shared.file.FileUtils
import com.termux.shared.interact.ShareUtils
import com.termux.shared.models.ReportInfo
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxUtils
import com.termux.shared.termux.settings.preferences.TermuxAPIAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxTaskerAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxWidgetAppSharedPreferences
import com.termux.shared.theme.NightMode

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The customization store owns brightness; the property is only the initial seed.
        val mode = (application as? com.termux.app.TermuxApplication)?.customizationRepository
            ?.state?.value?.chrome?.mode
        AppCompatActivityUtils.setNightMode(
            this,
            mode?.nightModeName()
                ?: NightMode.TRUE.getName(),
            true,
        )

        setContentView(R.layout.activity_settings)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings, RootPreferencesFragment())
                .commit()
        }

        AppCompatActivityUtils.setToolbar(this, com.termux.shared.R.id.toolbar)
        AppCompatActivityUtils.setShowBackButtonInActionBar(this, true)
        applyShellBackground()
    }

    override fun onResume() {
        super.onResume()
        // A scheme change made in Appearance must not wait for the next process start.
        applyShellBackground()
    }

    /**
     * Paints the XML preference host with the same chrome colours as the Compose screens.
     *
     * The preference rows are transparent, so the decor background shows through them. The row
     * contents and the toolbar are re-tinted separately (see [ThemedPreferenceFragment]).
     */
    private fun applyShellBackground() {
        val colors = shellColors(this)
        window.decorView.setBackgroundColor(colors.background)
        findViewById<View>(R.id.settings)?.setBackgroundColor(colors.background)
        findViewById<Toolbar>(com.termux.shared.R.id.toolbar)?.apply {
            setBackgroundColor(colors.background)
            setTitleTextColor(colors.onBackground)
            navigationIcon?.setTint(colors.onBackground)
            overflowIcon?.setTint(colors.onBackground)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    class RootPreferencesFragment : ThemedPreferenceFragment() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            val context = this.context ?: return

            setPreferencesFromResource(R.xml.root_preferences, rootKey)

            // Preference state is UI state: mutate it on the main thread, where the fragment and the
            // PreferenceManager live.
            configureTermuxAPIPreference(context)
            configureTermuxFloatPreference(context)
            configureTermuxTaskerPreference(context)
            configureTermuxWidgetPreference(context)
            configureAboutPreference(context)
            configureDonatePreference(context)
        }

        private fun configureTermuxAPIPreference(context: Context) {
            val termuxAPIPreference = findPreference<Preference>("termux_api")
            if (termuxAPIPreference != null) {
                val preferences = TermuxAPIAppSharedPreferences.build(context, false)
                // If failed to get app preferences, then likely app is not installed, so do not show its preference
                termuxAPIPreference.isVisible = preferences != null
            }
        }

        private fun configureTermuxFloatPreference(context: Context) {
            val termuxFloatPreference = findPreference<Preference>("termux_float")
            if (termuxFloatPreference != null) {
                // The float is now in-app (no com.termux.window dependency): always show its entry, and make
                // it toggle the floating terminal rather than open a (now-empty) preferences screen.
                termuxFloatPreference.isVisible = true
                termuxFloatPreference.setOnPreferenceClickListener {
                    val appContext = context.applicationContext
                    val toggleIntent = Intent(appContext, TermuxService::class.java)
                        .setAction(TermuxService.ACTION_TOGGLE_FLOAT)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        appContext.startForegroundService(toggleIntent)
                    } else {
                        appContext.startService(toggleIntent)
                    }
                    true
                }
            }
        }

        private fun configureTermuxTaskerPreference(context: Context) {
            val termuxTaskerPreference = findPreference<Preference>("termux_tasker")
            if (termuxTaskerPreference != null) {
                val preferences = TermuxTaskerAppSharedPreferences.build(context, false)
                // If failed to get app preferences, then likely app is not installed, so do not show its preference
                termuxTaskerPreference.isVisible = preferences != null
            }
        }

        private fun configureTermuxWidgetPreference(context: Context) {
            val termuxWidgetPreference = findPreference<Preference>("termux_widget")
            if (termuxWidgetPreference != null) {
                val preferences = TermuxWidgetAppSharedPreferences.build(context, false)
                // If failed to get app preferences, then likely app is not installed, so do not show its preference
                termuxWidgetPreference.isVisible = preferences != null
            }
        }

        private fun configureAboutPreference(context: Context) {
            val aboutPreference = findPreference<Preference>("about")
            if (aboutPreference != null) {
                aboutPreference.setOnPreferenceClickListener {
                    Thread {
                        val title = "About"

                        val aboutString = StringBuilder()
                        aboutString.append(
                            TermuxUtils.getAppInfoMarkdownString(
                                context,
                                TermuxUtils.AppInfoMode.TERMUX_AND_PLUGIN_PACKAGES,
                            ),
                        )
                        aboutString.append("\n\n").append(AndroidUtils.getDeviceInfoMarkdownString(context, true))
                        aboutString.append("\n\n").append(TermuxUtils.getImportantLinksMarkdownString(context))

                        val userActionName = UserAction.ABOUT.getName()

                        val reportInfo = ReportInfo(
                            userActionName,
                            TermuxConstants.TERMUX_APP.TERMUX_SETTINGS_ACTIVITY_NAME, title,
                        )
                        reportInfo.setReportString(aboutString.toString())
                        reportInfo.setReportSaveFileLabelAndPath(
                            userActionName,
                            Environment.getExternalStorageDirectory().toString() + "/" +
                                FileUtils.sanitizeFileName(
                                    TermuxConstants.TERMUX_APP_NAME + "-" + userActionName + ".log", true, true,
                                ),
                        )

                        ReportActivity.startReportActivity(context, reportInfo)
                    }.start()

                    true
                }
            }
        }

        private fun configureDonatePreference(context: Context) {
            val donatePreference = findPreference<Preference>("donate")
            if (donatePreference != null) {
                val signingCertificateSHA256Digest = PackageUtils.getSigningCertificateSHA256DigestForPackage(context)
                if (signingCertificateSHA256Digest != null) {
                    // If APK is a Google Playstore release, then do not show the donation link
                    // since Termux isn't exempted from the playstore policy donation links restriction
                    // Check Fund solicitations: https://pay.google.com/intl/en_in/about/policy/
                    val apkRelease = TermuxUtils.getAPKRelease(signingCertificateSHA256Digest)
                    if (apkRelease == null || apkRelease == TermuxConstants.APK_RELEASE_GOOGLE_PLAYSTORE_SIGNING_CERTIFICATE_SHA256_DIGEST) {
                        donatePreference.isVisible = false
                        return
                    } else {
                        donatePreference.isVisible = true
                    }
                }

                donatePreference.setOnPreferenceClickListener {
                    ShareUtils.openUrl(context, TermuxConstants.TERMUX_DONATE_URL)
                    true
                }
            }
        }
    }

}
