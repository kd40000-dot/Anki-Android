// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import com.ichi2.anki.libanki.Note

/**
 * A detached edit session. The ordinary note editor owns the actual save/undo operation.
 * No draft operation writes the database or mutates the original Note.
 */
internal class AlternativeAnswerEditorDraft private constructor(
    private val source: Note,
    val fieldName: String,
    val originalPayload: String,
    val initial: AlternativeAnswerSet?,
) {
    val noteId get() = source.id
    val noteTypeId get() = source.noteTypeId
    val fieldSignature = source.notetype.fields.map { "${it.name}:${it.jsonObject.opt("id")}" }

    /**
     * Validate the edited rows and return the new opaque field value. Empty rows are not
     * silently discarded: the editor must explicitly remove them. Cancel never calls this.
     */
    fun apply(
        current: Note,
        currentPayload: String,
        enabled: Boolean,
        rows: List<String>,
    ): String {
        require(current.id == noteId && current.noteTypeId == noteTypeId) { "Note changed while editing alternatives" }
        require(current.notetype.fields.map { "${it.name}:${it.jsonObject.opt("id")}" } == fieldSignature) {
            "Note fields changed while editing alternatives"
        }
        require(currentPayload == originalPayload) { "Alternative answers changed while editing" }

        // Re-read against the current field identity before writing. A stale/renamed
        // field must never cause a silent replacement of an existing entry.
        val detached = current.detachedWithPayload(currentPayload)
        require(AlternativeAnswerStorage.read(detached, fieldName) == initial) { "Answer field changed while editing" }
        val value = if (!enabled && rows.isEmpty()) null else AlternativeAnswerSet(enabled, rows.toList())
        AlternativeAnswerStorage.write(detached, fieldName, value)
        return detached.getItem(AlternativeAnswerStorage.FIELD_NAME)
    }

    companion object {
        /**
         * Use the current UI value, not just the saved note, so successive dialogs compose.
         * The note field list is copied because Note.clone() itself is shallow.
         */
        fun open(
            note: Note,
            fieldName: String,
            currentPayload: String,
        ): AlternativeAnswerEditorDraft {
            require(AlternativeAnswerStorage.isProvisioned(note.notetype)) { "Note type must be provisioned first" }
            require(fieldName != AlternativeAnswerStorage.FIELD_NAME && fieldName in note) { "Unknown answer field" }
            val detached = note.detachedWithPayload(currentPayload)
            val initial = AlternativeAnswerStorage.read(detached, fieldName)
            return AlternativeAnswerEditorDraft(detached, fieldName, currentPayload, initial)
        }
    }
}

private fun Note.detachedWithPayload(payload: String): Note =
    clone().also {
        it.fields = fields.toMutableList()
        it.setItem(AlternativeAnswerStorage.FIELD_NAME, payload)
    }
