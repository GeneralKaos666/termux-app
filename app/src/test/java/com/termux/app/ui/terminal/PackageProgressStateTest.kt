package com.termux.app.ui.terminal

import com.termux.app.domain.pkg.PackagePhase
import com.termux.app.domain.pkg.PackageProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackageProgressStateTest {

    @Test
    fun `refresh publishes and clears the provider value`() {
        val state = PackageProgressState()
        var next: PackageProgress? = PackageProgress(PackagePhase.CONFIGURE, "nodejs", null, 7, 16)
        state.provider { next }

        state.refresh()
        assertEquals("nodejs", state.active?.packageName)

        next = null
        state.refresh()
        assertNull(state.active)
    }

    @Test
    fun `a state without a provider stays hidden`() {
        val state = PackageProgressState()

        state.refresh()

        assertNull(state.active)
    }
}
