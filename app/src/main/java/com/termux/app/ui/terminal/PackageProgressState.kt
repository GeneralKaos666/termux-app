package com.termux.app.ui.terminal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.pkg.PackageProgress

/**
 * The package run the strip shows.
 *
 * The activity installs a [provider] that reads the visible session's run from the service, and
 * [refresh] re-reads it. The strip's own ticker calls [refresh], so the parser's idle timeout can
 * hide a finished run even though no new output arrives to push it.
 */
class PackageProgressState {

    var active: PackageProgress? by mutableStateOf(null)
        private set

    private var provider: (() -> PackageProgress?)? = null

    /** Points the state at the visible session's run and publishes it at once. */
    fun provider(source: () -> PackageProgress?) {
        provider = source
        refresh()
    }

    /** Re-reads the provider; a hidden or finished run clears [active]. */
    fun refresh() {
        active = provider?.invoke()
    }
}
