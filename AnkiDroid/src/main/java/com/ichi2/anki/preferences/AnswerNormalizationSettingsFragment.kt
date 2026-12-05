// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.preferences

import android.os.Bundle
import android.view.View
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.R
import com.ichi2.anki.SingleFragmentActivity
import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.DeckId
import com.ichi2.anki.noesis.AnswerNormalizationRule
import com.ichi2.anki.noesis.EffectiveBooleanSetting
import com.ichi2.anki.noesis.answerNormalizationSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import timber.log.Timber

/** Native settings page, independent of the web-based scheduling preset editor. */
class AnswerNormalizationSettingsFragment : SettingsFragment() {
    override val preferenceResource: Int
        get() = R.xml.preferences_answer_normalization
    override val analyticsScreenNameConstant: String
        get() = "prefs.noesis.answerNormalization"

    private val deckId: DeckId?
        get() = arguments?.takeIf { it.containsKey(ARG_DECK_ID) }?.getLong(ARG_DECK_ID)

    private lateinit var scope: Preference
    private lateinit var switches: Map<AnswerNormalizationRule, SwitchPreferenceCompat>
    private val resets = mutableMapOf<AnswerNormalizationRule, Preference>()
    private var resetAll: Preference? = null
    private var busy = true

    override fun initSubscreen() {
        val context = requireContext()
        resets.clear()
        resetAll = null
        scope =
            Preference(context).apply {
                order = -3
                isSelectable = false
                isPersistent = false
                title = getString(R.string.noesis_normalization_loading)
                summary = getString(R.string.noesis_normalization_preview)
            }
        preferenceScreen.addPreference(scope)

        switches =
            AnswerNormalizationRule.entries.associateWith { rule ->
                val row = requireNotNull(findPreference<SwitchPreferenceCompat>(getString(rule.preferenceKey)))
                row.order = rule.ordinal * 2
                row.isPersistent = false
                row.isEnabled = false
                row.setOnPreferenceChangeListener { _, newValue ->
                    update {
                        val settings = answerNormalizationSettings()
                        val id = deckId
                        if (id == null) {
                            settings.setGlobal(rule, newValue as Boolean)
                        } else {
                            settings.setDeckOverride(rule, id, newValue as Boolean)
                        }
                    }
                    // Render only the committed value, not an optimistic SharedPreferences write.
                    false
                }
                if (deckId != null) {
                    val reset =
                        Preference(context).apply {
                            key = row.key + ".reset"
                            order = rule.ordinal * 2 + 1
                            isPersistent = false
                            title = getString(R.string.noesis_normalization_reset_rule, row.title)
                            isVisible = false
                            setOnPreferenceClickListener {
                                update { answerNormalizationSettings().resetDeckOverride(rule, requireNotNull(deckId)) }
                                true
                            }
                        }
                    resets[rule] = reset
                    preferenceScreen.addPreference(reset)
                }
                row
            }

        if (deckId != null) {
            val reset =
                Preference(context).apply {
                    key = "noesis_normalization_reset_all"
                    order = -2
                    isPersistent = false
                    setTitle(R.string.noesis_normalization_reset_all)
                    setSummary(R.string.noesis_normalization_reset_summary)
                    isEnabled = false
                    setOnPreferenceClickListener {
                        update { answerNormalizationSettings().resetAllDeckOverrides(requireNotNull(deckId)) }
                        true
                    }
                }
            resetAll = reset
            preferenceScreen.addPreference(reset)
        }
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        if (activity?.javaClass == SingleFragmentActivity::class.java) {
            // The standalone host already applies system-bar insets to its container.
            ViewCompat.setOnApplyWindowInsetsListener(view, null)
        }
        busy = false
        update { }
    }

    private fun update(change: Collection.() -> Unit) {
        if (busy) return
        busy = true
        switches.values.forEach { it.isEnabled = false }
        resets.values.forEach { it.isEnabled = false }
        resetAll?.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val id = deckId
                val snapshot =
                    withCol {
                        val name = id?.let { requireNotNull(decks.getLegacy(it)).also { deck -> require(deck.isNormal) }.name }
                        change(this)
                        val settings = answerNormalizationSettings()
                        val values =
                            AnswerNormalizationRule.entries.associateWith { rule ->
                                if (id == null) {
                                    EffectiveBooleanSetting(settings.global(rule), false)
                                } else {
                                    settings.forDeck(rule, id)
                                }
                            }
                        name to values
                    }
                scope.title =
                    snapshot.first?.let { getString(R.string.noesis_normalization_deck_scope, it) }
                        ?: getString(R.string.noesis_normalization_global_scope)
                scope.setSummary(R.string.noesis_normalization_preview)
                snapshot.second.forEach { (rule, value) ->
                    switches.getValue(rule).apply {
                        isChecked = value.value
                        if (id != null) {
                            setSummary(
                                if (value.isOverridden) {
                                    R.string.noesis_normalization_overridden
                                } else {
                                    R.string.noesis_normalization_inherited
                                },
                            )
                        }
                        isEnabled = true
                    }
                    resets[rule]?.apply {
                        isVisible = value.isOverridden
                        isEnabled = value.isOverridden
                    }
                }
                resetAll?.isEnabled = snapshot.second.values.any { it.isOverridden }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.e(error, "Unable to update Noesis normalization preferences")
                scope.setTitle(R.string.noesis_normalization_error)
                // Keep stale controls disabled rather than allowing edits to an uncertain state.
            } finally {
                busy = false
            }
        }
    }

    companion object {
        const val ARG_DECK_ID = "noesis_normalization_deck_id"

        fun argumentsForDeck(deckId: DeckId): Bundle = Bundle().apply { putLong(ARG_DECK_ID, deckId) }
    }
}

private val AnswerNormalizationRule.preferenceKey: Int
    get() =
        when (this) {
            AnswerNormalizationRule.ENABLED -> R.string.noesis_norm_enabled_key
            AnswerNormalizationRule.CANONICAL_UNICODE -> R.string.noesis_norm_canonical_unicode_key
            AnswerNormalizationRule.COMPATIBILITY_UNICODE -> R.string.noesis_norm_compatibility_unicode_key
            AnswerNormalizationRule.IGNORE_CASE -> R.string.noesis_norm_ignore_case_key
            AnswerNormalizationRule.TRIM_WHITESPACE -> R.string.noesis_norm_trim_whitespace_key
            AnswerNormalizationRule.COLLAPSE_WHITESPACE -> R.string.noesis_norm_collapse_whitespace_key
            AnswerNormalizationRule.IGNORE_WHITESPACE -> R.string.noesis_norm_ignore_whitespace_key
            AnswerNormalizationRule.IGNORE_DIACRITICS -> R.string.noesis_norm_ignore_diacritics_key
            AnswerNormalizationRule.IGNORE_PUNCTUATION -> R.string.noesis_norm_ignore_punctuation_key
            AnswerNormalizationRule.NORMALIZE_QUOTES -> R.string.noesis_norm_normalize_quotes_key
            AnswerNormalizationRule.NORMALIZE_DASHES -> R.string.noesis_norm_normalize_dashes_key
            AnswerNormalizationRule.HYPHENS_AS_SPACES -> R.string.noesis_norm_hyphens_as_spaces_key
            AnswerNormalizationRule.IGNORE_WORD_ORDER -> R.string.noesis_norm_ignore_word_order_key
        }
