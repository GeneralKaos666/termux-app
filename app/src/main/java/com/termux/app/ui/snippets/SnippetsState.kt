package com.termux.app.ui.snippets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.data.snippets.SnippetStore
import com.termux.app.domain.snippets.MAX_SNIPPETS
import com.termux.app.domain.snippets.Snippet

/**
 * Editable snippet list for [SnippetsScreen].
 *
 * Edits stay in memory until [save], so a mis-tap does not rewrite the store; the screen's Apply
 * action calls [save] and finishes. Rows added here get a local [DRAFT_ID_PREFIX] id, because the
 * screen edits and deletes by id: two new rows sharing an id would edit or delete each other.
 * [save] strips the draft ids and lets the store number the rows it keeps.
 */
class SnippetsState(private val store: SnippetStore) {

    /** Next draft number; never reused, so a removed row's id cannot come back. */
    private var nextDraftId = 1

    var items: List<Snippet> by mutableStateOf(store.load())
        private set

    /** True when the editor holds edits that [save] has not written yet. */
    var dirty: Boolean by mutableStateOf(false)
        private set

    /** True when no more rows can be added; the store keeps at most [MAX_SNIPPETS]. */
    val atLimit: Boolean
        get() = items.size >= MAX_SNIPPETS

    /**
     * Appends a draft row; a blank label or command is ignored rather than saved as an empty chip.
     * @return whether a row was appended.
     */
    fun add(label: String, command: String): Boolean {
        if (atLimit) return false
        val trimmedLabel = label.trim()
        val trimmedCommand = command.trim()
        if (trimmedLabel.isEmpty() || trimmedCommand.isEmpty()) return false
        items = items + Snippet(id = newDraftId(), label = trimmedLabel, command = trimmedCommand)
        dirty = true
        return true
    }

    /**
     * Appends an empty row for the add button; [save] drops it again if it is left blank.
     * @return whether a row was appended.
     */
    fun addBlank(): Boolean {
        if (atLimit) return false
        items = items + Snippet(id = newDraftId(), label = "", command = "")
        dirty = true
        return true
    }

    private fun newDraftId(): String = DRAFT_ID_PREFIX + nextDraftId++

    fun update(id: String, label: String, command: String) =
        updateField(id) { it.copy(label = label, command = command) }

    /** Edits one field only, so a stale sibling value cannot revert the other field. */
    fun updateLabel(id: String, label: String) = updateField(id) { it.copy(label = label) }

    fun updateCommand(id: String, command: String) = updateField(id) { it.copy(command = command) }

    private fun updateField(id: String, transform: (Snippet) -> Snippet) {
        if (items.none { it.id == id }) return
        items = items.map { snippet -> if (snippet.id == id) transform(snippet) else snippet }
        dirty = true
    }

    fun remove(id: String) {
        if (items.none { it.id == id }) return
        items = items.filterNot { it.id == id }
        dirty = true
    }

    /** Puts a removed row back at [index] (clamped) for undo; restores clean state when unchanged. */
    fun restoreRemoved(index: Int, snippet: Snippet) {
        if (atLimit || items.any { it.id == snippet.id }) return
        val restored = items.toMutableList()
        restored.add(index.coerceIn(0, restored.size), snippet)
        items = restored
        dirty = items != store.load()
    }

    /** Moves the row at [from] to [to]; an out-of-range index leaves the list untouched. */
    fun move(from: Int, to: Int) {
        if (from !in items.indices || to !in items.indices || from == to) return
        val reordered = items.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to, moved)
        items = reordered
        dirty = true
    }

    /** Restores an unsaved draft after process recreation; marks it dirty so leaving still warns. */
    fun restore(items: List<Snippet>) {
        this.items = items
        // Compare with what is stored, not with emptiness: a draft that deleted every row is still
        // an unsaved edit and must warn before it is thrown away.
        dirty = items != store.load()
        nextDraftId = 1 + (items.mapNotNull { snippet ->
            snippet.id.takeIf { it.startsWith(DRAFT_ID_PREFIX) }
                ?.removePrefix(DRAFT_ID_PREFIX)
                ?.toIntOrNull()
        }.maxOrNull() ?: 0)
    }

    /** Losslessly encodes the current editor rows for saved-instance state, including blank rows. */
    fun encodeDraft(): String = items.joinToString("|") { snippet ->
        listOf(snippet.id, snippet.label, snippet.command).joinToString(".") { field ->
            java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(field.toByteArray(Charsets.UTF_8))
        }
    }

    /** Restores a draft written by [encodeDraft]. */
    fun restoreDraft(raw: String?) {
        if (raw == null) return
        if (raw.isEmpty()) {
            restore(emptyList())
            return
        }
        val restored = runCatching {
            raw.split("|").map { item ->
                val fields = item.split(".")
                require(fields.size == 3) { "malformed snippet draft row" }
                fun decode(value: String): String =
                    String(java.util.Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
                Snippet(id = decode(fields[0]), label = decode(fields[1]), command = decode(fields[2]))
            }
        }.getOrNull() ?: return
        restore(restored)
    }

    /** Normalizes and persists the list, returning what was written. */
    fun save(): List<Snippet> {
        // A draft id is local to this editor; the store owns the ids of saved rows.
        val saved = store.save(items.map { snippet ->
            if (snippet.id.startsWith(DRAFT_ID_PREFIX)) snippet.copy(id = "") else snippet
        })
        items = saved
        dirty = false
        return saved
    }
}

/** Marks the id of a row that exists only in the editor. */
private const val DRAFT_ID_PREFIX = "draft-"
