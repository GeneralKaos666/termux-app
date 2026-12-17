package com.termux.app.data.customization

import com.termux.app.domain.customization.component.ComponentCustomization

/** The persistence seam the component repository and its tests use. */
interface ComponentStore {
    fun load(): ComponentCustomization
    fun save(customization: ComponentCustomization): Boolean
}
