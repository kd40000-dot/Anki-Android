// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import java.text.Normalizer
import java.util.Locale
import com.ichi2.anki.noesis.AnswerNormalizationRule as Rule

/** Pure text transformation, separate from rendering and scheduling. */
internal class AnswerNormalizer(
    private val rules: Set<Rule>,
) {
    fun normalize(
        text: String,
        combining: Boolean = true,
    ): String {
        var result = text
        // Explicit compatibility equivalence takes precedence over canonical equivalence.
        if (Rule.COMPATIBILITY_UNICODE in rules || !combining) {
            result = Normalizer.normalize(result, Normalizer.Form.NFKC)
        } else if (Rule.CANONICAL_UNICODE in rules) {
            result = Normalizer.normalize(result, Normalizer.Form.NFC)
        }
        if (Rule.IGNORE_CASE in rules) {
            result = result.lowercase(Locale.ROOT)
        }
        // Preserve the template's existing nc: modifier when custom normalization is enabled.
        if (Rule.IGNORE_DIACRITICS in rules || !combining) {
            result =
                Normalizer
                    .normalize(result, if (combining) Normalizer.Form.NFD else Normalizer.Form.NFKD)
                    .mapCodePoints { cp -> if (isMark(cp)) null else cp }
            if (Rule.IGNORE_DIACRITICS in rules) {
                // Vietnamese barred d is not decomposed by Unicode normalization.
                result = result.replace('đ', 'd').replace('Đ', 'D')
            }
        }
        if (Rule.NORMALIZE_QUOTES in rules) {
            result =
                result.mapCodePoints { cp ->
                    when (cp) {
                        0x2018, 0x2019, 0x201A, 0x201B, 0xFF07 -> 0x27
                        0x201C, 0x201D, 0x201E, 0x201F, 0x00AB, 0x00BB, 0xFF02 -> 0x22
                        else -> cp
                    }
                }
        }
        if (Rule.NORMALIZE_DASHES in rules) {
            result = result.mapCodePoints { cp -> if (Character.getType(cp) == Character.DASH_PUNCTUATION.toInt()) 0x2D else cp }
        }
        if (Rule.HYPHENS_AS_SPACES in rules) {
            result = result.mapCodePoints { cp -> if (cp in HYPHENS) 0x20 else cp }
        }
        if (Rule.IGNORE_PUNCTUATION in rules) {
            result = result.mapCodePoints { cp -> if (isPunctuation(cp)) null else cp }
        }

        // Sorting uses whole tokens, preserving multiplicity. Sort before removing whitespace.
        if (Rule.IGNORE_WORD_ORDER in rules) {
            result =
                WHITESPACE
                    .split(result)
                    .filter(String::isNotEmpty)
                    .sorted()
                    .joinToString(" ")
        }
        if (Rule.IGNORE_WHITESPACE in rules) {
            result = WHITESPACE.replace(result, "")
        } else {
            if (Rule.TRIM_WHITESPACE in rules) {
                result = EDGE_WHITESPACE.replace(result, "")
            }
            if (Rule.COLLAPSE_WHITESPACE in rules) {
                result =
                    WHITESPACE.replace(result) { match ->
                        if (match.range.first > 0 && match.range.last < result.lastIndex) " " else match.value
                    }
            }
        }
        // Case conversion may have introduced combining characters.
        if (Rule.COMPATIBILITY_UNICODE in rules) {
            result = Normalizer.normalize(result, Normalizer.Form.NFKC)
        } else if (Rule.CANONICAL_UNICODE in rules) {
            result = Normalizer.normalize(result, Normalizer.Form.NFC)
        }
        return result
    }

    fun compare(
        expected: String,
        provided: String,
        combining: Boolean = true,
    ): NormalizedAnswerComparison {
        val normalizedExpected = normalize(expected, combining)
        val normalizedProvided = normalize(provided, combining)
        return NormalizedAnswerComparison(
            expected = normalizedExpected,
            provided = normalizedProvided,
            correct = !WHITESPACE.replace(normalizedExpected, "").isEmpty() && normalizedExpected == normalizedProvided,
        )
    }

    /** Project only when the tracked transformation reproduces the authoritative normalized string. */
    fun project(
        text: String,
        normalized: String,
        combining: Boolean,
    ): ProjectedAnswer? {
        val localRules = rules - setOf(Rule.TRIM_WHITESPACE, Rule.COLLAPSE_WHITESPACE, Rule.IGNORE_WHITESPACE, Rule.IGNORE_WORD_ORDER)
        return projectNormalizedAnswer(text, normalized, AnswerNormalizer(localRules), rules, combining)
    }

    companion object {
        private const val SPACE = "[\\p{javaWhitespace}\\p{Z}\\u0085]"
        private val WHITESPACE = Regex("$SPACE+")
        private val EDGE_WHITESPACE = Regex("^$SPACE+|$SPACE+$")
        private val HYPHENS = setOf(0x2D, 0x2010, 0x2011, 0xFE63, 0xFF0D)

        private fun isMark(cp: Int): Boolean =
            when (Character.getType(cp)) {
                Character.NON_SPACING_MARK.toInt(),
                Character.COMBINING_SPACING_MARK.toInt(),
                Character.ENCLOSING_MARK.toInt(),
                -> true
                else -> false
            }

        private fun isPunctuation(cp: Int): Boolean =
            when (Character.getType(cp)) {
                Character.CONNECTOR_PUNCTUATION.toInt(),
                Character.DASH_PUNCTUATION.toInt(),
                Character.START_PUNCTUATION.toInt(),
                Character.END_PUNCTUATION.toInt(),
                Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
                Character.FINAL_QUOTE_PUNCTUATION.toInt(),
                Character.OTHER_PUNCTUATION.toInt(),
                -> true
                else -> false
            }

        private inline fun String.mapCodePoints(transform: (Int) -> Int?): String =
            buildString {
                var index = 0
                while (index < this@mapCodePoints.length) {
                    val cp = this@mapCodePoints.codePointAt(index)
                    transform(cp)?.let { appendCodePoint(it) }
                    index += Character.charCount(cp)
                }
            }
    }
}

internal data class NormalizedAnswerComparison(
    val expected: String,
    val provided: String,
    val correct: Boolean,
)
