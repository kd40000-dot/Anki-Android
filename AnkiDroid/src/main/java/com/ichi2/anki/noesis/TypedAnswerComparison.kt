// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import com.ichi2.anki.libanki.Collection
import com.ichi2.anki.libanki.DeckId
import org.jsoup.parser.Parser

/** Read a single snapshot for the card's home deck. Disabled means exact upstream behavior. */
internal fun Collection.answerNormalizer(deckId: DeckId): AnswerNormalizer? {
    val settings = answerNormalizationSettings().snapshot(AnswerNormalizationRule.entries, deckId)
    if (settings.getValue(AnswerNormalizationRule.ENABLED).value.not()) return null
    return AnswerNormalizer(settings.filterValues { it.value }.keys)
}

/**
 * Use the backend's blank-input rendering to recover its cleaned expected text.
 * This retains upstream HTML, media, entity and cloze handling without a second HTML stripper.
 * Never interpret learner input as HTML.
 */
internal fun compareTypedAnswer(
    expected: String,
    provided: String,
    combining: Boolean,
    normalizer: AnswerNormalizer?,
    nativeCompare: (String, String, Boolean) -> String,
): String {
    if (normalizer == null || provided.isEmpty()) return nativeCompare(expected, provided, combining)

    val reveal = nativeCompare(expected, "", combining)
    val prefix = "<code id=typeans>"
    val suffix = "</code>"
    if (!reveal.startsWith(prefix) || !reveal.endsWith(suffix)) {
        // Fail closed on a changed backend contract: do not mark a custom match correct.
        return incorrectHtml(provided, expected)
    }
    val encoded = reveal.removePrefix(prefix).removeSuffix(suffix)
    if ('<' in encoded || '>' in encoded) return incorrectHtml(provided, expected)
    val expectedText = Parser.unescapeEntities(encoded, false)
    val result = normalizer.compare(expectedText, provided, combining)

    if (result.correct) {
        val expectedHtml = good(expectedText)
        return if (provided == expectedText) {
            "$prefix$expectedHtml$suffix"
        } else {
            "$prefix${good(provided)}$ARROW$expectedHtml$suffix"
        }
    }

    // Prefer the exact upstream diff if no normalization changed either side.
    if (result.expected == expectedText && result.provided == provided) {
        val native = nativeCompare(expected, provided, combining)
        if ("class=typeBad" in native || "class=typeMissed" in native) return native
    }
    val projectedProvided = normalizer.project(provided, result.provided, combining)
    val projectedExpected = normalizer.project(expectedText, result.expected, combining)
    if (projectedProvided != null && projectedExpected != null) {
        val mismatch = projectedMismatch(projectedProvided, projectedExpected, ::escape)
        if (mismatch != null) return "$prefix${mismatch.provided}$ARROW${mismatch.expected}$suffix"
    }

    // Rare context-sensitive transformations or very large inputs may not admit a safe
    // projection. Preserve native diagnostics where they still show a mismatch.
    val native = nativeCompare(expected, provided, combining)
    if ("class=typeBad" in native || "class=typeMissed" in native) return native
    return incorrectHtml(provided, expectedText)
}

private const val ARROW = "<br><span id=typearrow>&darr;</span><br>"

private fun good(text: String): String = "<span class=typeGood>${escape(text)}</span>"

private fun incorrectHtml(
    provided: String,
    expected: String,
): String =
    "<code id=typeans><span class=typeBad>${escape(provided)}</span>$ARROW" +
        "<span class=typeMissed>${escape(expected)}</span></code>"

private fun escape(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
