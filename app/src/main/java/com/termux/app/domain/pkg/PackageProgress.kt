package com.termux.app.domain.pkg

/** The step of a package run that the progress strip reports. */
enum class PackagePhase { PREPARE, DOWNLOAD, UNPACK, CONFIGURE, TRIGGERS }

/**
 * One snapshot of an apt/dpkg run. [percent] is null when the current frame carries no percentage,
 * [total] is null until the run's summary line has been seen.
 */
data class PackageProgress(
    val phase: PackagePhase,
    val packageName: String?,
    val percent: Int?,
    val done: Int,
    val total: Int?,
)
