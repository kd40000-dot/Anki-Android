// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.RobolectricTest
import com.ichi2.anki.libanki.Card
import com.ichi2.anki.noesis.AnswerNormalizationRule.ENABLED
import com.ichi2.anki.noesis.AnswerNormalizationRule.IGNORE_CASE
import com.ichi2.anki.noesis.AnswerNormalizationRule.TRIM_WHITESPACE
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class InheritedBooleanSettingsTest : RobolectricTest() {
    @Test
    fun `new collections and decks are opt in`() {
        val deck = addDeck("Language")
        val settings = col.answerNormalizationSettings()
        assertFalse(settings.global(ENABLED))
        assertEquals(EffectiveBooleanSetting(false, false), settings.forDeck(ENABLED, deck))
    }

    @Test
    fun `global changes propagate only to inherited rules`() {
        val a = addDeck("Language A")
        val b = addDeck("Language B")
        val settings = col.answerNormalizationSettings()
        assertEquals(col.decks.getLegacy(a)!!.conf, col.decks.getLegacy(b)!!.conf)
        settings.setDeckOverride(IGNORE_CASE, a, false)
        settings.setGlobal(IGNORE_CASE, true)
        assertEquals(EffectiveBooleanSetting(false, true), settings.forDeck(IGNORE_CASE, a))
        assertEquals(EffectiveBooleanSetting(true, false), settings.forDeck(IGNORE_CASE, b))
        assertEquals(col.decks.getLegacy(a)!!.conf, col.decks.getLegacy(b)!!.conf)
    }

    @Test
    fun `matching the global value does not erase the override`() {
        val deck = addDeck("Language")
        val settings = col.answerNormalizationSettings()
        settings.setGlobal(IGNORE_CASE, true)
        settings.setDeckOverride(IGNORE_CASE, deck, false)
        settings.setDeckOverride(IGNORE_CASE, deck, true)
        settings.setGlobal(IGNORE_CASE, false)
        assertEquals(EffectiveBooleanSetting(true, true), settings.forDeck(IGNORE_CASE, deck))
        settings.resetDeckOverride(IGNORE_CASE, deck)
        assertEquals(EffectiveBooleanSetting(false, false), settings.forDeck(IGNORE_CASE, deck))
    }

    @Test
    fun `reset all is independent of other decks and global defaults`() {
        val a = addDeck("Language A")
        val b = addDeck("Language B")
        val settings = col.answerNormalizationSettings()
        settings.setGlobal(IGNORE_CASE, true)
        settings.setDeckOverride(IGNORE_CASE, a, false)
        settings.setDeckOverride(TRIM_WHITESPACE, a, true)
        settings.setDeckOverride(TRIM_WHITESPACE, b, true)
        settings.resetAllDeckOverrides(a)
        assertEquals(EffectiveBooleanSetting(true, false), settings.forDeck(IGNORE_CASE, a))
        assertEquals(EffectiveBooleanSetting(false, false), settings.forDeck(TRIM_WHITESPACE, a))
        assertEquals(EffectiveBooleanSetting(true, true), settings.forDeck(TRIM_WHITESPACE, b))
        assertTrue(settings.global(IGNORE_CASE))
    }

    @Test
    fun `parent overrides do not affect child decks`() {
        val parent = addDeck("Language")
        val child = addDeck("Language::Vocabulary")
        val settings = col.answerNormalizationSettings()
        settings.setDeckOverride(IGNORE_CASE, parent, true)
        assertEquals(EffectiveBooleanSetting(false, false), settings.forDeck(IGNORE_CASE, child))
    }

    @Test
    fun `backend round trip preserves settings and deck identity on rename`() {
        val deck = addDeck("Before")
        val settings = col.answerNormalizationSettings()
        settings.setGlobal(IGNORE_CASE, true)
        settings.setDeckOverride(TRIM_WHITESPACE, deck, true)
        col.decks.rename(deck, "After")
        val reread = col.answerNormalizationSettings()
        assertTrue(reread.global(IGNORE_CASE))
        assertEquals(EffectiveBooleanSetting(true, true), reread.forDeck(TRIM_WHITESPACE, deck))
        assertEquals("After", col.decks.name(deck))
    }

    @Test
    fun `deleted decks do not leak settings into a replacement`() {
        val deck = addDeck("Before")
        val settings = col.answerNormalizationSettings()
        settings.setDeckOverride(IGNORE_CASE, deck, true)
        col.decks.remove(listOf(deck))
        assertEquals(EffectiveBooleanSetting(false, false), settings.forDeck(IGNORE_CASE, deck))
        assertFailsWith<IllegalArgumentException> { settings.setDeckOverride(IGNORE_CASE, deck, true) }
        val replacement = addDeck("After")
        assertEquals(EffectiveBooleanSetting(false, false), settings.forDeck(IGNORE_CASE, replacement))
    }

    @Test
    fun `card resolution uses its home deck in filtered review`() {
        val home = addDeck("Language")
        val filtered = addDynamicDeck("Filtered")
        val settings = col.answerNormalizationSettings()
        settings.setDeckOverride(IGNORE_CASE, home, true)
        val card = Card(col).apply {
            did = filtered
            oDid = home
        }
        assertEquals(EffectiveBooleanSetting(true, true), settings.forCard(IGNORE_CASE, card))
        assertFailsWith<IllegalArgumentException> { settings.setDeckOverride(IGNORE_CASE, filtered, true) }
        card.did = home
        card.oDid = 0
        assertEquals(EffectiveBooleanSetting(true, true), settings.forCard(IGNORE_CASE, card))
    }

    @Test
    fun `reset global restores default without clearing explicit override`() {
        val deck = addDeck("Language")
        val settings = col.answerNormalizationSettings()
        settings.setGlobal(IGNORE_CASE, true)
        settings.setDeckOverride(IGNORE_CASE, deck, true)
        settings.resetGlobal(IGNORE_CASE)
        assertFalse(settings.global(IGNORE_CASE))
        assertEquals(EffectiveBooleanSetting(true, true), settings.forDeck(IGNORE_CASE, deck))
    }
}
