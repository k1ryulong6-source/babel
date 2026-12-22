package com.babel.core

import kotlin.random.Random

/** How a word is asked. Harder ones come as the memory gets stronger. */
enum class Ask {
    /** The word is shown, pick its meaning. */ Meaning,
    /** The meaning is shown, pick the word. */ Word,
    /** The word is only heard, pick its meaning. */ Listen,
    /** The meaning is shown, write the word. */ Spell,
}

/** A word as the quiz needs it. [pos]: its first part of speech, so wrong options are of the same kind. */
data class QuizWord(val word: String, val reading: String, val meaning: String, val pos: String = "")

/** One question on a word. For [Ask.Spell], [options] is empty. */
data class WordQuiz(val word: QuizWord, val ask: Ask, val options: List<String>, val right: Int)

object WordQuizzer {
    /** Weak words are recognised, stronger ones recalled. [allowed]: what the screen (or a muted phone) can show. */
    fun ask(m: Memory?, allowed: Set<Ask> = setOf(Ask.Meaning, Ask.Word)): Ask {
        val s = m?.stability ?: 0.0
        val want = when {
            s < 4 -> listOf(Ask.Meaning)
            s < 12 -> listOf(Ask.Word, Ask.Meaning)
            s < 40 -> listOf(Ask.Listen, Ask.Word, Ask.Meaning)
            else -> listOf(Ask.Spell, Ask.Listen, Ask.Word, Ask.Meaning)
        }
        return want.firstOrNull { it in allowed } ?: allowed.first()
    }

    /**
     * Four options whose wrong ones have to be told apart: same part of speech, similar length, for "which word" also
     * similar spelling — but never one that would be right too (sharing a meaning with the answer).
     */
    fun quiz(w: QuizWord, ask: Ask, pool: List<QuizWord>, rnd: Random = Random): WordQuiz {
        if (ask == Ask.Spell) return WordQuiz(w, ask, emptyList(), -1)
        val mine = senses(w.meaning)
        fun score(o: QuizWord): Double {
            var s = rnd.nextDouble() * 1.5
            if (w.pos.isNotEmpty() && o.pos == w.pos) s += 2
            if (ask == Ask.Word) {
                s += 2.0 * o.word.toSet().intersect(w.word.toSet()).size / maxOf(1, o.word.toSet().size)
                s -= kotlin.math.abs(o.word.length - w.word.length) * .25
            } else s -= kotlin.math.abs(o.meaning.length - w.meaning.length) * .08
            return s
        }
        val shown: (QuizWord) -> String = if (ask == Ask.Word) { x -> x.word } else { x -> x.meaning }
        val wrong = pool.asSequence()
            .filter { it.word != w.word && it.meaning.isNotBlank() && senses(it.meaning).none { m -> m in mine } && (w.reading.isEmpty() || it.reading != w.reading || ask != Ask.Listen) }
            .distinctBy(shown).map { it to score(it) }.sortedByDescending { it.second }.take(3).map { shown(it.first) }.toList()
        val at = rnd.nextInt(wrong.size + 1)
        return WordQuiz(w, ask, wrong.toMutableList().apply { add(at, shown(w)) }, at)
    }

    /** 送信；发送 → {送信, 发送} */
    private fun senses(m: String) = m.split('；', ';', '，', ',', '、', '…').map { it.replace(Regex("（.*?）|\\(.*?\\)"), "").trim() }.filter { it.isNotEmpty() }.toSet()

    /** A spelled answer, judged like a fill-in; the reading counts too in Japanese. */
    fun spelled(w: QuizWord, text: String, lang: String): Verdict =
        Grader.grade(Question("", QType.Fill, "", answers = listOfNotNull(w.word, w.reading.takeIf { lang == "ja" && it.isNotEmpty() })), Answer(text = text), lang)
}

object ReviewOrder {
    /** Most at risk of being forgotten first, so that a short session saves the most. */
    fun <T> byRisk(items: List<T>, day: Long, fsrs: Fsrs, memory: (T) -> Memory): List<T> = items.sortedBy { fsrs.recall(memory(it), day) }

    /** Days in a row with some study, up to [today]; today still counts as open. */
    fun streak(days: Set<Long>, today: Long): Int {
        var d = if (today in days) today else today - 1
        var n = 0
        while (d in days) { n++; d-- }
        return n
    }
}

/** Where lessons learned under the old course numbers land in the new course. */
object CourseMove {
    /**
     * [old] lesson "es.2.4.3" of a unit of [oldSize] lessons → the lessons of the units that now cover it, in proportion:
     * the third sixth of the old unit is the third sixth of the new ones together. [units]: old unit → new units, [size]: lessons in a new unit.
     */
    fun lessons(old: String, oldSize: Int, units: Map<String, List<String>>, size: (String) -> Int): List<String> {
        val unit = old.substringBeforeLast('.')
        val i = (old.substringAfterLast('.').toIntOrNull() ?: return emptyList()) - 1
        val to = units[unit] ?: return emptyList()
        val all = to.flatMap { u -> (1..size(u)).map { "$u.$it" } }
        return if (i !in 0 until oldSize) emptyList() else all.subList(i * all.size / oldSize, (i + 1) * all.size / oldSize)
    }
}
