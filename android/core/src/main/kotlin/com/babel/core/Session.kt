package com.babel.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** An answer handed in. [first] = right at the first try (null: not graded), what the lesson's score counts. */
data class Given(val answer: Answer, val verdict: Verdict, val tries: Int = 1, val first: Boolean? = verdict.ok)

/** One page of a lesson. [again]: a question missed earlier, asked once more before the end. */
data class Page(val step: Step, val again: Boolean = false) {
    val key get() = if (again) "!" + step.id else step.id
}

/** Where the learner is in a lesson. Immutable; every change goes through [LessonFlow]. Saved with [LessonFlow.save] at each step. */
data class LessonState(
    val page: Int = 0,
    /** Lecture step id → beats shown so far. */
    val beats: Map<String, Int> = emptyMap(),
    /** Lecture steps whose closing questions are open. */
    val checking: Set<String> = emptySet(),
    /** Question key → what was handed in: "p1", "t1/p3" (pause in beat 3), "t1/c0" (closing question), "!p1" (asked again). */
    val given: Map<String, Given> = emptyMap(),
    /** Unsent drafts by question key, so nothing typed is lost. */
    val drafts: Map<String, Answer> = emptyMap(),
    /** Answers taken back to be fixed: their first verdict still counts. */
    val earlier: Map<String, Given> = emptyMap(),
    val ticks: Map<String, Set<Int>> = emptyMap(),
    val seconds: Int = 0,
) {
    /** [mark]: what tells whether a question is still the same one when this is read back. */
    internal fun save(mark: (String) -> Int): String {
        fun ans(a: Answer) = JsonArray(listOf(JsonPrimitive(a.choice), JsonPrimitive(a.text), JsonArray(a.blanks.map(::JsonPrimitive)), JsonArray(a.order.map { JsonPrimitive(it) })))
        fun giv(key: String, g: Given) = JsonArray(listOf(ans(g.answer), JsonPrimitive(g.tries), g.first?.let(::JsonPrimitive) ?: JsonNull, g.verdict.ok?.let(::JsonPrimitive) ?: JsonNull, JsonPrimitive(mark(key))))
        return JsonObject(mapOf(
            "page" to JsonPrimitive(page), "sec" to JsonPrimitive(seconds),
            "beats" to JsonObject(beats.mapValues { JsonPrimitive(it.value) }), "chk" to JsonArray(checking.map(::JsonPrimitive)),
            "given" to JsonObject(given.mapValues { giv(it.key, it.value) }), "earlier" to JsonObject(earlier.mapValues { giv(it.key, it.value) }),
            "drafts" to JsonObject(drafts.mapValues { ans(it.value) }), "ticks" to JsonObject(ticks.mapValues { (_, t) -> JsonArray(t.map { JsonPrimitive(it) }) }),
        )).toString()
    }
}

/** What the main button does now. */
enum class Cta {
    /** Lecture: show the next beat. */ NextBeat,
    /** Lecture: open its closing questions. */ ToChecks,
    /** Something on the page must be answered first (disabled). */ AnswerFirst,
    /** Hand in the typed answer. */ Check,
    /** Next page. */ Next,
    /** Last page done. */ Finish,
}

/** How a finished lesson went. [score] 0–1 over graded questions at first try. */
data class LessonResult(val right: Int, val total: Int, val seconds: Int, val goals: Map<String, Pair<Int, Int>>, val missed: List<Question>) {
    val score get() = if (total == 0) 1.0 else right.toDouble() / total
}

/**
 * The rules of going through one lesson: what comes next, what blocks, what is asked again. Holds no state itself.
 * [exitOnly]: the short test for a lesson the learner says they already know. [kana]: see [Grader.grade].
 */
class LessonFlow(val lesson: LessonDoc, val exitOnly: Boolean = false, private val kana: Kana = Kana.NONE) {
    private val lang = lesson.lang
    private val base: List<Page> = lesson.steps.let { all ->
        if (!exitOnly) all else all.filter { it.section == "exit" }.ifEmpty { all.filterIsInstance<Step.Ask>().takeLast(5) }
    }.map { Page(it) }

    /** The lesson's pages, then (not in a test) every closed question missed in it, once more. */
    fun pages(s: LessonState): List<Page> {
        if (exitOnly) return base
        val done = s.page >= base.size || base.lastOrNull()?.let { complete(it, s) } == true
        return if (!done) base else base + base.filter { p -> p.step is Step.Ask && p.step.question.type.closed && s.given[p.key]?.first == false }.map { it.copy(again = true) }
    }

