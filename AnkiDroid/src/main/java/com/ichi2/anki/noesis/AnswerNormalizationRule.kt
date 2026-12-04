// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import com.ichi2.anki.libanki.Collection

/**
 * Initial rule catalogue. Custom comparison is opt-in; the reviewer does not yet
 * consume these settings. All optional transformations default to off.
 */
enum class AnswerNormalizationRule(
    override val key: String,
    override val defaultValue: Boolean = false,
) : BooleanSetting {
    ENABLED("enabled"),
    CANONICAL_UNICODE("canonicalUnicode"),
    COMPATIBILITY_UNICODE("compatibilityUnicode"),
    IGNORE_CASE("ignoreCase"),
    TRIM_WHITESPACE("trimWhitespace"),
    COLLAPSE_WHITESPACE("collapseWhitespace"),
    IGNORE_WHITESPACE("ignoreWhitespace"),
    IGNORE_DIACRITICS("ignoreDiacritics"),
    IGNORE_PUNCTUATION("ignorePunctuation"),
    NORMALIZE_QUOTES("normalizeQuotes"),
    NORMALIZE_DASHES("normalizeDashes"),
    HYPHENS_AS_SPACES("hyphensAsSpaces"),
    IGNORE_WORD_ORDER("ignoreWordOrder"),
}

/** A separate namespace allows future settings groups to use the same inheritance logic. */
fun Collection.answerNormalizationSettings(): InheritedBooleanSettings<AnswerNormalizationRule> =
    InheritedBooleanSettings(this, "noesis.answerNormalization.v1")
