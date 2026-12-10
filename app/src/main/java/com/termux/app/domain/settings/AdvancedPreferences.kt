package com.termux.app.domain.settings

/**
 * The log levels the Advanced screen offers. The numbers match `com.termux.shared.logger.Logger`;
 * a unit test keeps them in sync.
 */
object LogLevels {
    const val OFF = 0
    const val NORMAL = 1
    const val DEBUG = 2
    const val VERBOSE = 3

    const val DEFAULT = NORMAL

    val VALUES: List<Int> = listOf(OFF, NORMAL, DEBUG, VERBOSE)
}

/**
 * Advanced values owned by the Compose advanced screen. The keys behind them are unchanged from the
 * retired XML Debugging screen.
 */
interface AdvancedPreferences {
    fun getLogLevel(): Int
    fun setLogLevel(value: Int)
    fun isTerminalViewKeyLoggingEnabled(): Boolean
    fun setTerminalViewKeyLoggingEnabled(value: Boolean)
    fun arePluginErrorNotificationsEnabled(): Boolean
    fun setPluginErrorNotificationsEnabled(value: Boolean)
    fun areCrashReportNotificationsEnabled(): Boolean
    fun setCrashReportNotificationsEnabled(value: Boolean)
}
