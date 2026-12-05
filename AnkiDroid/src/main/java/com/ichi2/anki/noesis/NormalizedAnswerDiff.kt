// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.noesis

import java.text.BreakIterator
import java.util.Locale
import com.ichi2.anki.noesis.AnswerNormalizationRule as Rule

/** Each normalized code point retains its original grapheme index (-1 for synthetic separators). */
internal data class ProjectedPoint(
    val value: Int,
    val source: Int,
)

internal data class ProjectedAnswer(
    val original: List<String>,
    val points: List<ProjectedPoint>,
)

private fun ProjectedPoint.isSpace(): Boolean =
    Character.isWhitespace(value) || Character.isSpaceChar(value) || value == 0x85

private fun List<ProjectedPoint>.plainText(): String =
    buildString {
        for (point in this@plainText) {
            appendCodePoint(point.value)
        }
    }

/**
 * Track local transformations, whitespace and token sorting. The authoritative whole-string
 * normalization is checked before using the projection (context-sensitive case mappings and
 * composition across removed characters can otherwise produce different results).
 */
internal fun projectNormalizedAnswer(
    text: String,
    normalized: String,
    local: AnswerNormalizer,
    rules: Set<Rule>,
    combining: Boolean,
): ProjectedAnswer? {
    val original = mutableListOf<String>()
    val raw = mutableListOf<ProjectedPoint>()
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(text)
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        val grapheme = text.substring(start, end)
        val piece = local.normalize(grapheme, combining)
        var index = 0
        while (index < piece.length) {
            val value = piece.codePointAt(index)
            raw.add(ProjectedPoint(value, original.size))
            index += Character.charCount(value)
        }
        original.add(grapheme)
        start = end
        end = iterator.next()
    }

    var points: List<ProjectedPoint> = raw
    if (Rule.IGNORE_WORD_ORDER in rules) {
        val tokens = mutableListOf<List<ProjectedPoint>>()
        var token = mutableListOf<ProjectedPoint>()
        for (point in points) {
            if (point.isSpace()) {
                if (token.isNotEmpty()) tokens.add(token)
                token = mutableListOf()
            } else {
                token.add(point)
            }
        }
        if (token.isNotEmpty()) tokens.add(token)
        points =
            buildList {
                tokens.sortedBy { it.plainText() }.forEachIndexed { index, word ->
                    if (index != 0) add(ProjectedPoint(32, -1))
                    addAll(word)
                }
            }
    }
    if (Rule.IGNORE_WHITESPACE in rules) {
        points = points.filterNot { it.isSpace() }
    } else {
        if (Rule.TRIM_WHITESPACE in rules) {
            points = points.dropWhile { it.isSpace() }.dropLastWhile { it.isSpace() }
        }
        if (Rule.COLLAPSE_WHITESPACE in rules) {
            val before = points
            points =
                buildList {
                    var i = 0
                    while (i < before.size) {
                        if (!before[i].isSpace()) {
                            add(before[i++])
                            continue
                        }
                        val first = i
                        while (i < before.size && before[i].isSpace()) i++
                        if (first > 0 && i < before.size) {
                            add(ProjectedPoint(32, before[first].source))
                        } else {
                            addAll(before.subList(first, i))
                        }
                    }
                }
        }
    }
    return if (points.plainText() == normalized) ProjectedAnswer(original, points) else null
}

/** Native color classes, aligned over normalized code points, projected back onto original text. */
internal data class ProjectedMismatch(
    val provided: String,
    val expected: String,
)

internal fun projectedMismatch(
    provided: ProjectedAnswer,
    expected: ProjectedAnswer,
    escape: (String) -> String,
): ProjectedMismatch? {
    val a = provided.points
    val b = expected.points
    // Bound the quadratic alignment; unusually long answers use the native diagnostic fallback.
    if ((a.size.toLong() + 1) * (b.size.toLong() + 1) > 1_000_000L) return null
    if (a.isEmpty() && b.isEmpty()) return null
    val width = b.size + 1
    val lcs = IntArray((a.size + 1) * width)
    for (i in a.indices.reversed()) {
        for (j in b.indices.reversed()) {
            lcs[i * width + j] =
                if (a[i].value == b[j].value) {
                    1 + lcs[(i + 1) * width + j + 1]
                } else {
                    maxOf(lcs[(i + 1) * width + j], lcs[i * width + j + 1])
                }
        }
    }
    val wrong = BooleanArray(provided.original.size)
    val missing = BooleanArray(expected.original.size)
    var i = 0
    var j = 0
    while (i < a.size || j < b.size) {
        if (i < a.size && j < b.size && a[i].value == b[j].value) {
            i++
            j++
        } else if (i < a.size && (j == b.size || lcs[(i + 1) * width + j] >= lcs[i * width + j + 1])) {
            if (a[i].source >= 0) wrong[a[i].source] = true
            i++
        } else {
            if (b[j].source >= 0) missing[b[j].source] = true
            j++
        }
    }
    if (!wrong.any { it } && !missing.any { it }) return null
    return ProjectedMismatch(
        provided = colored(provided.original, wrong, "typeBad", escape),
        expected = colored(expected.original, missing, "typeMissed", escape),
    )
}

private fun colored(
    original: List<String>,
    errors: BooleanArray,
    errorClass: String,
    escape: (String) -> String,
): String =
    buildString {
        var index = 0
        while (index < original.size) {
            val error = errors[index]
            val css = if (error) errorClass else "typeGood"
            append("<span class=").append(css).append(">")
            do {
                append(escape(original[index++]))
            } while (index < original.size && errors[index] == error)
            append("</span>")
        }
    }
