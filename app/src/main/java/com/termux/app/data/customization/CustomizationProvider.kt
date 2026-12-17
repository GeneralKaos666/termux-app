package com.termux.app.data.customization

/**
 * Process-wide handle to the customization repositories.
 *
 * The Compose theme and Studio live in `ui` and layering forbids importing `TermuxApplication`,
 * so the application publishes its repositories here instead. The values are set once in
 * `TermuxApplication.onCreate` and never cleared; previews and plain JVM tests see `null` and use
 * model defaults.
 */
object CustomizationProvider {
    @Volatile
    var repository: CustomizationRepository? = null

    @Volatile
    var componentRepository: ComponentCustomizationRepository? = null
}
