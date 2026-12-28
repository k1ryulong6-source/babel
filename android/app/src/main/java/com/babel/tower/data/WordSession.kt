package com.babel.tower.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.babel.core.Ask
import com.babel.core.Fsrs
import com.babel.core.QuizWord
import com.babel.core.Rating
import com.babel.core.Verdict
import com.babel.core.WordQuiz
import com.babel.core.WordQuizzer

/** One word in a session: from a word book (new, [card] = null) or due again. */
data class WordItem(val word: String, val reading: String, val meaning: String, val pos: String, val example: String, val exampleZh: String, val card: ReviewCard? = null) {
    val quiz get() = QuizWord(word, reading, meaning, pos)

    companion object {
        /** A new word, as its word book has it. */
        fun of(e: DictEntry): WordItem {
            val x = e.examples.firstOrNull()
            return WordItem(e.word, e.reading, shortMeaning(e.meaning), e.senses.firstOrNull()?.first.orEmpty(), x?.first.orEmpty(), x?.second.orEmpty())
        }
    }
}

/** First sense only, short enough for a button. */
fun shortMeaning(m: String) = m.split('；', ';').first().trim().let { if (it.length > 26) it.take(25) + "…" else it }

private fun DictEntry.quizWord() = QuizWord(word, reading, shortMeaning(meaning), senses.firstOrNull()?.first.orEmpty())

/**
 * Today's words in one run: words due again are asked first ([Phase.Repair]), then new ones are looked at one by one
 * ([Phase.Learn]) and asked until each was right ([Phase.Test]). Every word is saved the moment it is decided, so
 * stopping halfway loses nothing.
 */
class WordSession(
    private val progress: Progress, val lang: String, val book: String, val repairs: List<WordItem>, val news: List<WordItem>,
    private val pool: List<QuizWord>, private val allowed: Set<Ask>, private val clock: () -> Long = System::currentTimeMillis,
) {
    enum class Phase { Repair, Learn, Test, Over }

    val items = repairs + news
    var phase by mutableStateOf(if (repairs.isNotEmpty()) Phase.Repair else if (news.isNotEmpty()) Phase.Learn else Phase.Over)
        private set
    /** The word on show. */
    var item by mutableStateOf<WordItem?>(null)
        private set
    /** Its question; null while new words are only looked at. */
    var quiz by mutableStateOf<WordQuiz?>(null)
        private set
    var choice by mutableIntStateOf(-1)
        private set
    /** How the question was answered; null = not yet. */
    var verdict by mutableStateOf<Verdict?>(null)
        private set
    val doneWords = mutableStateListOf<String>()
    val missedWords = mutableStateListOf<String>()
    /** Due words right at the first try. */
    var repaired by mutableIntStateOf(0)
        private set

    private val queue = ArrayDeque(repairs)
    private var learning = 0
    private var shownAt = 0L

    init { if (phase == Phase.Repair) ask() else if (phase == Phase.Learn) item = news[0] }

    /** New words still to look at after this one. */
    val left get() = news.size - 1 - learning

    fun choose(i: Int): Boolean {
        val q = quiz ?: return false
        if (verdict == null) { choice = i; settle(Verdict(i == q.right)) }
        return verdict?.ok == true
    }

    /** Hands in a written word ([Ask.Spell]). */
    fun spell(text: String): Boolean {
        val q = quiz ?: return false
        if (verdict == null && text.isNotBlank()) settle(WordQuizzer.spelled(q.word, text, lang))
        return verdict?.ok == true
    }

    /** What may be shown with a word to be written: 「た○○」. */
    val clue get() = quiz?.takeIf { it.ask == Ask.Spell }?.let { WordQuizzer.clue(it.word, lang) }.orEmpty()

    /** 「想不起来」 */
    fun giveUp() { if (quiz != null && verdict == null) settle(Verdict(false)) }

    private fun settle(v: Verdict) {
        verdict = v
        val w = item!!; val q = quiz!!
        val ok = v.ok == true
        val first = w.word !in missedWords && w.word !in doneWords
        val ms = clock() - shownAt
        if (w.card != null) {
            // writing takes longer than picking; a letter or an accent off is remembered, though not well
            val chars = if (q.ask == Ask.Spell) 60 + 8 * w.word.length else q.options.sumOf { it.length }
            if (first) { progress.grade(w.card, if (v.close) Rating.Hard else Fsrs.rate(ok, ms, chars), q.ask, ms); if (ok) repaired++ }
        } else if (ok && w.word !in doneWords) save(w, if (first) Rating.Good else Rating.Hard)
        if (ok) { if (w.word !in doneWords) doneWords += w.word } else { if (w.word !in missedWords) missedWords += w.word; queue += w }
    }

    /** 「早就认识」: no question, back in a week or so. */
    fun known() { val w = item ?: return; if (phase != Phase.Learn) return; save(w, Rating.Easy); doneWords += w.word; next() }

    fun next() {
        if (phase == Phase.Learn) {
            if (left > 0) { item = news[++learning]; return }
            queue += news.filter { it.word !in doneWords }.shuffled()
            phase = Phase.Test
        }
        ask()
    }

    private fun ask() {
        choice = -1; verdict = null
        val w = queue.removeFirstOrNull()
        if (w == null) {
            quiz = null
            if (phase == Phase.Repair && news.isNotEmpty()) { phase = Phase.Learn; item = news[0] } else { phase = Phase.Over; item = null }
            return
        }
        item = w
        quiz = WordQuizzer.quiz(w.quiz, WordQuizzer.ask(w.card?.memory, allowed, w.word), pool)
        shownAt = clock()
    }

    private fun save(w: WordItem, r: Rating) { progress.addCards(listOf(progress.newCard(lang, w.word, "book:$book", w.reading, w.meaning, w.example, w.exampleZh, r))) }

    companion object {
        /** Due words in one run at most. */
        const val CAP = 20

        /** The run for today: due words most at risk, then [fresh] new words of [book]. Null when there is nothing to do. */
        suspend fun plan(progress: Progress, dict: Dictionary, lang: String, book: String, fresh: Int, repair: Boolean = true, allowed: Set<Ask> = setOf(Ask.Meaning, Ask.Word)): WordSession? {
            val words = dict.books(lang)[book].orEmpty()
            val known = progress.cards.filter { it.lang == lang }.mapTo(HashSet()) { it.word }
            val due = if (repair) progress.dueCards(lang).take(CAP) else emptyList()
            val lex = dict.lookup(lang, due.map { it.word }).associateBy { it.word }
            val repairs = due.map { c ->
                val e = lex[c.word] ?: if (c.meaning.isBlank()) dict.find(lang, c.word) else null
                WordItem(c.word, c.reading, shortMeaning(c.meaning.ifBlank { e?.meaning ?: "（没查到释义）" }), e?.senses?.firstOrNull()?.first.orEmpty(), c.example, c.exampleZh, c)
            }
            val news = dict.lookup(lang, words.asSequence().filter { it !in known }.take(fresh).toList()).map { WordItem.of(it) }
            if (repairs.isEmpty() && news.isEmpty()) return null
            // wrong options come from the same level: the current book, and the words already learned
            val pool = dict.lookup(lang, words.shuffled().take(400)).map { it.quizWord() } +
                progress.cards.filter { it.lang == lang && it.meaning.isNotBlank() }.shuffled().take(200).map { QuizWord(it.word, it.reading, shortMeaning(it.meaning)) }
            return WordSession(progress, lang, book, repairs, news, pool, allowed)
        }
    }
}
