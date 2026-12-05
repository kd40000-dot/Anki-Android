// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.Note
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class AlternativeAnswerEditorDraftTest : RobolectricTest() {
    private val storage = AlternativeAnswerStorage

    private fun provision(): Note {
        val original = col.notetypes.current()
        val prepared = storage.prepareNotetype(col, original)
        col.modSchema(check = false)
        col.notetypes.updateDict(prepared)
        return col.newNote(requireNotNull(col.notetypes.get(original.id))).apply {
            setItem("Front", "dangerous")
            setItem("Back", "nguy hiểm")
        }
    }

    @Test
    fun `apply returns field content without modifying original note`() {
        val note = provision()
        val draft = AlternativeAnswerEditorDraft.open(note, "Back", "")
        assertNull(draft.initial)
        val alternatives = listOf("hiểm nguy", "nguy hại")
        val payload = draft.apply(note, "", true, alternatives)
        assertEquals("", note.getItem(storage.FIELD_NAME))
        assertEquals("nguy hiểm", note.getItem("Back"))
        note.setItem(storage.FIELD_NAME, payload)
        assertEquals(AlternativeAnswerSet(true, alternatives), storage.read(note, "Back"))
    }

    @Test
    fun `successive dialogs compose current unsaved payload`() {
        val note = provision()
        val first = AlternativeAnswerEditorDraft.open(note, "Back", "")
        val payload = first.apply(note, "", true, listOf("hiểm nguy"))
        val second = AlternativeAnswerEditorDraft.open(note, "Front", payload)
        val finalPayload = second.apply(note, payload, true, listOf("hazardous"))
        note.setItem(storage.FIELD_NAME, finalPayload)
        assertEquals(AlternativeAnswerSet(true, listOf("hiểm nguy")), storage.read(note, "Back"))
        assertEquals(AlternativeAnswerSet(true, listOf("hazardous")), storage.read(note, "Front"))
    }

    @Test
    fun `disabling retains values and stale dialog cannot overwrite newer edit`() {
        val note = provision()
        val original = AlternativeAnswerEditorDraft.open(note, "Back", "")
        val payload = original.apply(note, "", true, listOf("hiểm nguy"))
        assertFailsWith<IllegalArgumentException> { original.apply(note, payload, false, emptyList()) }
        val next = AlternativeAnswerEditorDraft.open(note, "Back", payload)
        val disabled = next.apply(note, payload, false, listOf("hiểm nguy"))
        note.setItem(storage.FIELD_NAME, disabled)
        assertEquals(AlternativeAnswerSet(false, listOf("hiểm nguy")), storage.read(note, "Back"))
    }

    @Test
    fun `invalid edits do not change source data`() {
        val note = provision()
        val draft = AlternativeAnswerEditorDraft.open(note, "Back", "")
        assertFailsWith<IllegalArgumentException> { draft.apply(note, "", true, emptyList()) }
        assertFailsWith<IllegalArgumentException> { draft.apply(note, "", true, listOf(" ")) }
        assertEquals("", note.getItem(storage.FIELD_NAME))
    }

    @Test
    fun `saved note identity prevents applying result to a different note`() {
        val note = provision()
        col.addNote(note, 1L)
        val draft = AlternativeAnswerEditorDraft.open(note, "Back", "")
        val other = col.newNote(note.notetype).apply { setItem("Front", "other") }
        col.addNote(other, 1L)
        assertFailsWith<IllegalArgumentException> { draft.apply(other, "", true, listOf("other")) }
    }
}
