package com.termux.app.data.customization

import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.sanitized
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentCustomizationRepositoryTest {

    @Test
    fun `replace sanitizes and persists before emitting`() {
        val store = FakeComponentStore()
        lateinit var repository: ComponentCustomizationRepository
        store.onSave = {
            assertEquals(ComponentCustomization(), repository.state.value)
        }
        repository = ComponentCustomizationRepository(store)
        val input = ComponentCustomization(
            sessionBar = SessionBarCustomization(
                style = SessionBarStyle(bar = PartStyle(fill = 0x112233, transparencyPercent = 999)),
                controls = listOf(
                    SessionBarControl(
                        id = " custom ",
                        action = SessionBarAction.SendText(" hi ", false),
                        slot = SessionBarSlot.LEADING,
                    ),
                ),
            ),
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(keyNormal = PartStyle(size = 99f)),
            ),
        )
        val expected = input.sanitized()
        assertEquals(100, expected.sessionBar.style.bar.transparencyPercent)
        assertEquals(0xFF112233.toInt(), expected.sessionBar.style.bar.fill)
        assertEquals("custom", expected.sessionBar.controls?.single()?.id)

        assertTrue(repository.replace(input))
        assertEquals(expected, store.saved)
        assertEquals(expected, repository.state.value)
    }

    @Test
    fun `failed save leaves previous state unchanged`() {
        val initial = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(
                style = ExtraKeysStyle(bar = PartStyle(fill = 0xFF112233.toInt())),
            ),
        )
        val store = FakeComponentStore(loaded = initial)
        val repository = ComponentCustomizationRepository(store)
        store.saveResult = false

        assertFalse(
            repository.replace(
                ComponentCustomization(
                    sessionBar = SessionBarCustomization(
                        style = SessionBarStyle(bar = PartStyle(fill = 0xFF445566.toInt())),
                    ),
                ),
            ),
        )
        assertEquals(initial, repository.state.value)
    }

    @Test
    fun `save exception is contained and previous state stays`() {
        val initial = ComponentCustomization(
            sessionBar = SessionBarCustomization(
                style = SessionBarStyle(bar = PartStyle(fill = 0xFF112233.toInt())),
            ),
        )
        val store = FakeComponentStore(loaded = initial)
        val repository = ComponentCustomizationRepository(store)
        store.throwOnSave = true

        assertFalse(
            repository.updateSessionBar(
                SessionBarCustomization(
                    style = SessionBarStyle(bar = PartStyle(fill = 0xFF445566.toInt())),
                ),
            ),
        )
        assertEquals(initial, repository.state.value)
    }

    @Test
    fun `updateSessionBar and updateExtraKeys preserve the other component`() {
        val initialExtraKeys = ExtraKeysCustomization(
            style = ExtraKeysStyle(bar = PartStyle(fill = 0xFF112233.toInt())),
        )
        val store = FakeComponentStore(loaded = ComponentCustomization(extraKeys = initialExtraKeys))
        val repository = ComponentCustomizationRepository(store)

        val sessionBar = SessionBarCustomization(
            style = SessionBarStyle(bar = PartStyle(transparencyPercent = 999)),
        )
        assertTrue(repository.updateSessionBar(sessionBar))
        assertEquals(sessionBar.sanitized(), repository.state.value.sessionBar)
        assertEquals(initialExtraKeys, repository.state.value.extraKeys)

        val extraKeys = ExtraKeysCustomization(
            style = ExtraKeysStyle(bar = PartStyle(fill = 0x80123456.toInt())),
        )
        assertTrue(repository.updateExtraKeys(extraKeys))
        assertEquals(extraKeys.sanitized(), repository.state.value.extraKeys)
        assertEquals(sessionBar.sanitized(), repository.state.value.sessionBar)
        assertEquals(extraKeys.sanitized(), store.saved?.extraKeys)
    }
}

private class FakeComponentStore(
    var loaded: ComponentCustomization = ComponentCustomization(),
) : ComponentStore {
    var saved: ComponentCustomization? = null
    var saveResult: Boolean = true
    var throwOnSave: Boolean = false
    var onSave: (() -> Unit)? = null

    override fun load(): ComponentCustomization = loaded

    override fun save(customization: ComponentCustomization): Boolean {
        saved = customization
        onSave?.invoke()
        if (throwOnSave) error("save failed")
        return saveResult
    }
}