    fun page(s: LessonState): Page? = pages(s).let { it.getOrNull(s.page.coerceIn(0, maxOf(0, it.size - 1))) }

    /** 0–1, moving with every beat and answer rather than only with pages. */
    fun progress(s: LessonState): Float {
        val ps = pages(s)
        if (ps.isEmpty()) return 1f
        val here = ps.getOrNull(s.page) ?: return 1f
        val part = when (val st = here.step) {
            is Step.Lecture -> (shown(st, s) + st.checks.indices.count { "${st.id}/c$it" in s.given }).toFloat() / (st.beats.size + st.checks.size + 1)
            else -> if (complete(here, s)) 1f else 0f
        }
        return (s.page + part) / ps.size
    }

    fun shown(l: Step.Lecture, s: LessonState) = (s.beats[l.id] ?: 1).coerceIn(1, maxOf(1, l.beats.size))

    /** The questions open on the current page, by key. */
    fun open(s: LessonState): Map<String, Question> = when (val st = page(s)?.step) {
        is Step.Ask -> mapOf(page(s)!!.key to st.question)
        is Step.Lecture -> {
            val n = shown(st, s)
            st.beats.take(n).mapIndexedNotNull { i, b -> b.pause?.let { "${st.id}/p$i" to it } }.toMap() +
                if (st.id in s.checking) st.checks.mapIndexed { i, q -> "${st.id}/c$i" to q } else emptyList()
        }
        else -> emptyMap()
    }

    fun cta(s: LessonState): Cta {
        val p = page(s) ?: return Cta.Finish
        when (val st = p.step) {
            is Step.Lecture -> {
                val n = shown(st, s)
                if (open(s).keys.any { it !in s.given }) return Cta.AnswerFirst
                if (n < st.beats.size) return Cta.NextBeat
                if (st.checks.isNotEmpty() && st.id !in s.checking) return Cta.ToChecks
            }
            is Step.Ask -> if (p.key !in s.given) return if (st.question.type == QType.Choice || s.drafts[p.key]?.given(st.question) != true) Cta.AnswerFirst else Cta.Check
            is Step.Revise -> {}
        }
        return if (s.page >= pages(s).size - 1) Cta.Finish else Cta.Next
    }

    private fun complete(p: Page, s: LessonState) = when (val st = p.step) {
        is Step.Lecture -> shown(st, s) == st.beats.size && (st.checks.isEmpty() || st.checks.indices.all { "${st.id}/c$it" in s.given })
        is Step.Ask -> p.key in s.given
        is Step.Revise -> true
    }

    // ------------------------------------------------------------------------------------------------------ actions

    fun draft(s: LessonState, key: String, a: Answer) = if (key in s.given) s else s.copy(drafts = s.drafts + (key to a))

    /** Hands in an answer; the draft by default. A choice counts at the tap. */
    fun answer(s: LessonState, key: String, a: Answer? = s.drafts[key]): LessonState {
        val q = open(s)[key] ?: return s
        if (key in s.given || a == null || !a.given(q)) return s
        val v = Grader.grade(q, a, lang, kana)
        val before = s.earlier[key]
        return s.copy(given = s.given + (key to Given(a, v, (before?.tries ?: 0) + 1, if (before != null) before.first else v.ok)), drafts = s.drafts - key)
    }

    /** Take a wrong typed answer back to fix it. The first try stays the one that counts. */
    fun retry(s: LessonState, key: String): LessonState {
        val g = s.given[key] ?: return s
        val q = open(s)[key] ?: return s
        if (q.type == QType.Choice || g.verdict.ok == true) return s
        return s.copy(given = s.given - key, drafts = s.drafts + (key to g.answer), earlier = s.earlier + (key to g))
    }

    /** The learner's own call on an open answer, or on a sentence the answer list doesn't know. */
    fun judge(s: LessonState, key: String, ok: Boolean): LessonState {
        val g = s.given[key] ?: return s
        val q = open(s)[key] ?: return s
        if (g.verdict.ok != null && !Grader.arguable(q)) return s
        return s.copy(given = s.given + (key to g.copy(verdict = g.verdict.copy(ok = ok), first = if (g.tries == 1) ok else g.first)))
    }

