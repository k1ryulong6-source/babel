package com.babel.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Question types. The names in the data ("c", "f" …) are the ones the course writers use (docs/LESSON_V3.md). */
enum class QType(val code: String) {
    Choice("c"), Fill("f"), Translate("tr"), Rewrite("rw"), Dictation("dict"), Order("o"), Free("free"), Write("write");

    /** Has one right answer (or a list of them); otherwise it is checked against points and a model text. */
    val closed get() = this != Free && this != Write

    companion object { fun of(code: String?) = entries.firstOrNull { it.code == code } }
}

/** A line of a text: the sentence, its Chinese, and who says it (often ""). An empty [text] is a paragraph break. */
data class Line(val text: String, val zh: String = "", val who: String = "")

/** An example in a lecture; [look] = 看点, what to notice in it. */
data class Example(val text: String, val zh: String = "", val look: String = "")

/** wrong → right, and why. */
data class Mistake(val wrong: String, val right: String, val why: String = "")

/** A check run on what the learner wrote: a point it must make, or a known mistake with its hint. */
class Pattern(val source: String, val text: String) {
    private val exact = compile(source, false)
    private val loose = if (Regex("[A-ZÁÉÍÓÚÑ]").containsMatchIn(source.replace(Regex("\\\\[A-Za-z]"), ""))) null else compile(source, true)

    /** A pattern the phone's regex engine can't read never counts against the learner. */
    val readable get() = exact != null

    /** Point made? Capitals only matter when the pattern itself spells some out. */
    fun met(s: String) = exact == null || exact.containsMatchIn(s) || loose?.containsMatchIn(s) == true

    /** Mistake made? Taken literally: some of these are about capitals. */
    fun hit(s: String) = exact != null && exact.containsMatchIn(s)

    private companion object {
        /** \b and \w must know accents and kana. Android's engine always does (and rejects the flag); the JVM needs it. */
        fun compile(p: String, loose: Boolean): Regex? {
            val f = if (loose) java.util.regex.Pattern.CASE_INSENSITIVE or java.util.regex.Pattern.UNICODE_CASE else 0
            return (runCatching { java.util.regex.Pattern.compile(p, f or java.util.regex.Pattern.UNICODE_CHARACTER_CLASS) }
                .recoverCatching { java.util.regex.Pattern.compile(p, f) }.getOrNull())?.toRegex()
        }
    }
}

data class Question(
    val id: String, val type: QType, val text: String,
    /** Scene-setting line above the question. */
    val scene: String = "",
    val lines: List<Line> = emptyList(),
    /** Read aloud when the question opens; [voice] is an accent such as "es-MX". */
    val say: String = "", val voice: String = "",
    val instruction: String = "", val zh: String = "", val hint: String = "",
    // choice
    val options: List<String> = emptyList(), val right: Int = -1, val why: List<String> = emptyList(),
    // typed: every accepted answer, the first being the one to show
    val answers: List<String> = emptyList(),
    /** Fill-in with several gaps: how many input boxes to show (1 = a single one). */
    val blanks: Int = 1,
    val pieces: List<String> = emptyList(),
    // open
    val needs: List<Pattern> = emptyList(), val errors: List<Pattern> = emptyList(),
    /** Points only a person can judge: shown as a checklist after answering. */
    val rubric: List<String> = emptyList(),
    val model: String = "", val explain: String = "",
    /** Which of the lesson's goals it tests (A, B, C). */
    val goal: String = "", val sentences: Int = 1,
)

data class Beat(
    val say: String, val examples: List<Example> = emptyList(), val table: List<List<String>> = emptyList(),
    val mistakes: List<Mistake> = emptyList(), val note: String = "", val pause: Question? = null, val voice: String = "",
)

sealed interface Step {
    val id: String
    /** retrieve / input / teach / practice / output / exit */
    val section: String
    /** What the learner is doing, in the writer's words (may be ""). */
    val label: String

    data class Lecture(
        override val id: String, override val section: String, override val label: String, val title: String, val board: String,
        val contrast: Boolean, val beats: List<Beat>, val checks: List<Question>,
    ) : Step

    data class Ask(override val id: String, override val section: String, override val label: String, val question: Question) : Step

