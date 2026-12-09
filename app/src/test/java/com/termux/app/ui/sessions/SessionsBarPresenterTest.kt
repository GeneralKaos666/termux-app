package com.termux.app.ui.sessions

import com.termux.app.domain.sessions.SessionSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionsBarPresenterTest {

    private fun snapshot(name: String) = SessionSnapshot(name, name, running = true, exitStatus = 0)

    private fun row(id: Int, name: String, active: Boolean = false, subtitle: String? = null) =
        SessionRow(snapshot(name), id, active, subtitle)

    @Test
    fun `labelsUseStableIdsAfterReorder`() {
        val a = row(1, "a")
        val b = row(2, "b")

        val forward = presentSessionsBar(listOf(a, b), bootstrapInstalled = true, unseen = emptySet())
        val swapped = presentSessionsBar(listOf(b, a), bootstrapInstalled = true, unseen = emptySet())

        assertEquals(listOf(1, 2), forward.items.map { it.id })
        assertEquals(listOf(2, 1), swapped.items.map { it.id })
        assertEquals(
            forward.items.associate { it.id to it.title },
            swapped.items.associate { it.id to it.title },
        )
    }

    @Test
    fun `activeRowIsMarked`() {
        val model = presentSessionsBar(
            listOf(row(1, "a"), row(2, "b", active = true)),
            bootstrapInstalled = true,
            unseen = emptySet(),
        )

        assertFalse(model.items.first { it.id == 1 }.active)
        assertTrue(model.items.first { it.id == 2 }.active)
    }

    @Test
    fun `emptyRowsProduceStarterCommands`() {
        val installed = presentSessionsBar(emptyList(), bootstrapInstalled = true, unseen = emptySet())
        val missing = presentSessionsBar(emptyList(), bootstrapInstalled = false, unseen = emptySet())

        assertEquals(
            listOf("pkg upgrade", "pkg install neofetch", "ls"),
            installed.starterCommands.map { it.command },
        )
        assertTrue(missing.starterCommands.isEmpty())
        assertTrue(installed.items.isEmpty())
    }

    @Test
    fun `starterCommandsAreDroppedOnceASessionExists`() {
        val model = presentSessionsBar(
            listOf(row(1, "a")),
            bootstrapInstalled = true,
            unseen = emptySet(),
        )

        assertTrue(model.starterCommands.isEmpty())
    }

    @Test
    fun `unseenIsProjectedFromTheTrackerSet`() {
        val model = presentSessionsBar(
            listOf(row(1, "a"), row(2, "b")),
            bootstrapInstalled = true,
            unseen = setOf(2),
        )

        assertFalse(model.items.first { it.id == 1 }.unseenOutput)
        assertTrue(model.items.first { it.id == 2 }.unseenOutput)
    }
}
