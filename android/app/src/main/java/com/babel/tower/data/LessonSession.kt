package com.babel.tower.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.babel.core.Answer
import com.babel.core.Cta
import com.babel.core.Given
import com.babel.core.Kana
import com.babel.core.LessonDoc
import com.babel.core.LessonFlow
import com.babel.core.LessonResult
import com.babel.core.LessonState
import com.babel.core.Page
import com.babel.core.QType
import com.babel.core.Question
import com.babel.core.Step

/**
 * A lesson being taken: [LessonFlow]'s rules with the state a screen shows. The screen draws what this holds and calls
 * its functions; every step is saved, so a lesson left midway goes on where it was.
 * [keep] = false for tests and reviews, which are not resumed. [kana]: the readings of kanji, for judging.
 */
class LessonSession(val lesson: LessonDoc, private val progress: Progress, val exitOnly: Boolean = false, private val keep: Boolean = !exitOnly, kana: Kana = Kana.NONE) {
    val flow = LessonFlow(lesson, exitOnly, kana)
    var state by mutableStateOf((if (keep) progress.savedLesson(lesson.id) else null)?.let(flow::restore) ?: LessonState())
        private set

    private fun set(s: LessonState) {
        if (s == state) return
        state = s
        if (keep) progress.saveLesson(lesson.id, flow.progress(s)) { flow.save(s) }
    }

    val pages: List<Page> get() = flow.pages(state)
    /** Null only for a lesson without steps. */
    val page: Page? get() = flow.page(state)
    val pageIndex get() = state.page
    val fraction get() = flow.progress(state)
    /** What the main button does now. */
    val cta: Cta get() = flow.cta(state)
    /** Questions on the page that can be answered now, by key. */
    val open: Map<String, Question> get() = flow.open(state)
    /** Beats of a lecture that are showing. */
    fun shown(l: Step.Lecture) = flow.shown(l, state)
    fun checking(l: Step.Lecture) = l.id in state.checking
    fun given(key: String): Given? = state.given[key]
    fun draft(key: String): Answer = state.drafts[key] ?: Answer()
    fun result(): LessonResult = flow.result(state)

    /** For the row of page marks: 0 = not done, 1 = done, 2 = wrong. */
    fun mark(i: Int): Int = pages.getOrNull(i)?.let { p ->
        when { state.given[p.key]?.verdict?.ok == false -> 2; i < state.page || p.key in state.given -> 1; else -> 0 }
    } ?: 0

    fun type(key: String, a: Answer) = set(flow.draft(state, key, a))
    /** Hands in what was typed. Returns the verdict: null when nothing was handed in or only the learner can judge. */
    fun hand(key: String): Boolean? { set(flow.answer(state, key)); return given(key)?.verdict?.ok }
    fun choose(key: String, i: Int): Boolean? { set(flow.answer(state, key, Answer(choice = i))); return given(key)?.verdict?.ok }
    fun retry(key: String) = set(flow.retry(state, key))
    /** 「我写对了」/「没写对」 */
    fun judge(key: String, ok: Boolean) = set(flow.judge(state, key, ok))
    fun tick(step: Step.Revise, i: Int) = set(flow.tick(state, step.id, i))

    /** The text a revise step works on: as revised so far, else as written in the step it goes back to. */
    fun revised(step: Step.Revise): String = state.drafts[step.id]?.text ?: step.of?.let { state.given[it]?.answer?.text } ?: step.draft
    fun revise(step: Step.Revise, text: String) = set(state.copy(drafts = state.drafts + (step.id to Answer(text = text))))
    fun mistakes(step: Step.Revise) = flow.mistakes(step, revised(step))

    /** The main button. False when the lesson is over ([Cta.Finish]). */
    fun next(): Boolean { val s = flow.next(state) ?: return false; set(s); return true }
    fun back() = set(flow.back(state))
    fun jump(page: Int) = set(state.copy(page = page.coerceIn(0, maxOf(0, pages.size - 1))))
    fun addTime(seconds: Int) = set(state.copy(seconds = state.seconds + seconds))

    companion object {
        /** Lesson questions due again, made into a short lesson of their own. */
        fun recall(lang: String, questions: List<Question>, progress: Progress, kana: Kana = Kana.NONE) = LessonSession(
            LessonDoc("$lang.review", "旧课回顾", "", emptyList(), questions.mapIndexed { i, q -> Step.Ask("q$i", "retrieve", "回顾", q.copy(id = "q$i")) }), progress, keep = false, kana = kana,
        )

        /** What a question wants done, for screens without their own words for it. */
        fun prompt(q: Question): String = when (q.type) {
            QType.Choice -> "选一个。"
            QType.Fill -> "把空填上。"
            QType.Translate -> "翻译一下。"
            QType.Rewrite -> "改写一下。"
            QType.Dictation -> "听写，写下来。"
            QType.Order -> "排一排顺序。"
            QType.Free, QType.Write -> "写几句看看。"
        }
    }
}
