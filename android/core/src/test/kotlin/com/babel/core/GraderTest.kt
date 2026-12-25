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

    private val kana = Kana { mapOf("私" to "わたし わたくし", "学生" to "がくせい", "食" to "た く", "橋" to "はし", "箸" to "はし", "十一" to "じゅういち", "時" to "とき じ")[it]?.split(' ').orEmpty() }
    private fun ja(answer: String, text: String, type: QType = QType.Rewrite, ask: String = "") =
        Grader.grade(Question("x", type, ask, answers = listOf(answer)), Answer(text = text), "ja", kana).ok

    @Test fun kanjiOrKanaIsTheKeyboardsChoice() {
        assertEquals(true, ja("私は学生です。", "わたしは学生です")); assertEquals(true, ja("わたしはがくせいです。", "私は学生です"))
        assertEquals(true, ja("十一時に食べる", "11時にたべる")); assertEquals(true, ja("11時に食べる", "じゅういちじに食べる"))
        assertEquals(false, ja("橋を渡る", "箸を渡る"))                    // two words that only sound alike
        assertEquals(false, ja("私は学生です。", "わたしはがくせだ"))
        assertEquals(false, ja("学生", "がくせい", QType.Fill, "___（填入 2 个汉字）")); assertEquals(false, ja("がくせい", "学生", QType.Fill, "写出「学生」的读音"))
    }

    @Test fun englishShortFormsNumbersAndSpelling() {
        fun en(answer: String, text: String, type: QType = QType.Translate, ask: String = "") = Grader.grade(Question("x", type, ask, answers = listOf(answer)), Answer(text = text), "en").ok
        assertEquals(true, en("I would like some tea.", "I'd like some tea")); assertEquals(true, en("She'd already left.", "She had already left."))
        assertEquals(true, en("It's been raining.", "It has been raining")); assertEquals(true, en("This is Grace's umbrella.", "this is Grace’s umbrella"))
        assertEquals(true, en("The train's just left.", "The train has just left.")); assertEquals(true, en("Let's go.", "Let us go"))
        assertEquals(true, en("We'll wait fifteen minutes.", "We will wait 15 minutes")); assertEquals(true, en("I'm thirty-two.", "I am 32."))
        assertEquals(true, en("Meet me at 3 p.m.", "Meet me at 3pm")); assertEquals(true, en("My favorite color is gray.", "My favourite colour is grey."))
        assertEquals(false, en("It's four o'clock.", "It's for o'clock")); assertEquals(false, en("I'd go.", "I'll go."))
        assertEquals(false, en("fifteen", "15", QType.Fill)); assertEquals(false, en("don't", "do not", QType.Fill, "写出 do not 的缩写"))
        assertEquals(false, en("My favorite color", "My favourite colour", QType.Rewrite, "把这句改成美式拼写"))
        assertEquals(true, Grader.grade(q(QType.Rewrite, "Tengo treinta y cinco años."), Answer(text = "tengo 35 años"), "es").ok)
    }
}
