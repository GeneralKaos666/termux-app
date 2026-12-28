package com.termux.app.data.help

import android.content.Context
import android.os.Build
import com.termux.app.data.settings.TermuxAdvancedPreferences
import com.termux.app.data.settings.TermuxKeyboardPreferences
import com.termux.app.domain.help.HelpCompanionState
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpDiagnosticFact
import com.termux.app.domain.help.presentationState
import com.termux.shared.logger.Logger
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import java.io.File

/** Collects the fixed safe local facts shown by the Copy diagnostics Help action. */
class HelpDiagnosticsCollector(
    private val context: Context,
    private val mandocPath: File = HelpDefaults.mandocPath,
    private val aproposPath: File = HelpDefaults.aproposPath,
) {

    fun collect(
        sessionCount: Int?,
        manPageCount: Int?,
        manPageScanFailed: Boolean,
        companionStatuses: List<HelpCompanionStatus>,
        nightMode: String?,
    ): List<HelpDiagnosticFact> {
        val appVersion = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName ?: "unknown"} (${info.longVersionCode})"
        }.getOrDefault(UNAVAILABLE)
        val preferences = runCatching { TermuxAppSharedPreferences.build(context) }.getOrNull()
        val logLevel = preferences?.let { prefs ->
            runCatching {
                Logger.getLogLevelLabel(
                    context,
                    TermuxAdvancedPreferences(context, prefs).getLogLevel(),
                    true,
                )
            }.getOrNull()
        } ?: UNAVAILABLE
        val keyboard = preferences?.let { prefs ->
            runCatching { TermuxKeyboardPreferences(prefs) }.getOrNull()
        }
        val softKeyboard = keyboard?.let {
            runCatching { if (it.isSoftKeyboardEnabled()) "enabled" else "disabled" }.getOrNull()
        } ?: UNAVAILABLE
        val softKeyboardOnlyWithoutHardware = keyboard?.let {
            runCatching {
                if (it.isSoftKeyboardEnabledOnlyIfNoHardware()) "enabled" else "disabled"
            }.getOrNull()
        } ?: UNAVAILABLE
        val statuses = companionStatuses.associateBy { it.companion }
        val companions = HelpCompanions.apps.joinToString("; ") { app ->
            val state = statuses[app.id]?.presentationState()
                ?: HelpCompanionState.NOT_INSTALLED
            val label = when (state) {
                HelpCompanionState.INSTALLED -> "Installed"
                HelpCompanionState.NOT_INSTALLED -> "Not installed"
                HelpCompanionState.BUILT_IN -> "Built in"
                HelpCompanionState.REPLACED -> "Replaced by Appearance"
            }
            "${app.label}: $label"
        }
        val manPages = when {
            manPageScanFailed -> "unavailable (scan failed)"
            manPageCount != null -> manPageCount.toString()
            else -> UNAVAILABLE
        }

        return listOf(
            HelpDiagnosticFact("App version", appVersion),
            HelpDiagnosticFact("Package", context.packageName),
            HelpDiagnosticFact(
                "Android",
                "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            ),
            HelpDiagnosticFact("ABIs", Build.SUPPORTED_ABIS.joinToString(", ")),
            HelpDiagnosticFact(
                "Device",
                "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim(),
            ),
            HelpDiagnosticFact("Prefix", TermuxConstants.TERMUX_PREFIX_DIR_PATH),
            HelpDiagnosticFact("Home", TermuxConstants.TERMUX_HOME_DIR_PATH),
            HelpDiagnosticFact("Sessions", sessionCount?.toString() ?: UNAVAILABLE),
            HelpDiagnosticFact("Log level", logLevel),
            HelpDiagnosticFact(
                "Brightness",
                readableBrightness(nightMode) ?: UNAVAILABLE,
            ),
            HelpDiagnosticFact("Soft keyboard", softKeyboard),
            HelpDiagnosticFact(
                "Soft keyboard only without hardware",
                softKeyboardOnlyWithoutHardware,
            ),
            HelpDiagnosticFact("Companions", companions),
            HelpDiagnosticFact("mandoc", if (mandocPath.isFile) "present" else "not present"),
            HelpDiagnosticFact("apropos", if (aproposPath.isFile) "present" else "not present"),
            HelpDiagnosticFact("Man pages", manPages),
        )
    }

    private fun readableBrightness(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (value.lowercase()) {
            "true" -> "dark"
            "false" -> "light"
            else -> value
        }
    }

    private companion object {
        const val UNAVAILABLE = "unavailable"
    }
}