    fun tick(s: LessonState, step: String, i: Int): LessonState {
        val t = s.ticks[step].orEmpty()
        return s.copy(ticks = s.ticks + (step to if (i in t) t - i else t + i))
    }

    /** Known mistakes still in a text being revised. */
    fun mistakes(st: Step.Revise, text: String): List<String> = st.errors.filter { it.hit(Grader.plain(text)) }.map { it.text }

    /** The main button. Null when the lesson is over. */
    fun next(s: LessonState): LessonState? = when (cta(s)) {
        Cta.NextBeat -> (page(s)!!.step as Step.Lecture).let { s.copy(beats = s.beats + (it.id to shown(it, s) + 1)) }
        Cta.ToChecks -> s.copy(checking = s.checking + page(s)!!.step.id)
        Cta.Check -> answer(s, page(s)!!.key)
        Cta.AnswerFirst -> s
        Cta.Next -> s.copy(page = s.page + 1)
        Cta.Finish -> null
    }

    /** One page back; what was answered there is still there. */
    fun back(s: LessonState) = s.copy(page = maxOf(0, s.page - 1))

    fun result(s: LessonState): LessonResult {
        val all = base.flatMap { p ->
            when (val st = p.step) {
                is Step.Ask -> listOf(p.key to st.question)
                is Step.Lecture -> st.checks.mapIndexed { i, q -> "${st.id}/c$i" to q }
                else -> emptyList()
            }
        }.mapNotNull { (k, q) -> s.given[k]?.first?.let { q to it } }
        return LessonResult(all.count { it.second }, all.size, s.seconds,
            all.filter { it.first.goal.isNotEmpty() }.groupBy { it.first.goal }.mapValues { (_, v) -> v.count { it.second } to v.size },
            all.filter { !it.second }.map { it.first })
    }

    /** Every question of the lesson by key, the repeated ones too. */
    private val questions: Map<String, Question> by lazy {
        base.flatMap { p ->
            when (val st = p.step) {
                is Step.Ask -> listOf(st.id to st.question, "!${st.id}" to st.question)
                is Step.Lecture -> st.checks.mapIndexed { i, q -> "${st.id}/c$i" to q } + st.beats.mapIndexedNotNull { i, b -> b.pause?.let { "${st.id}/p$i" to it } }
                else -> emptyList()
            }
        }.toMap()
    }

    private fun mark(key: String) = questions[key]?.let { (it.text + it.options + it.pieces + it.blanks).hashCode() } ?: 0

    fun save(s: LessonState): String = s.save(::mark)

    /** Back from [save]. What no longer fits the lesson is dropped: an update of the course may have changed a question since. */
    fun restore(text: String): LessonState = runCatching {
        val o = Json.parseToJsonElement(text) as JsonObject
        fun ans(e: Any?): Answer = (e as JsonArray).let { a -> Answer(a[0].str()!!.toInt(), a[1].str().orEmpty(), positional(a[2]), (a[3] as JsonArray).map { it.str()!!.toInt() }) }
        fun givens(name: String) = o.obj(name).orEmpty().mapNotNull { (k, v) ->
            val q = questions[k] ?: return@mapNotNull null
            val a = v as JsonArray
            if (a.getOrNull(4)?.str()?.toInt()?.let { it != mark(k) } == true) return@mapNotNull null
            val answer = ans(a[0]).takeIf { it.given(q) } ?: return@mapNotNull null
            k to Given(answer, Grader.grade(q, answer, lang, kana).copy(ok = a[3].str()?.toBoolean()), a[1].str()!!.toInt(), a[2].str()?.toBoolean())
        }.toMap()
        val s = LessonState(
            beats = o.obj("beats").orEmpty().mapValues { it.value.str()!!.toInt() }, checking = o["chk"].strList().toSet(),
            given = givens("given"), earlier = givens("earlier"),
            drafts = o.obj("drafts").orEmpty().filterKeys { it in questions || base.any { p -> p.step.id == it } }.mapValues { ans(it.value) },
            ticks = o.obj("ticks").orEmpty().mapValues { (_, v) -> positional(v).map { it.toInt() }.toSet() }, seconds = o.int("sec") ?: 0,
        )
        val page = maxOf(0, o.int("page") ?: 0)
        s.copy(page = minOf(page, maxOf(0, pages(s.copy(page = page)).size - 1)))
    }.getOrElse { LessonState() }
}
