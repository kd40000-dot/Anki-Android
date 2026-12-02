package com.ichi2.anki.cardviewer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeAnswerCompleteMatchTest {
    @Test
    fun fullyCorrectAnswerHasOnlyTypeGood() {
        assertTrue(TypeAnswer(true, false).comparisonIsFullyCorrect(
            "<code id=typeans><span class=typeGood>adb devices -l</span></code>",
        ))
    }

    @Test
    fun missingSuffixMustNotCountAsCorrect() {
        assertFalse(TypeAnswer(true, false).comparisonIsFullyCorrect(
            "<code id=typeans><span class=typeGood>adb devices</span>" +
                "<span class=typeMissed> -l</span></code>",
        ))
    }

    @Test
    fun incorrectCharactersMustNotCountAsCorrect() {
        assertFalse(TypeAnswer(true, false).comparisonIsFullyCorrect(
            "<code id=typeans><span class=\"typeGood\">adb devices</span>" +
                "<span class=\"typeBad\">--</span></code>",
        ))
    }

    @Test
    fun noTypedComparisonIsNotCorrect() {
        assertFalse(TypeAnswer(true, false).comparisonIsFullyCorrect("<code id=typeans></code>"))
    }
}
