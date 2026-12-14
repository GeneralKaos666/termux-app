package com.termux.app.ui.backup

import com.termux.app.domain.backup.BackupPhase

/**
 * The user-visible text of the backup screen, so the view model owns no literals and its tests name
 * the string they expect instead of matching copy.
 *
 * The `null` cases mean "the command printed no JSON to take the values from", and select the plain
 * message instead of the one carrying details.
 */
interface BackupStrings {
    fun transferRunning(): String
    fun created(name: String?, size: String?, packages: Int?): String
    fun restored(name: String?, safety: String?): String
    /** Summary for a restore attached after the fact, where only the safety name survived. */
    fun restoredSafety(safety: String): String = restored(safety, safety)
    fun deleted(name: String?): String
    fun pruned(removed: Int?, kept: Int?): String
    fun verified(name: String?, valid: Boolean?): String
    fun commandFailed(): String
    fun done(): String

    /** Shown when the status or the list could not be read from disk. */
    fun readFailed(): String

    /** A human name for [phase], shown while a run is in flight. */
    fun phase(phase: BackupPhase): String
}
