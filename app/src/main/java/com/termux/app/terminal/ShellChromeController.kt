package com.termux.app.terminal

import com.termux.app.ui.ShellChromeState
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.ExtraKeysStyle
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.termux.extrakeys.SpecialButton
import com.termux.shared.termux.extrakeys.SpecialButtonState

/**
 * Owns the shell chrome wiring: the two extra-keys grids (and the modifier state map they share)
 * and the chrome transparency pushed into [ShellChromeState].
 *
 * The activity inflates and configures the grids and passes its preference values in; the
 * controller only holds the views and the rules that must stay consistent across both pages. It
 * never reads `SharedPreferences` itself.
 */
class ShellChromeController(
    private val chromeState: ShellChromeState?,
    private val interfaceTransparency: () -> Int,
) {

    /** The live key grid per page ([ExtraKeysState.PAGE_KEYS] or [ExtraKeysState.PAGE_KEYS_2]). */
    private val grids = LinkedHashMap<Int, ExtraKeysView>()

    /**
     * The modifier (CTRL/ALT/SHIFT/FN) state map shared by both key grids, so a modifier toggled on
     * one page applies on the other. Created from the first grid to request it and handed to every
     * grid after that; `ExtraKeysView.reload()` only clears the buttons of the instance it runs on,
     * so the two grids can share it.
     */
    private var specialButtons: Map<SpecialButton, SpecialButtonState>? = null

    /** The extra-keys presets last applied to each grid, used to detect Settings changes on resume. */
    private var appliedPreset = ""
    private var appliedPage2Preset = ""

    /** The styling last applied to the grids; a freshly attached grid inherits it. */
    private var appliedAllCaps = false
    private var appliedKeycapVisuals = true
    private var appliedKeycapStyle = ExtraKeysView.KEYCAP_STYLE_FLAT
    private var appliedExtraKeysStyle: ExtraKeysStyle? = null

    /** Applies the configured interface transparency to [chromeState]. */
    fun syncTransparency() {
        val chrome = chromeState ?: return
        chrome.update(interfaceTransparency())
    }

    /** Tracks [view] as the live grid of [page], replacing a previous view of the same page only. */
    fun attach(page: Int, view: ExtraKeysView) {
        if (page != ExtraKeysState.PAGE_KEYS && page != ExtraKeysState.PAGE_KEYS_2) return
        grids[page] = view
        applyStylingTo(view)
    }

    /** Forgets the grid of [page]; the shell host released it. */
    fun detach(page: Int) {
        grids.remove(page)
        // The modifier states capture the view that created them, so a released grid must not keep
        // them alive; the next grid recreates the map.
        if (grids.isEmpty()) specialButtons = null
    }

    /** The live grid of [page], or `null` when the bar does not show that page. */
    fun viewFor(page: Int): ExtraKeysView? = grids[page]

    /** Every live grid, one per page. */
    fun views(): List<ExtraKeysView> = grids.values.toList()

    /**
     * Returns the modifier state map shared by both grids. The first grid to be inflated creates
     * it, so its own states (which read the pressed/unpressed tint from a view of the same theme)
     * are reused by the second grid; passing the same map to both means a modifier toggled on one
     * page applies on the other.
     */
    fun specialButtonsFor(view: ExtraKeysView): Map<SpecialButton, SpecialButtonState> {
        var buttons = specialButtons
        if (buttons == null) {
            buttons = view.getDefaultSpecialButtons(view)
            specialButtons = buttons
        }
        return buttons
    }

    /**
     * Reloads every live grid with the layout of its own page.
     *
     * @param info The `extra-keys` layout for [ExtraKeysState.PAGE_KEYS].
     * @param infoPage2 The `extra-keys-page2` layout for [ExtraKeysState.PAGE_KEYS_2].
     * @param heightPx The height in pixels of a single extra-key row.
     */
    fun reload(info: ExtraKeysInfo?, infoPage2: ExtraKeysInfo?, heightPx: Float) {
        viewFor(ExtraKeysState.PAGE_KEYS)?.reload(info, heightPx)
        viewFor(ExtraKeysState.PAGE_KEYS_2)?.reload(infoPage2, heightPx)
    }

    /** Applies the appearance flags to every live grid. */
    fun applyStyling(
        buttonTextAllCaps: Boolean,
        keycapVisuals: Boolean,
        keycapStyle: Int = ExtraKeysView.KEYCAP_STYLE_FLAT,
        extraKeysStyle: ExtraKeysStyle? = null,
    ) {
        appliedAllCaps = buttonTextAllCaps
        appliedKeycapVisuals = keycapVisuals
        appliedKeycapStyle = keycapStyle
        appliedExtraKeysStyle = extraKeysStyle
        for (view in grids.values) applyStylingTo(view)
    }

    private fun applyStylingTo(view: ExtraKeysView) {
        view.setButtonTextAllCaps(appliedAllCaps)
        view.setKeycapVisuals(appliedKeycapVisuals)
        view.setKeycapStyle(appliedKeycapStyle)
        view.setExtraKeysStyle(appliedExtraKeysStyle)
    }

    /**
     * Applies the appearance flags and then reloads the grids. The style must land before
     * `reload()`, because that rebuilds the keys and reads the style while creating them.
     */
    fun applyStylingAndReload(
        buttonTextAllCaps: Boolean,
        keycapVisuals: Boolean,
        keycapStyle: Int,
        info: ExtraKeysInfo?,
        infoPage2: ExtraKeysInfo?,
        heightPx: Float,
        extraKeysStyle: ExtraKeysStyle? = null,
    ) {
        applyStyling(buttonTextAllCaps, keycapVisuals, keycapStyle, extraKeysStyle)
        reload(info, infoPage2, heightPx)
    }

    /** Records the presets in effect without reporting a change (initial wiring). */
    fun markPresetsApplied(preset: String, page2Preset: String) {
        appliedPreset = preset
        appliedPage2Preset = page2Preset
    }

    /**
     * Records the presets now configured and reports whether either differs from the one last
     * applied, i.e. whether the grids must be reloaded.
     */
    fun presetChanged(preset: String, page2Preset: String): Boolean {
        if (preset == appliedPreset && page2Preset == appliedPage2Preset) return false
        markPresetsApplied(preset, page2Preset)
        return true
    }
}
