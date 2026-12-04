// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.preferences

import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.R
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.SingleFragmentActivity
import com.ichi2.anki.libanki.DeckId
import com.ichi2.anki.noesis.AnswerNormalizationRule.IGNORE_CASE
import com.ichi2.anki.noesis.AnswerNormalizationRule.TRIM_WHITESPACE
import com.ichi2.anki.noesis.EffectiveBooleanSetting
import com.ichi2.anki.noesis.answerNormalizationSettings
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class AnswerNormalizationSettingsFragmentTest : RobolectricTest() {
    @Test
    fun `global switch commits to collection configuration`() {
        val fragment = openSettings()
        val row = fragment.caseSwitch
        assertFalse(row.isChecked)
        row.performClick()
        advanceRobolectricLooperUntil { row.isEnabled && row.isChecked }
        assertTrue(col.answerNormalizationSettings().global(IGNORE_CASE))
    }

    @Test
    fun `deck switch reset restores inheritance even when override equals global`() {
        val id = addDeck("Vietnamese")
        col.answerNormalizationSettings().setGlobal(IGNORE_CASE, true)
        val fragment = openSettings(id)
        val row = fragment.caseSwitch
        val reset = requireNotNull(fragment.findPreference<Preference>(row.key + ".reset"))
        assertTrue(row.isChecked)
        assertFalse(reset.isVisible)
        row.performClick()
        advanceRobolectricLooperUntil { row.isEnabled && !row.isChecked }
        assertTrue(reset.isVisible)
        row.performClick()
        advanceRobolectricLooperUntil { row.isEnabled && row.isChecked }
        assertTrue(reset.isVisible)
        assertEquals(EffectiveBooleanSetting(true, true), col.answerNormalizationSettings().forDeck(IGNORE_CASE, id))
        reset.performClick()
        advanceRobolectricLooperUntil { row.isEnabled && !reset.isVisible }
        assertTrue(row.isChecked)
        assertEquals(EffectiveBooleanSetting(true, false), col.answerNormalizationSettings().forDeck(IGNORE_CASE, id))
    }

    @Test
    fun `reset all clears every override without changing global defaults`() {
        val id = addDeck("Physics")
        col.answerNormalizationSettings().apply {
            setGlobal(IGNORE_CASE, true)
            setDeckOverride(IGNORE_CASE, id, false)
            setDeckOverride(TRIM_WHITESPACE, id, true)
        }
        val fragment = openSettings(id)
        val reset = requireNotNull(fragment.findPreference<Preference>("noesis_normalization_reset_all"))
        assertTrue(reset.isEnabled)
        reset.performClick()
        advanceRobolectricLooperUntil { fragment.caseSwitch.isEnabled && !reset.isEnabled }
        assertTrue(fragment.caseSwitch.isChecked)
        assertEquals(EffectiveBooleanSetting(false, false), col.answerNormalizationSettings().forDeck(TRIM_WHITESPACE, id))
        assertTrue(col.answerNormalizationSettings().global(IGNORE_CASE))
    }

    private val AnswerNormalizationSettingsFragment.caseSwitch: SwitchPreferenceCompat
        get() = requireNotNull(findPreference(getString(R.string.noesis_norm_ignore_case_key)))

    private fun openSettings(deckId: DeckId? = null): AnswerNormalizationSettingsFragment {
        val activity =
            startActivityNormallyOpenCollectionWithIntent(
                SingleFragmentActivity::class.java,
                SingleFragmentActivity.getIntent(
                    targetContext,
                    AnswerNormalizationSettingsFragment::class,
                    deckId?.let { AnswerNormalizationSettingsFragment.argumentsForDeck(it) },
                ),
            )
        advanceRobolectricLooper()
        val fragment = activity.fragment as AnswerNormalizationSettingsFragment
        advanceRobolectricLooperUntil { fragment.caseSwitch.isEnabled }
        return fragment
    }
}
