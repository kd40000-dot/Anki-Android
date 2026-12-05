// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.ichi2.anki.noesis.AnswerNormalizationRule as Rule

class AnswerNormalizerTest {
    private fun normalizer(vararg rules: Rule) = AnswerNormalizer(rules.toSet())

    @Test
    fun vietnameseExample() {
        val n = normalizer(Rule.IGNORE_CASE, Rule.IGNORE_PUNCTUATION, Rule.TRIM_WHITESPACE)
        assertTrue(n.compare("nguy hiểm.", "Nguy hiểm-").correct)
        assertFalse(n.compare("nguy hiểm.", "Nguy hiể-").correct)
        assertFalse(n.compare("nguy hiểm.", "Nguy hiem-").correct)
    }

    @Test
    fun unicodeRulesAreIndependent() {
        assertFalse(normalizer().compare("é", "e\u0301").correct)
        assertTrue(normalizer(Rule.CANONICAL_UNICODE).compare("é", "e\u0301").correct)
        assertFalse(normalizer(Rule.CANONICAL_UNICODE).compare("ﬁ", "fi").correct)
        assertTrue(normalizer(Rule.COMPATIBILITY_UNICODE).compare("ﬁ", "fi").correct)
    }

    @Test
    fun diacriticsAndBarredD() {
        assertTrue(normalizer(Rule.IGNORE_DIACRITICS).compare("điện", "dien").correct)
        assertFalse(normalizer(Rule.IGNORE_CASE).compare("điện", "dien").correct)
        assertTrue(normalizer().compare("は", "ば", combining = false).correct)
        assertFalse(normalizer().compare("đ", "d", combining = false).correct)
    }

    @Test
    fun whitespaceRulesAreIndependent() {
        assertEquals("  a b  ", normalizer(Rule.COLLAPSE_WHITESPACE).normalize("  a\t\u00a0b  "))
        assertEquals("a  b", normalizer(Rule.TRIM_WHITESPACE).normalize("\u00a0a  b\u2003"))
        assertTrue(normalizer(Rule.IGNORE_WHITESPACE).compare("a b", "ab").correct)
        assertFalse(normalizer(Rule.TRIM_WHITESPACE).compare("a b", "ab").correct)
    }

    @Test
    fun punctuationDoesNotRemoveMathematicalSymbols() {
        val n = normalizer(Rule.IGNORE_PUNCTUATION)
        assertTrue(n.compare("Hello!", "Hello.").correct)
        assertFalse(n.compare("x+y", "xy").correct)
        assertFalse(n.compare("x−y", "xy").correct)
        assertFalse(n.compare("a😀", "a").correct)
    }

    @Test
    fun quotesDashesHyphens() {
        assertTrue(normalizer(Rule.NORMALIZE_QUOTES).compare("“hello”", "\"hello\"").correct)
        assertTrue(normalizer(Rule.NORMALIZE_DASHES).compare("a—b", "a-b").correct)
        assertTrue(normalizer(Rule.HYPHENS_AS_SPACES, Rule.IGNORE_PUNCTUATION).compare("cô-ấy", "cô ấy").correct)
        assertFalse(normalizer(Rule.NORMALIZE_DASHES).compare("a−b", "a-b").correct)
    }

    @Test
    fun wordOrderPreservesMultiplicity() {
        val n = normalizer(Rule.IGNORE_WORD_ORDER)
        assertTrue(n.compare("one two one", "two one one").correct)
        assertFalse(n.compare("one two one", "one two").correct)
        assertFalse(n.compare("adb devices -l", "adb devices").correct)
    }

    @Test
    fun emptyNormalizedAnswersNeverMatch() {
        val n = normalizer(Rule.IGNORE_PUNCTUATION, Rule.IGNORE_WHITESPACE)
        assertFalse(n.compare(".", "-").correct)
        assertFalse(n.compare(" ", "").correct)
        assertFalse(n.compare("adb devices -l", "adb devices").correct)
    }
}
