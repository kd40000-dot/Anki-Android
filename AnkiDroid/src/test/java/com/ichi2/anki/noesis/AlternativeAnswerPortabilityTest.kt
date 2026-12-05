// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import androidx.test.ext.junit.runners.AndroidJUnit4
import anki.import_export.ImportAnkiPackageOptions
import anki.import_export.exportLimit
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.CollectionFiles
import com.ichi2.anki.libanki.Note
import com.ichi2.anki.libanki.Storage
import com.ichi2.anki.libanki.exportAnkiPackage
import com.ichi2.anki.libanki.importCollectionPackage
import com.ichi2.anki.libanki.testutils.createDatabaseUsingRustBackend
import net.ankiweb.rsdroid.BackendFactory
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Real native package operations on isolated on-disk collections, not a JSON mock. */
@RunWith(AndroidJUnit4::class)
class AlternativeAnswerPortabilityTest : RobolectricTest() {
    private val storage = AlternativeAnswerStorage
    private val accepted = AlternativeAnswerSet(true, listOf("hiểm nguy", "a,b; c", "<literal> & text", "one\ntwo", "😀"))
    private val disabled = AlternativeAnswerSet(false, listOf("hazardous"))

    private fun <T> withDiskCollection(
        folder: File,
        block: (Collection) -> T,
    ): T {
        val backend = BackendFactory.getBackend()
        try {
            val collection =
                Storage.collection(
                    collectionFiles = CollectionFiles.FolderBasedCollection(folder),
                    databaseBuilder = ::createDatabaseUsingRustBackend,
                    backend = backend,
                )
            try {
                return block(collection)
            } finally {
                collection.close()
            }
        } finally {
            backend.close()
        }
    }

    private fun createNote(collection: Collection): Note {
        val original = requireNotNull(collection.notetypes.byName("Basic"))
        val prepared = storage.prepareNotetype(collection, original)
        prepared.name = "Noesis portability test"
        collection.modSchema(check = false)
        collection.notetypes.updateDict(prepared)
        val note = collection.newNote(requireNotNull(collection.notetypes.get(original.id)))
        note.setItem("Front", "dangerous")
        note.setItem("Back", "nguy hiểm")
        storage.write(note, "Back", accepted)
        storage.write(note, "Front", disabled)
        collection.addNote(note, 1L)
        return note
    }

    private fun assertRestored(collection: Collection) {
        val note = collection.getNote(collection.findNotes("").single())
        assertTrue(storage.isProvisioned(note.notetype))
        assertEquals("dangerous", note.getItem("Front"))
        assertEquals("nguy hiểm", note.getItem("Back"))
        assertEquals(accepted, storage.read(note, "Back"))
        assertEquals(disabled, storage.read(note, "Front"))
        assertEquals(1, note.cardIds(collection).size)
        val answer = note.firstCard(collection).answer(collection)
        assertTrue("nguy hiểm" in answer)
        assertFalse("hiểm nguy" in answer)
        assertFalse("noesis-answers-v1:" in answer)
    }

    @Test
    fun `close and reopen preserves managed field and exact alternatives`() {
        val folder = tempFolder.newFolder()
        withDiskCollection(folder) { collection -> createNote(collection) }
        withDiskCollection(folder, ::assertRestored)
    }

    @Test
    fun `modern package preserves alternatives in a different collection without scheduling`() {
        checkPackage(legacy = false)
    }

    @Test
    fun `legacy package preserves alternatives in a different collection without scheduling`() {
        checkPackage(legacy = true)
    }

    private fun checkPackage(legacy: Boolean) {
        val packageFile = File(tempFolder.root, "alternatives.apkg")
        withDiskCollection(tempFolder.newFolder()) { source ->
            createNote(source)
            source.exportAnkiPackage(
                outPath = packageFile.absolutePath,
                withScheduling = false,
                withDeckConfigs = false,
                withMedia = false,
                limit = exportLimit { deckId = 1L },
                legacy = legacy,
            )
        }
        assertTrue(packageFile.length() > 0)
        withDiskCollection(tempFolder.newFolder()) { destination ->
            assertTrue(destination.findNotes("").isEmpty())
            destination.importAnkiPackage(packageFile.absolutePath, ImportAnkiPackageOptions.getDefaultInstance())
            destination.notetypes.clearCache()
            assertRestored(destination)
        }
    }

    @Test
    fun `native collection backup restores alternatives`() {
        val backups = tempFolder.newFolder()
        withDiskCollection(tempFolder.newFolder()) { source ->
            createNote(source)
            assertTrue(source.createBackup(backups.absolutePath, force = true, waitForCompletion = true))
        }
        val backup = requireNotNull(backups.listFiles()).single { it.extension == "colpkg" }
        val folder = tempFolder.newFolder()
        val backend = BackendFactory.getBackend()
        try {
            importCollectionPackage(backend, CollectionFiles.FolderBasedCollection(folder), backup.absolutePath)
        } finally {
            backend.close()
        }
        withDiskCollection(folder, ::assertRestored)
    }

    @Test
    fun `renaming a typed field does not silently rebind stored alternatives`() {
        withDiskCollection(tempFolder.newFolder()) { collection ->
            val note = createNote(collection)
            val stored = collection.getNote(note.id).getItem(storage.FIELD_NAME)
            val model = requireNotNull(collection.notetypes.get(note.noteTypeId)).deepClone()
            val field = model.fields.first { it.name == "Back" }
            collection.notetypes.renameField(model, field, "Translation")
            collection.modSchema(check = false)
            collection.notetypes.updateDict(model)
            val reloaded = collection.getNote(note.id)
            assertEquals("nguy hiểm", reloaded.getItem("Translation"))
            assertNull(storage.read(reloaded, "Translation"))
            assertEquals(stored, reloaded.getItem(storage.FIELD_NAME))
            assertEquals(disabled, storage.read(reloaded, "Front"))
        }
    }
}
