// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.Note
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class AlternativeAnswerStorageTest : RobolectricTest() {
    private val storage = AlternativeAnswerStorage

    private fun provision(): Note {
        val original = col.notetypes.current()
        val prepared = storage.prepareNotetype(col, original)
        // Explicit schema consent in the test only; application code does not perform it.
        col.modSchema(check = false)
        col.notetypes.updateDict(prepared)
        val note = col.newNote(requireNotNull(col.notetypes.get(original.id)))
        note.setItem("Front", "dangerous")
        note.setItem("Back", "nguy hiểm")
        return note
    }

    @Test
    fun `ordinary note is unchanged and no automatic schema change occurs`() {
        val original = col.notetypes.current()
        val note = col.newNote(original)
        assertFalse(storage.isProvisioned(original))
        assertNull(storage.read(note, "Back"))
        assertFailsWith<IllegalArgumentException> { storage.write(note, "Back", AlternativeAnswerSet(true, listOf("other"))) }
        val prepared = storage.prepareNotetype(col, original)
        assertEquals(original.fieldsNames + storage.FIELD_NAME, prepared.fieldsNames)
        assertEquals(original.sortf, prepared.sortf)
        assertEquals(original.templates[0].qfmt, prepared.templates[0].qfmt)
        assertEquals(original.templates[0].afmt, prepared.templates[0].afmt)
        assertFalse(storage.FIELD_NAME in col.notetypes.current().fieldsNames)
    }

    @Test
    fun `native backend round trip retains primary answer and literal alternatives`() {
        val note = provision()
        val alternatives = listOf("hiểm nguy", "a,b; c", "\"quoted\" <literal> & text", "one\ntwo", "  preserve spaces  ", "😀")
        val answers = AlternativeAnswerSet(true, alternatives)
        storage.write(note, "Back", answers)
        col.addNote(note, 1L)
        val reloaded = col.getNote(note.id)
        assertTrue(storage.isProvisioned(reloaded.notetype))
        assertEquals("nguy hiểm", reloaded.getItem("Back"))
        assertEquals(answers, storage.read(reloaded, "Back"))
        assertFalse("hiểm nguy" in reloaded.firstCard(col).answer(col))
    }

    @Test
    fun `different typed fields and notes remain independent`() {
        val note = provision()
        val back = AlternativeAnswerSet(true, listOf("hiểm nguy"))
        val front = AlternativeAnswerSet(true, listOf("hazardous"))
        storage.write(note, "Back", back)
        storage.write(note, "Front", front)
        col.addNote(note, 1L)
        val reloaded = col.getNote(note.id)
        assertEquals(back, storage.read(reloaded, "Back"))
        assertEquals(front, storage.read(reloaded, "Front"))
        val other = col.newNote(reloaded.notetype)
        assertNull(storage.read(other, "Back"))
        assertEquals("", other.getItem(storage.FIELD_NAME))
    }

    @Test
    fun `disable retains alternatives and explicit removal affects only one field`() {
        val note = provision()
        val answers = AlternativeAnswerSet(true, listOf("hiểm nguy"))
        storage.write(note, "Front", answers)
        storage.write(note, "Back", answers)
        storage.write(note, "Back", answers.copy(enabled = false))
        col.addNote(note, 1L)
        val reloaded = col.getNote(note.id)
        assertEquals(answers.copy(enabled = false), storage.read(reloaded, "Back"))
        storage.write(reloaded, "Back", null)
        col.updateNote(reloaded)
        val saved = col.getNote(note.id)
        assertNull(storage.read(saved, "Back"))
        assertEquals(answers, storage.read(saved, "Front"))
        storage.write(saved, "Front", null)
        assertEquals("", saved.getItem(storage.FIELD_NAME))
    }

    @Test
    fun `malformed storage cannot be silently overwritten`() {
        val note = provision()
        val malformed = "user data"
        note.setItem(storage.FIELD_NAME, malformed)
        assertFailsWith<IllegalArgumentException> { storage.read(note, "Back") }
        assertFailsWith<IllegalArgumentException> { storage.write(note, "Back", AlternativeAnswerSet(true, listOf("other"))) }
        assertEquals(malformed, note.getItem(storage.FIELD_NAME))
    }

    @Test
    fun `reject blank alternatives and reserved or unknown source fields`() {
        val note = provision()
        assertFailsWith<IllegalArgumentException> { AlternativeAnswerSet(true, listOf(" ")) }
        assertFailsWith<IllegalArgumentException> { AlternativeAnswerSet(true, emptyList()) }
        val answers = AlternativeAnswerSet(true, listOf("other"))
        assertFailsWith<IllegalArgumentException> { storage.write(note, storage.FIELD_NAME, answers) }
        assertFailsWith<IllegalArgumentException> { storage.write(note, "Missing", answers) }
    }

    @Test
    fun `native note undo and redo preserve alternative data`() {
        val note = provision()
        col.addNote(note, 1L)
        val answers = AlternativeAnswerSet(true, listOf("hiểm nguy"))
        storage.write(note, "Back", answers)
        col.updateNote(note)
        assertEquals(answers, storage.read(col.getNote(note.id), "Back"))
        col.undo()
        assertNull(storage.read(col.getNote(note.id), "Back"))
        col.redo()
        assertEquals(answers, storage.read(col.getNote(note.id), "Back"))
    }

    @Test
    fun `reserved field collision cannot be claimed`() {
        val original = col.notetypes.current().deepClone()
        col.notetypes.addField(original, col.notetypes.newField(storage.FIELD_NAME))
        assertFalse(storage.isProvisioned(original))
        assertFailsWith<IllegalArgumentException> { storage.prepareNotetype(col, original) }
    }
}
