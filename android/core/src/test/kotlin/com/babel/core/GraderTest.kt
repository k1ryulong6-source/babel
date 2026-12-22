package com.babel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraderTest {
    private fun q(t: QType, vararg a: String, needs: List<Pattern> = emptyList(), errs: List<Pattern> = emptyList(), blanks: Int = 1) =
        Question("x", t, "", answers = a.toList(), needs = needs, errors = errs, blanks = blanks)
    private fun ok(q: Question, text: String, lang: String) = Grader.grade(q, Answer(text = text), lang).ok

    @Test fun punctuationCaseAndWidthDontCount() {
        assertEquals(true, ok(q(QType.Fill, "¿Cómo está?"), "cómo está", "es"))
        assertEquals(true, ok(q(QType.Translate, "I don't know."), "I do not know", "en"))
        assertEquals(true, ok(q(QType.Translate, "It's cold."), "it’s cold!", "en"))
        assertEquals(true, ok(q(QType.Fill, "ＣＤを聞く"), "CDを聞く。", "ja"))
    }

    @Test fun accentsCountButAreCalledClose() {
        val v = Grader.grade(q(QType.Fill, "habló"), Answer(text = "hablo"), "es")
        assertEquals(false, v.ok); assertTrue(v.close); assertEquals("habló", v.nearest)
    }

    @Test fun dictationWantsTheWordsHeard() = assertEquals(false, ok(q(QType.Dictation, "I don't know."), "I do not know", "en"))

    @Test fun kanjiOrKanaWithFurigana() {
        val x = q(QType.Translate, "鞄（かばん）を買（か）います")
        assertEquals(true, ok(x, "鞄を買います", "ja")); assertEquals(true, ok(x, "かばんをかいます", "ja"))
    }

    @Test fun severalBlanks() {
        val x = q(QType.Fill, "had / went", blanks = 2)
        assertEquals(true, Grader.grade(x, Answer(blanks = listOf("had", "went")), "en").ok)
        assertFalse(Answer(blanks = listOf("had", "")).given(x))
    }

    @Test fun ownSentencePassesOnPointsUnlessAKnownMistake() {
        val x = q(QType.Translate, "Tengo que estudiar.", needs = listOf(Pattern("\\btengo que\\b", "tener que")), errs = listOf(Pattern("estudio", "动词用原形")))
        assertEquals(true, ok(x, "Hoy tengo que estudiar mucho", "es"))
        val bad = Grader.grade(x, Answer(text = "Tengo que estudio"), "es")
        assertEquals(false, bad.ok); assertEquals("动词用原形", bad.hint)
    }

    @Test fun openAnswerWithNothingToCheckIsLeftToTheLearner() = assertNull(ok(q(QType.Free), "Hola", "es"))

    @Test fun patternEdgesKnowAccentsAndUnreadableOnesPass() {
        assertTrue(Pattern("\\bestá\\b", "").met("Él está aquí"))
        assertFalse(Pattern("\\besta\\b", "").met("está"))
        assertTrue(Pattern("(", "").met("anything")); assertFalse(Pattern("(", "").hit("anything"))
        assertFalse(Pattern("^\\s*[A-Z]", "大写").met("lina"))
    }
}
