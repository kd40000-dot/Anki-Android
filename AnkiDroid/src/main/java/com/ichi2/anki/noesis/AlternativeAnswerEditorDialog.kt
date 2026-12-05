// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import android.app.Dialog
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.ichi2.anki.R
import kotlin.math.roundToInt

/**
 * Structured, non-persisting editor for one typed field. The host applies the result to
 * its existing note-field draft; this dialog never accesses CollectionManager.
 */
internal class AlternativeAnswerEditorDialog : DialogFragment() {
    private lateinit var enabled: MaterialSwitch
    private lateinit var rows: LinearLayout
    private lateinit var error: TextView
    private val entries = mutableListOf<TextInputEditText>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val padding = (20 * resources.displayMetrics.density).roundToInt()
        val body =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padding, padding / 2, padding, 0)
            }
        enabled =
            MaterialSwitch(context).apply {
                setText(R.string.noesis_answers_enabled)
                isChecked = savedInstanceState?.getBoolean(KEY_ENABLED) ?: requireArguments().getBoolean(KEY_ENABLED)
            }
        body.addView(enabled)
        body.addView(
            TextView(context).apply {
                setText(R.string.noesis_answers_explanation)
            },
        )
        rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        body.addView(rows)
        entries.clear()
        val values = savedInstanceState?.getStringArrayList(KEY_ROWS) ?: requireArguments().getStringArrayList(KEY_ROWS).orEmpty()
        values.forEach(::addRow)
        body.addView(
            MaterialButton(context).apply {
                setText(R.string.noesis_answers_add)
                setOnClickListener {
                    addRow("")
                    entries.last().requestFocus()
                }
            },
        )
        error = TextView(context)
        error.visibility = android.view.View.GONE
        body.addView(error)

        val scroll = ScrollView(context).apply { addView(body) }
        val dialog =
            MaterialAlertDialogBuilder(context)
                .setTitle(getString(R.string.noesis_answers_for_field, requireArguments().getString(KEY_FIELD)))
                .setView(scroll)
                .setNegativeButton(R.string.dialog_cancel, null)
                .setPositiveButton(R.string.noesis_answers_apply, null)
                .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                submit()
            }
        }
        return dialog
    }

    private fun addRow(value: String) {
        val context = requireContext()
        val row = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val input = TextInputEditText(context)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.setText(value)
        val wrapper =
            TextInputLayout(context).apply {
                hint = getString(R.string.noesis_answers_alternative)
                addView(input, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        row.addView(wrapper)
        row.addView(
            MaterialButton(context).apply {
                setText(R.string.noesis_answers_remove)
                setOnClickListener {
                    entries.remove(input)
                    rows.removeView(row)
                }
            },
        )
        entries.add(input)
        rows.addView(row)
    }

    private fun submit() {
        val values = entries.map { it.text?.toString().orEmpty() }
        val message =
            when {
                values.any { it.isBlank() } -> R.string.noesis_answers_blank_error
                enabled.isChecked && values.isEmpty() -> R.string.noesis_answers_empty_error
                else -> null
            }
        if (message != null) {
            error.setText(message)
            error.visibility = android.view.View.VISIBLE
            return
        }
        val result =
            Bundle(requireArguments()).apply {
                putBoolean(KEY_ENABLED, enabled.isChecked)
                putStringArrayList(KEY_ROWS, ArrayList(values))
            }
        parentFragmentManager.setFragmentResult(REQUEST_KEY, result)
        dismiss()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::enabled.isInitialized) {
            outState.putBoolean(KEY_ENABLED, enabled.isChecked)
            outState.putStringArrayList(KEY_ROWS, ArrayList(entries.map { it.text?.toString().orEmpty() }))
        }
    }

    companion object {
        const val REQUEST_KEY = "noesis.alternativeAnswers.editResult"
        const val KEY_FIELD = "field"
        const val KEY_NOTE_ID = "noteId"
        const val KEY_NOTETYPE_ID = "noteTypeId"
        const val KEY_PAYLOAD = "payload"
        const val KEY_ENABLED = "enabled"
        const val KEY_ROWS = "rows"
        const val KEY_SESSION = "session"
        const val KEY_FIELDS = "fields"

        fun newInstance(
            draft: AlternativeAnswerEditorDraft,
            session: String,
        ): AlternativeAnswerEditorDialog =
            AlternativeAnswerEditorDialog().apply {
                arguments =
                    Bundle().apply {
                        putString(KEY_FIELD, draft.fieldName)
                        putString(KEY_SESSION, session)
                        putStringArrayList(KEY_FIELDS, ArrayList(draft.fieldSignature))
                        putLong(KEY_NOTE_ID, draft.noteId)
                        putLong(KEY_NOTETYPE_ID, draft.noteTypeId)
                        putString(KEY_PAYLOAD, draft.originalPayload)
                        putBoolean(KEY_ENABLED, draft.initial?.enabled ?: false)
                        putStringArrayList(KEY_ROWS, ArrayList(draft.initial?.alternatives.orEmpty()))
                    }
            }
    }
}
