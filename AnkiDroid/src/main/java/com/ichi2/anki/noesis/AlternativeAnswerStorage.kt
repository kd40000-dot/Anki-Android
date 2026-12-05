// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import android.util.Base64
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.Field
import com.ichi2.anki.libanki.Note
import com.ichi2.anki.libanki.NotetypeJson
import org.json.JSONArray
import org.json.JSONObject

/** The primary answer remains in its original ordinary Anki field. */
internal data class AlternativeAnswerSet(
    val enabled: Boolean,
    val alternatives: List<String>,
) {
    init {
        require(alternatives.none { it.isBlank() }) { "Blank alternative answers are not allowed" }
        require(!enabled || alternatives.isNotEmpty()) { "Enabling alternatives requires at least one alternative" }
    }
}

/**
 * Standard note-field storage, never a separate table or collection-ID keyed sidecar.
 * Entries belong to a note and its typed field, not a deck or a scheduling preset.
 * No method in this class writes to the collection or modifies an existing note type in place.
 */
internal object AlternativeAnswerStorage {
    const val FIELD_NAME = "Noesis Accepted Answers"
    private const val DESCRIPTION = "Noesis managed alternative-answer storage v1"
    private const val PREFIX = "noesis-answers-v1:"
    private const val BASE64_FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

    private data class Entry(
        val fieldName: String,
        val fieldId: String?,
        val answers: AlternativeAnswerSet,
    )

    fun supportsNotetype(notetype: NotetypeJson): Boolean = notetype.isStd && !notetype.isImageOcclusion

    fun managedFieldIndex(notetype: NotetypeJson): Int? =
        if (isProvisioned(notetype)) notetype.fieldsNames.indexOf(FIELD_NAME).takeIf { it >= 0 } else null

    /** Only a recognized, explicitly provisioned field can be used. */
    fun isProvisioned(notetype: NotetypeJson): Boolean =
        supportsNotetype(notetype) &&
            notetype.fields.any { it.name == FIELD_NAME && it.jsonObject.optString("description") == DESCRIPTION }

    /**
     * Prepare an ordinary note-type change for the editor's existing schema-confirmation workflow.
     * Caller must obtain consent before persisting, then reload the note type and affected notes.
     * This never changes templates, existing fields, or their sort order.
     */
    fun prepareNotetype(
        col: Collection,
        notetype: NotetypeJson,
    ): NotetypeJson {
        require(supportsNotetype(notetype)) { "Alternative answers require a standard text note type" }
        require(notetype.fields.none { it.name.equals(FIELD_NAME, ignoreCase = true) }) { "Reserved field name already exists" }
        val copy = notetype.deepClone()
        val field = col.notetypes.newField(FIELD_NAME)
        field.sticky = false
        field.jsonObject.put("description", DESCRIPTION)
        field.jsonObject.put("plainText", true)
        col.notetypes.addField(copy, field)
        return copy
    }

    /**
     * Read an exact typed-field entry. A deleted/renamed field or changed field identity is
     * not silently rebound to a different question. Its stored data remains untouched.
     * Invalid/unknown payloads throw rather than masquerading as an empty set.
     */
    fun read(
        note: Note,
        fieldName: String,
    ): AlternativeAnswerSet? {
        if (!isProvisioned(note.notetype)) return null
        val field = sourceField(note, fieldName) ?: return null
        val entry = decode(note.getItem(FIELD_NAME))[fieldName] ?: return null
        return entry.answers.takeIf { entry.fieldId == stableId(field) }
    }

    /**
     * Stage changes on an existing/new Note, to be saved together with ordinary note fields.
     * Null explicitly removes the entry; disabling with copy(enabled=false) retains all answers.
     * Never overwrite corrupted data or an entry whose original field identity no longer matches.
     */
    fun write(
        note: Note,
        fieldName: String,
        answers: AlternativeAnswerSet?,
    ) {
        require(isProvisioned(note.notetype)) { "Note type must be explicitly provisioned first" }
        val field = requireNotNull(sourceField(note, fieldName)) { "Unknown or reserved answer field" }
        val entries = decode(note.getItem(FIELD_NAME))
        val old = entries[fieldName]
        require(old == null || old.fieldId == stableId(field)) { "Answer field identity changed; explicit recovery required" }
        if (answers == null) {
            entries.remove(fieldName)
        } else {
            entries[fieldName] = Entry(fieldName, stableId(field), answers)
        }
        note.setItem(FIELD_NAME, encode(entries.values))
    }

    private fun sourceField(
        note: Note,
        name: String,
    ): Field? = note.notetype.fields.firstOrNull { it.name == name && name != FIELD_NAME && name in note }

    private fun stableId(field: Field): String? =
        field.jsonObject
            .opt("id")
            ?.takeUnless { it == JSONObject.NULL }
            ?.toString()
            ?.takeIf { it.isNotBlank() && it != "0" }

    private fun encode(entries: kotlin.collections.Collection<Entry>): String {
        if (entries.isEmpty()) return ""
        val array = JSONArray()
        for (entry in entries) {
            val item = JSONObject()
            item.put("field", entry.fieldName)
            item.put("fieldId", entry.fieldId ?: JSONObject.NULL)
            item.put("enabled", entry.answers.enabled)
            item.put("alternatives", JSONArray(entry.answers.alternatives))
            array.put(item)
        }
        val json = JSONObject().put("version", 1).put("entries", array).toString()
        return PREFIX + Base64.encodeToString(json.toByteArray(Charsets.UTF_8), BASE64_FLAGS)
    }

    private fun decode(raw: String): LinkedHashMap<String, Entry> {
        val entries = linkedMapOf<String, Entry>()
        if (raw.isEmpty()) return entries
        require(raw.startsWith(PREFIX)) { "Unrecognized Noesis answer storage" }
        val encoded = raw.removePrefix(PREFIX)
        val bytes = Base64.decode(encoded, BASE64_FLAGS)
        require(Base64.encodeToString(bytes, BASE64_FLAGS) == encoded) { "Invalid alternative-answer encoding" }
        val json = JSONObject(bytes.toString(Charsets.UTF_8))
        require(json.opt("version") == 1) { "Unsupported alternative-answer storage version" }
        val array = json.getJSONArray("entries")
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            val name = item.get("field")
            val id = item.get("fieldId")
            val enabled = item.get("enabled")
            require(name is String && name.isNotBlank() && name != FIELD_NAME)
            require(id == JSONObject.NULL || id is String)
            require(enabled is Boolean)
            val alternatives = item.getJSONArray("alternatives")
            val values = ArrayList<String>(alternatives.length())
            for (j in 0 until alternatives.length()) {
                val value = alternatives.get(j)
                require(value is String)
                values.add(value)
            }
            val entry = Entry(name, id.takeUnless { it == JSONObject.NULL } as String?, AlternativeAnswerSet(enabled, values))
            require(entries.put(name, entry) == null) { "Duplicate alternative-answer field" }
        }
        return entries
    }
}
