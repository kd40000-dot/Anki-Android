// SPDX-License-Identifier: GPL-3.0-or-later

package com.ichi2.anki.previewer

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ichi2.anki.libanki.Card
import com.ichi2.anki.noesis.AnswerNormalizationRule
import com.ichi2.anki.noesis.answerNormalizationSettings
import com.ichi2.testutils.JvmTest
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.not
import org.junit.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.runner.RunWith
import kotlin.test.assertNotNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class TypeAnswerTest : JvmTest() {
    /** [Issue #20575](https://github.com/ankidroid/Anki-Android/issues/20575) */
    @Test
    fun `answerFilter escapes Regex`() =
        runTest {
            val card = addBasicWithTypingNote("List directory contents.", "$ ls").firstCard()

            val typeAnswer = TypeAnswer.createInstance(card)

            val result = assertDoesNotThrow { typeAnswer.answerFilter("") }
            assertThat(result, containsString("$ ls"))
            assertThat(result, not(containsString("[[type:Back]]")))
        }

    @Test
    fun `chained modifiers are parsed`() =
        runTest {
            val card = addClozeNote("{{c1::hello}} world").firstCard()

            val typeAnswer = TypeAnswer.getInstance(card, "[[type:cloze:nc:Text]]")

            assertNotNull(typeAnswer, "chained 'cloze' and 'nc' modifiers")
            assertThat(typeAnswer.expectedAnswer, equalTo("hello"))
        }

    /** [Issue #10352](https://github.com/ankidroid/Anki-Android/issues/10352) */
    @Test
    fun `noSuggest is false when nosuggest modifier is absent`() =
        runTest {
            val card = addBasicWithTypingNote("front", "back").firstCard()
            val typeAnswer = requireNotNull(TypeAnswer.getInstance(card, "[[type:Back]]"))
            assertThat(typeAnswer.noSuggest, equalTo(false))
        }

    @Test
    fun `noSuggest is true when nosuggest modifier is present`() =
        runTest {
            val card = addBasicWithTypingNote("front", "back").firstCard()
            val typeAnswer = requireNotNull(TypeAnswer.getInstance(card, "[[type:nosuggest:Back]]"))
            assertThat(typeAnswer.noSuggest, equalTo(true))
        }

    @Test
    fun `nosuggest composes with nc modifier`() =
        runTest {
            val card = addBasicWithTypingNote("front", "back").firstCard()
            val typeAnswer = requireNotNull(TypeAnswer.getInstance(card, "[[type:nosuggest:nc:Back]]"))
            assertThat(typeAnswer.noSuggest, equalTo(true))
        }

    @Test
    fun `new reviewer honors global and deck opt in`() =
        runTest {
            val card = addBasicWithTypingNote("dangerous", "nguy hiểm.").firstCard()
            val settings = col.answerNormalizationSettings()
            settings.setGlobal(AnswerNormalizationRule.ENABLED, true)
            settings.setGlobal(AnswerNormalizationRule.IGNORE_CASE, true)
            settings.setGlobal(AnswerNormalizationRule.IGNORE_PUNCTUATION, true)
            val typed = TypeAnswer.createInstance(card)
            val correct = typed.answerFilter("Nguy hiểm-")
            assertTrue("class=typeGood" in correct)
            assertFalse("class=typeBad" in correct)
            assertFalse("class=typeMissed" in correct)
            val missing = typed.answerFilter("Nguy hiể-")
            assertTrue("class=typeBad" in missing || "class=typeMissed" in missing)
            settings.setDeckOverride(AnswerNormalizationRule.ENABLED, card.currentDeckId(), false)
            val disabled = typed.answerFilter("Nguy hiểm-")
            assertTrue("class=typeBad" in disabled || "class=typeMissed" in disabled)
        }

    companion object {
        suspend fun TypeAnswer.Companion.createInstance(card: Card) = requireNotNull(TypeAnswer.getInstance(card, VALID_CARD_TEXT))

        const val VALID_CARD_TEXT = """<style>.card {
    font-family: arial;
    font-size: 20px;
    line-height: 1.5;
    text-align: center;
    color: black;
    background-color: white;
}
</style>List directory contents.

<hr id=answer>

[[type:Back]]"""
    }
}
