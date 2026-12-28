package com.babel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.random.Random

class WordsTest {
    private fun index(vararg w: Pair<String, String>): WordIndex {
        val items = w.sortedBy { it.first }; val cls = w.map { it.second }.distinct()
        val b = ByteArrayOutputStream(); val o = DataOutputStream(b)
        o.writeInt(items.size); o.writeInt(cls.size)
        cls.forEach { o.writeShort(it.length); o.writeBytes(it) }
        items.forEach { o.writeByte(cls.indexOf(it.second)) }
        var n = 0; items.forEach { o.writeInt(n); n += it.first.length }; o.writeInt(n)
        items.forEach { o.writeChars(it.first) }
        return WordIndex(b.toByteArray())
    }

    private val ja = JapaneseText(index("食べる" to "v1", "学校" to "", "行く" to "v5k-s", "高い" to "adj-i", "は" to "", "本" to "", "読む" to "v5m", "勉強" to "vs"))

    @Test fun inflectionsAreUndone() {
        assertEquals("食べる", ja.base("食べませんでした")!!.first)
        assertEquals("行く", ja.base("行って")!!.first)
        assertEquals("高い", ja.base("高くなかった")!!.first)
        assertEquals("読む", ja.base("読んでいる")!!.first)
        assertEquals("勉強", ja.base("勉強しました")!!.first)
        assertEquals(null, ja.base("学校た"))
    }

    @Test fun textIsCutIntoWords() {
        val t = "学校は高い。本を読んだ"
        assertEquals(listOf("学校", "は", "高い", "本", "読む"), ja.words(t).map { it.base }.filter { it != "を" })
        assertTrue(ja.words(t).zipWithNext().all { (a, b) -> a.end <= b.start })
    }

    @Test fun japanesePhrasesEndWhereTheVerbEnds() {
        val f = PhraseFinder(listOf(PhraseDef("腹が", "腹が立つ", "腹が立つ", "生气", true, false)))
        val t = "本当に腹が立ったのでやめた"
        assertEquals("腹が立った", f.japanese(t).single().let { t.substring(it.start, it.end) })
    }

    @Test fun latinPhrasesFollowTheVerb() {
        val f = PhraseFinder(listOf(PhraseDef("take", "take care of", "take care of", "照顾", true, true), PhraseDef("in", "in time", "in time", "及时", false, false)))
        val t = "She took care of him in time."
        assertEquals(listOf("took care of", "in time"), f.latin(t, Latin.words(t), Latin::english).map { t.substring(it.start, it.end) })
    }

    @Test fun spanishStemsAndEnglishEndings() {
        val none = { _: String -> emptyList<Pair<String, String>>() }
        for ((w, base) in listOf("pienso" to "pensar", "pudieron" to "pudar", "busqué" to "buscar", "llegué" to "llegar", "conozco" to "conocer", "lápices" to "lápiz",
            "canciones" to "canción", "levantarse" to "levantar", "durmiendo" to "dormir", "salgo" to "salir", "pidió" to "pedir", "riquísimo" to "riquo"))
            assertTrue("$w → $base", base in Latin.spanish(w, none))
        for ((w, base) in listOf("went" to "go", "stopped" to "stop", "making" to "make", "happier" to "happy", "biggest" to "big", "studies" to "study")) assertTrue(w, base in Latin.english(w))
    }

    @Test fun wrongOptionsAreNeverRightToo() {
        val w = QuizWord("send", "", "发送；寄", "v.")
        val pool = listOf(QuizWord("mail", "", "寄；邮寄", "v."), QuizWord("book", "", "书", "n."), QuizWord("eat", "", "吃", "v."), QuizWord("sing", "", "唱", "v."), QuizWord("run", "", "跑", "v."))
        repeat(30) {
            val q = WordQuizzer.quiz(w, Ask.Meaning, pool, Random(it))
            assertEquals(4, q.options.size); assertEquals("发送；寄", q.options[q.right])
            assertFalse("寄；邮寄" in q.options)
            assertFalse("书" in q.options)          // three verbs are at hand
        }
    }

    @Test fun askingGetsHarder() {
        assertEquals(Ask.Meaning, WordQuizzer.ask(null))
        assertEquals(Ask.Word, WordQuizzer.ask(Memory(30.0, 5.0, 0, 30)))
        assertEquals(Ask.Spell, WordQuizzer.ask(Memory(80.0, 5.0, 0, 80), Ask.entries.toSet()))
    }

    @Test fun wordsAreWritten() {
        val all = Ask.entries.toSet(); val firm = Memory(80.0, 5.0, 0, 80)
        assertEquals(Ask.Listen, WordQuizzer.ask(firm, all, "no … nada / ningún"))
        fun ok(w: QuizWord, text: String, lang: String) = WordQuizzer.spelled(w, text, lang).ok
        val eat = QuizWord("食べる", "たべる", "吃")
        assertEquals(listOf(true, true, false), listOf("食べる", "たべる", "のむ").map { ok(eat, it, "ja") }); assertEquals("た○○", WordQuizzer.clue(eat, "ja"))
        val part = QuizWord("パート (タイム)", "", "临时工")
        assertEquals(listOf(true, true), listOf("パート", "パートタイム").map { ok(part, it, "ja") })
        val mail = QuizWord("el buzón de voz", "", "语音信箱")
        assertEquals(listOf(true, true, false), listOf("el buzón de voz", "Buzón de voz", "buzon de voz").map { ok(mail, it, "es") })
        assertTrue(WordQuizzer.spelled(mail, "buzon de voz", "es").close); assertEquals("b○○○○ d○ v○○", WordQuizzer.clue(mail, "es"))
    }

    @Test fun streakSurvivesUntilTodayIsOver() {
        assertEquals(3, ReviewOrder.streak(setOf(7, 8, 9), 10)); assertEquals(1, ReviewOrder.streak(setOf(8, 10), 10)); assertEquals(0, ReviewOrder.streak(setOf(7), 10))
    }

    @Test fun oldLessonsSpreadOverTheNewUnits() {
        val m = mapOf("es.1.4" to listOf("es.0.5", "es.0.8", "es.1.2"))
        val all = (1..6).flatMap { CourseMove.lessons("es.1.4.$it", 6, m) { 6 } }
        assertEquals(18, all.toSet().size); assertEquals("es.0.5.1", all.first()); assertEquals("es.1.2.6", all.last())
        assertTrue(CourseMove.lessons("en.2.1.1", 6, m) { 6 }.isEmpty())
    }
}
