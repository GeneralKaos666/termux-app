package com.termux.app.data.customization

import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.sanitized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for session-bar and extra-keys customization.
 *
 * Writes persist the sanitized value first and only then publish it, so a failed save leaves the
 * previous state visible and is reported to the caller.
 */
class ComponentCustomizationRepository(private val store: ComponentStore) {

    private val _state = MutableStateFlow(
        runCatching { store.load() }.getOrDefault(ComponentCustomization()),
    )
    val state: StateFlow<ComponentCustomization> = _state.asStateFlow()

    @Synchronized
    fun replace(customization: ComponentCustomization): Boolean {
        val sanitized = customization.sanitized()
        val saved = runCatching { store.save(sanitized) }.getOrDefault(false)
        if (!saved) return false
        _state.value = sanitized
        return true
    }

    @Synchronized
    fun updateSessionBar(settings: SessionBarCustomization): Boolean =
        replace(_state.value.copy(sessionBar = settings.sanitized()))

    @Synchronized
    fun updateExtraKeys(settings: ExtraKeysCustomization): Boolean =
        replace(_state.value.copy(extraKeys = settings.sanitized()))
}
