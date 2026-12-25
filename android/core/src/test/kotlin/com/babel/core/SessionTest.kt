package com.babel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {
    private val json = """{"id":"es.1.1.1","title":"T","steps":[
      {"t":"c","id":"r1","sec":"retrieve","q":"?","o":["a","b"],"a":1,"why":["no","sí"]},
      {"t":"lecture","id":"t1","sec":"teach","title":"L","beats":[{"say":"1"},{"say":"2","pause":{"t":"f","q":"_","a":["x"]}},{"say":"3"}],
       "check":[{"t":"c","q":"?","o":["a","b"],"a":0,"why":["",""],"ev":"A"}]},
      {"t":"write","id":"o1","sec":"output","q":"w","need":[{"re":"hola","label":"hola"}],"n":2},
      {"t":"revise","id":"o2","sec":"output","q":"r","of":"o1","check":["一"],"errs":[{"re":"malo","hint":"h"}]},
      {"t":"f","id":"e1","sec":"exit","q":"_","a":["voy"],"ev":"A"}]}"""
    private val flow = LessonFlow(CourseJson.lesson(json))

    private fun LessonState.go(cta: Cta): LessonState { assertEquals(cta, flow.cta(this)); return flow.next(this)!! }

    @Test fun wholeLesson() {
        var s = LessonState()
        assertEquals(Cta.AnswerFirst, flow.cta(s))
        s = flow.answer(s, "r1", Answer(choice = 0)).go(Cta.Next)          // wrong: comes back at the end
        s = s.go(Cta.NextBeat)
        assertEquals(Cta.AnswerFirst, flow.cta(s))                          // the pause blocks
        s = flow.answer(s, "t1/p1", Answer(text = "X")).go(Cta.NextBeat).go(Cta.ToChecks)
        assertEquals(Cta.AnswerFirst, flow.cta(s))
        s = flow.answer(s, "t1/c0", Answer(choice = 0)).go(Cta.Next)
        s = flow.draft(s, "o1", Answer(text = "hola")).go(Cta.Check).go(Cta.Next).go(Cta.Next)
        s = flow.draft(s, "e1", Answer(text = "boy")).go(Cta.Check)
        assertEquals(false, s.given["e1"]!!.verdict.ok)
        s = flow.draft(flow.retry(s, "e1"), "e1", Answer(text = "voy")).go(Cta.Check)
        assertEquals(true, s.given["e1"]!!.verdict.ok); assertEquals(2, s.given["e1"]!!.tries)

        val back = flow.restore(flow.save(s))
        assertEquals(s, back)

        s = s.go(Cta.Next)
        assertEquals("!r1", flow.page(s)!!.key)
        assertEquals("!r1", flow.page(flow.restore(flow.save(s)))!!.key)
        s = flow.answer(s, "!r1", Answer(choice = 1)).go(Cta.Next)
        s = flow.answer(s, "!e1", Answer(text = "voy"))
        assertEquals(Cta.Finish, flow.cta(s)); assertNull(flow.next(s)); assertEquals(1f, flow.progress(s), 0f)
        val r = flow.result(s)
        assertEquals(2 to 4, r.right to r.total)                            // only first tries count
        assertEquals(mapOf("A" to (1 to 2)), r.goals)
        assertEquals(listOf("r1", "e1"), r.missed.map { it.id })
    }

    @Test fun answersCantBeChangedAfterwards() {
        val s = flow.answer(LessonState(), "r1", Answer(choice = 0))
        assertEquals(s, flow.answer(s, "r1", Answer(choice = 1)))
        assertEquals(s, flow.retry(s, "r1"))
    }

    @Test fun exitTestOnlyAsksExitQuestions() {
        val t = LessonFlow(flow.lesson, exitOnly = true)
        assertEquals(listOf("e1"), t.pages(LessonState()).map { it.key })
        assertEquals(1, t.pages(t.answer(LessonState(), "e1", Answer(text = "no"))).size)
    }

    @Test fun brokenSaveStartsOver() {
        assertEquals(LessonState(), flow.restore("{oops"))
        assertEquals(LessonState(), flow.restore("""{"page":0,"given":{"gone":[[0,"",[],[]],1,true,true]}}"""))
    }

    @Test fun aQuestionChangedByAnUpdateIsAskedAgain() {
        val saved = flow.save(flow.answer(LessonState(), "r1", Answer(choice = 1)))
        assertEquals(setOf("r1"), flow.restore(saved).given.keys)
        assertTrue(LessonFlow(CourseJson.lesson(json.replace("\"o\":[\"a\",\"b\"],\"a\":1", "\"o\":[\"b\",\"a\"],\"a\":0"))).restore(saved).given.isEmpty())
    }

    @Test fun withoutAVoiceNothingHasToBeHeard() {
        val l = CourseJson.lesson("""{"id":"es.1.1.1","title":"T","steps":[{"t":"dict","id":"a","q":"","say":"hola","a":["hola"]},{"t":"f","id":"b","q":"_","a":["x"]},
          {"t":"lecture","id":"c","title":"L","beats":[{"say":"1","pause":{"t":"c","q":"?","say":"hola","o":["a","b"],"a":0}}],"check":[{"t":"dict","say":"sí","a":["sí"]},{"t":"f","q":"_","a":["x"]}]}]}""").unheard()
        assertEquals(listOf("b", "c"), l.steps.map { it.id })
        l.lectures.single().let { assertNull(it.beats[0].pause); assertEquals(1, it.checks.size) }
    }

    @Test fun onlyTheSentenceIsReadAloud() {
        assertEquals("日曜日、映画を見ない？", Speech.text("日曜日（にちようび）、<b>映画（えいが）を　見（み）ない</b>？", "ja"))
        assertEquals("雀の子を犬君が逃がしつる。", Speech.text("雀の子を犬君が逃がしつる。（つ＝有意动作完了）", "ja"))
        assertEquals("coffee", Speech.text("coffee /ˈkɑfi/", "en")); assertEquals("He, she had but newly dried.", Speech.text("He/she had but newly dried. (仿写)", "en"))
        assertEquals("decir, digo", Speech.text("decir → digo", "es")); assertEquals("你好", Speech.text("你好", "en"))
        assertEquals("つらい", Speech.word("辛い", "つらい", true)); assertEquals("食べる", Speech.word("食べる", "たべる", false))
    }

    @Test fun reviseFindsKnownMistakes() = assertTrue(flow.mistakes(flow.lesson.steps[3] as Step.Revise, "es malo") == listOf("h"))
}