    /** Go back over what was written in step [of] (or over [draft]) with a checklist. */
    data class Revise(
        override val id: String, override val section: String, override val label: String, val text: String, val scene: String,
        val of: String?, val draft: String, val checks: List<String>, val errors: List<Pattern>, val model: String, val explain: String,
    ) : Step
}

data class CoreWord(val word: String, val reading: String, val zh: String, val example: String, val exampleZh: String)

data class LessonDoc(
    val id: String, val title: String, val goal: String, val words: List<CoreWord>, val steps: List<Step>,
    val reading: Pair<String, List<Line>>? = null,
) {
    val lang get() = id.substringBefore('.')
    val lectures get() = steps.filterIsInstance<Step.Lecture>()
}

/** Reads the lesson format written by tools/build_content.py (docs/CONTENT_FORMAT.md). */
object CourseJson {
    fun lesson(text: String): LessonDoc {
        val o = Json.parseToJsonElement(text) as JsonObject
        val read = o.obj("read")
        return LessonDoc(
            o.s("id").orEmpty(), o.s("title").orEmpty(), o.s("goal").orEmpty(),
            o.objects("core").map { CoreWord(it.s("w").orEmpty(), it.s("r").orEmpty(), it.s("zh").orEmpty(), it.s("ex").orEmpty(), it.s("exZh").orEmpty()) },
            o.objects("steps").mapNotNull(::step),
            read?.let { it.s("title").orEmpty() to lines(it.arr("lines")) },
        )
    }

    /** The next-day and next-week questions of a lesson: {"d1": […], "w1": […]}. */
    fun review(text: String): Map<String, List<Question>> =
        (Json.parseToJsonElement(text) as JsonObject).mapValues { (_, v) -> (v as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::question) } }

    private fun step(o: JsonObject): Step? {
        val id = o.s("id").orEmpty(); val sec = o.s("sec").orEmpty(); val act = o.s("act").orEmpty()
        return when (o.s("t")) {
            "lecture" -> Step.Lecture(id, sec, act, o.s("title").orEmpty(), o.s("board").orEmpty(), o.s("kind") == "contrast",
                o.objects("beats").map(::beat), o.objects("check").mapNotNull(::question))
            "revise" -> Step.Revise(id, sec, act, o.s("q").orEmpty(), o.s("ctx").orEmpty(), o.s("of"), o.s("draft").orEmpty(), o["check"].strList(),
                patterns(o, "errs", "hint"), o.s("model").orEmpty(), o.s("e").orEmpty())
            else -> question(o)?.let { Step.Ask(id, sec, act, it) }
        }
    }

    private fun beat(o: JsonObject) = Beat(
        o.s("say").orEmpty(), o["ex"].rows().map { Example(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }, o["table"].rows(),
        o["bad"].rows().map { Mistake(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) }, o.s("note").orEmpty(),
        o.obj("pause")?.let(::question), o.s("voice").orEmpty(),
    )

    fun question(o: JsonObject): Question? {
        val type = QType.of(o.s("t")) ?: return null
        val choice = type == QType.Choice
        return Question(
            id = o.s("id").orEmpty(), type = type, text = o.s("q").orEmpty(), scene = o.s("ctx").orEmpty(), lines = lines(o.arr("lines")),
            say = o.s("say").orEmpty(), voice = o.s("voice").orEmpty(), instruction = o.s("ins").orEmpty(), zh = o.s("zh").orEmpty(), hint = o.s("hint").orEmpty(),
            options = o["o"].strList(), right = if (choice) o.int("a") ?: -1 else -1, why = positional(o["why"]),
            answers = if (choice) emptyList() else o["a"].strList(), blanks = o.int("blanks") ?: 1, pieces = o["p"].strList(),
            needs = patterns(o, "need", "label"), errors = patterns(o, "errs", "hint"), rubric = o["rubric"].strList(),
            model = o.s("model").orEmpty(), explain = o.s("e").orEmpty(), goal = o.s("ev").orEmpty(), sentences = o.int("n") ?: 1,
        )
    }

    private fun lines(a: JsonArray?) = a.orEmpty().map { r -> positional(r).let { Line(it.getOrElse(0) { "" }, it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) } }
    private fun patterns(o: JsonObject, key: String, label: String) = o.objects(key).mapNotNull { p -> p.s("re")?.let { Pattern(it, p.s(label).orEmpty()) } }
    private fun JsonObject.objects(key: String) = arr(key).orEmpty().filterIsInstance<JsonObject>()
}
