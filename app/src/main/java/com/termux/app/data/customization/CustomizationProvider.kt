package com.termux.app.data.customization

/**
 * Process-wide handle to the customization repository.
 *
 * The Compose theme lives in `ui/theme` and layering forbids importing `TermuxApplication`, so the
 * application publishes its repository here instead. The value is set once in
 * `TermuxApplication.onCreate` and never cleared; previews and plain JVM tests see `null` and use
 * model defaults.
 */
object CustomizationProvider {
    @Volatile
    var repository: CustomizationRepository? = null
}
