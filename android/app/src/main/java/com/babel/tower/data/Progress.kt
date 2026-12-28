package com.babel.tower.data

import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.babel.core.Ask
import com.babel.core.CourseMove
import com.babel.core.Fsrs
import com.babel.core.LessonResult
import com.babel.core.Memory
import com.babel.core.Rating
import com.babel.core.ReviewOrder
import com.babel.core.int
import com.babel.core.s
import com.babel.core.str
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDateTime

/** One word waiting to be "repaired" (spaced review). Meaning is a snapshot taken when it was learned. */
data class ReviewCard(
    val word: String,
    val lang: String,
    /** Where it was learned: a lesson id, "book:<词书>" or "阅读". */
    val lessonId: String,
    val reading: String,
    val meaning: String,
    val example: String,
    val exampleZh: String,
    val memory: Memory,
    /** epoch day the word was first learned */
    val added: Long,
) {
    val due get() = memory.due
    /** 0–4 for showing how firmly it sits: days it lasts < 2, < 7, < 21, < 60, more. */
    val strength get() = memory.stability.let { if (it < 2) 0 else if (it < 7) 1 else if (it < 21) 2 else if (it < 60) 3 else 4 }
}

/** What was done on one day in one language: [words] new ones, [reviews] of words ([correct] of them right), [recalls] rounds of old lesson questions. */
data class DayStat(val seconds: Int = 0, val lessons: Int = 0, val words: Int = 0, val reviews: Int = 0, val correct: Int = 0, val recalls: Int = 0) {
    val any get() = lessons + words + reviews + recalls > 0 || seconds >= 60
    operator fun plus(o: DayStat) = DayStat(seconds + o.seconds, lessons + o.lessons, words + o.words, reviews + o.reviews, correct + o.correct, recalls + o.recalls)
}

/** Questions of a finished lesson that come back the next day ("d1") or after a week ("w1"). */
data class Recall(val lesson: String, val round: String, val due: Long, val tries: Int = 0)

/** Learner progress. All state is Compose-observable and held in memory; each change goes to [db] as it happens. */
class Progress(context: Context, private val db: UserDb = UserDb(context)) {
    private val fsrs = Fsrs()

    init { importOld(context.applicationContext.getSharedPreferences("babel", Context.MODE_PRIVATE)) }

    private val kv = db.all("SELECT key, value FROM kv") { it.getString(0) to it.getString(1) }.toMap(HashMap())
    private fun put(key: String, value: String) { kv[key] = value; db.write { it.set(key, value) } }

    var lang by mutableStateOf(kv["lang"] ?: "ja")
        private set
    var done by mutableStateOf(lessons("done"))
        private set
    /** Lessons put off with 「以后再学」: they stay as empty slots until learned. */
    var skipped by mutableStateOf(lessons("skipped"))
        private set
    var cards by mutableStateOf(loadCards())
        private set
    /** Last lesson laid per language: the tower and 「砌砖」 carry on from there (so jumping ahead sticks). */
    var last by mutableStateOf(lastFromKv())
        private set
    /** Lessons begun and left midway → how far (0–1). */
    var started by mutableStateOf(db.all("SELECT lesson, progress FROM started") { it.getString(0) to it.getFloat(1) }.toMap())
        private set
    var recalls by mutableStateOf(db.all("SELECT lesson, round, due, tries FROM recall") { Recall(it.getString(0), it.getString(1), it.getLong(2), it.getInt(3)) })
        private set
    /** language → epoch day → what was done */
    var days by mutableStateOf(
        db.all("SELECT lang, day, seconds, lessons, words, reviews, correct, recalls FROM day") {
            Triple(it.getString(0), it.getLong(1), DayStat(it.getInt(2), it.getInt(3), it.getInt(4), it.getInt(5), it.getInt(6), it.getInt(7)))
        }.groupBy { it.first }.mapValues { (_, v) -> v.associate { it.second to it.third } })
        private set

    private fun lessons(state: String) = db.all("SELECT id FROM lesson WHERE state=?", state) { it.getString(0) }.toSet()
    private fun lastFromKv() = Langs.order.mapNotNull { l -> kv["last_$l"]?.let { l to it } }.toMap()

    // ----------------------------------------------------------------------------------------------------- settings

    fun today(): Long = dayOf(LocalDateTime.now())

    fun setLanguage(code: String) { lang = code; put("lang", code) }

    /** Word book being learned per language (背单词), and how many new words a day. */
    fun book(l: String): String? = kv["book_$l"]
    fun setBook(l: String, b: String) { put("book_$l", b); bookTick++ }
    var bookTick by mutableIntStateOf(0)
        private set
    var newPerDay by mutableIntStateOf(kv["new_per_day"]?.toIntOrNull() ?: 10)
        private set
    fun changeNewPerDay(n: Int) { newPerDay = n; put("new_per_day", "$n") }

    // --------------------------------------------------------------------------------------------------- statistics

    fun day(l: String? = null, day: Long = today()): DayStat = if (l != null) days[l]?.get(day) ?: DayStat() else days.values.fold(DayStat()) { a, m -> a + (m[day] ?: DayStat()) }

    val minutesToday get() = day().seconds / 60

    /** Days in a row with some study, in any language. */
    val streak get() = ReviewOrder.streak(days.values.flatMap { m -> m.filterValues { it.any }.keys }.toSet(), today())

    /** New words learned today in [l] from the word books. */
    fun learnedToday(l: String): Int = cards.count { it.lang == l && it.added == today() && it.lessonId.startsWith("book:") }

    fun addTime(l: String, seconds: Int) = count(l, DayStat(seconds = seconds))

    private fun count(l: String, d: DayStat) {
        val t = today()
        val now = day(l, t) + d
        days = days + (l to days[l].orEmpty() + (t to now))
        db.writeLatest("day $l $t") {
            it.execSQL("INSERT OR REPLACE INTO day(lang, day, seconds, lessons, words, reviews, correct, recalls) VALUES(?,?,?,?,?,?,?,?)", arrayOf(l, t, now.seconds, now.lessons, now.words, now.reviews, now.correct, now.recalls))
        }
    }

    // ------------------------------------------------------------------------------------------------------- lessons

    fun skip(lessonId: String) {
        skipped = skipped + lessonId
        val t = today()
        db.write { it.execSQL("INSERT OR IGNORE INTO lesson(id, state, day) VALUES(?,'skipped',?)", arrayOf(lessonId, t)) }
    }

    /** The lesson is laid: its words come back tomorrow, its own review questions tomorrow and in a week. [result] is null when it was skipped as already known. */
    fun completeLesson(lessonId: String, newCards: List<ReviewCard>, result: LessonResult? = null) {
        val l = lessonId.substringBefore('.')
        val t = today()
        done = done + lessonId
        skipped = skipped - lessonId
        last = last + (l to lessonId)
        put("last_$l", lessonId)
        db.write {
            it.execSQL("INSERT OR REPLACE INTO lesson(id, state, day, score, seconds) VALUES(?,'done',?,?,?)", arrayOf(lessonId, t, result?.score, result?.seconds ?: 0))
        }
        if (result != null) listOf(Recall(lessonId, "d1", t + 1), Recall(lessonId, "w1", t + 7)).forEach(::keep)
        forgetStarted(lessonId)
        addCards(newCards)
        count(l, DayStat(lessons = 1))
    }

    /** A cracked lesson learned again: its due words count as repaired. */
    fun repairLesson(lessonId: String) {
        dueCards(lessonId.substringBefore('.')).filter { it.lessonId == lessonId }.forEach { grade(it, Rating.Good) }
        forgetStarted(lessonId)
    }

    /** Saved state of a lesson left midway (see LessonState.save). */
    fun savedLesson(id: String): String? { if (id !in started) return null; db.flush(); return db.all("SELECT state FROM started WHERE lesson=?", id) { it.getString(0) }.firstOrNull() }

    fun saveLesson(id: String, progress: Float, state: () -> String) {
        if (started[id] != progress) started = started + (id to progress)
        val at = System.currentTimeMillis()
        db.writeLatest("started $id") { it.execSQL("INSERT OR REPLACE INTO started(lesson, state, progress, at) VALUES(?,?,?,?)", arrayOf(id, state(), progress, at)) }
    }

    fun forgetStarted(id: String) {
        started = started - id
        db.writeLatest("started $id") { it.execSQL("DELETE FROM started WHERE lesson=?", arrayOf(id)) }
    }

    /** Lesson questions waiting to be asked again, oldest first. */
    fun dueRecalls(l: String = lang): List<Recall> = today().let { t -> recalls.filter { it.due <= t && it.lesson.startsWith("$l.") }.sortedBy { it.due } }

    /** They were asked again. Under 60 % right they come back once more after three days. */
    fun recalled(r: Recall, score: Double) {
        count(r.lesson.substringBefore('.'), DayStat(recalls = 1))
        if (score < .6 && r.tries == 0) keep(r.copy(due = today() + 3, tries = 1))
        else drop(r)
    }

    fun drop(r: Recall) {
        recalls = recalls.filterNot { it.lesson == r.lesson && it.round == r.round }
        db.write { it.execSQL("DELETE FROM recall WHERE lesson=? AND round=?", arrayOf(r.lesson, r.round)) }
    }

    private fun keep(r: Recall) {
        recalls = recalls.filterNot { it.lesson == r.lesson && it.round == r.round } + r
        db.write { it.execSQL("INSERT OR REPLACE INTO recall(lesson, round, due, tries) VALUES(?,?,?,?)", arrayOf(r.lesson, r.round, r.due, r.tries)) }
    }

    // --------------------------------------------------------------------------------------------------------- words

    /** A word met for the first time today. [Rating.Hard] = only met (back tomorrow), [Rating.Easy] = known already. */
    fun newCard(lang: String, word: String, from: String, reading: String, meaning: String, example: String = "", exampleZh: String = "", rating: Rating = Rating.Hard) =
        ReviewCard(word, lang, from, reading, meaning, example, exampleZh, fsrs.review(null, rating, today(), load(lang)), today())

    /** Adds words; returns how many were new. */
    fun addCards(newCards: List<ReviewCard>): Int {
        val have = cards.mapTo(HashSet()) { it.lang + "|" + it.word }
        val fresh = newCards.filter { have.add(it.lang + "|" + it.word) }
        if (fresh.isEmpty()) return 0
        cards = cards + fresh
        db.write { d -> fresh.forEach { d.put(it) } }
        fresh.groupBy { it.lang }.forEach { (l, c) -> count(l, DayStat(words = c.size)) }
        return fresh.size
    }

    fun hasCard(lang: String, word: String) = cards.any { it.lang == lang && it.word == word }

    /** Words due again, those most likely to be forgotten first. */
    fun dueCards(l: String = lang): List<ReviewCard> = today().let { t -> ReviewOrder.byRisk(cards.filter { it.lang == l && it.due <= t }, t, fsrs) { it.memory } }

    fun crackedLessons(l: String = lang): Set<String> = today().let { t -> cards.filter { it.lang == l && it.due <= t && it.lessonId in done }.mapTo(HashSet()) { it.lessonId } }

    /** A due word was asked. [ask] and [millis] only go to the review log. */
    fun grade(card: ReviewCard, rating: Rating, ask: Ask? = null, millis: Long = 0) {
        val new = card.copy(memory = fsrs.review(card.memory, rating, today(), load(card.lang)))
        cards = cards.map { if (it.lang == card.lang && it.word == card.word) new else it }
        val at = System.currentTimeMillis()
        db.write {
            it.put(new)
            it.execSQL("INSERT INTO review(at, lang, word, ask, rating, millis) VALUES(?,?,?,?,?,?)", arrayOf(at, card.lang, card.word, ask?.name.orEmpty(), rating.n, millis))
        }
        count(card.lang, DayStat(reviews = 1, correct = if (rating == Rating.Again) 0 else 1))
    }

    /** How many words of a language are due on a day, so that reviews are spread evenly. */
    private fun load(l: String): (Long) -> Int { val n by lazy { cards.filter { it.lang == l }.groupingBy { it.due }.eachCount() }; return { n[it] ?: 0 } }

    private fun loadCards(): List<ReviewCard> =
        db.all("SELECT word, lang, lesson, reading, meaning, ex, ex_zh, stability, difficulty, last, due, reps, lapses, added FROM word ORDER BY added, rowid") {
            ReviewCard(it.getString(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6),
                Memory(it.getDouble(7), it.getDouble(8), it.getLong(9), it.getLong(10), it.getInt(11), it.getInt(12)), it.getLong(13))
        }

    private fun SQLiteDatabase.put(c: ReviewCard) = c.memory.let { m ->
        execSQL("INSERT OR REPLACE INTO word(lang, word, lesson, reading, meaning, ex, ex_zh, added, stability, difficulty, last, due, reps, lapses) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf(c.lang, c.word, c.lessonId, c.reading, c.meaning, c.example, c.exampleZh, c.added, m.stability, m.difficulty, m.last, m.due, m.reps, m.lapses))
    }

    private fun SQLiteDatabase.set(key: String, value: String) = execSQL("INSERT OR REPLACE INTO kv(key, value) VALUES(?,?)", arrayOf(key, value))

    fun flush() = db.flush()

    /**
     * Meaning, reading and example were copied onto each card when it was made. After an update of the course ([version])
     * they are read again with [current], so that a mistake corrected there doesn't live on in the reviews.
     */
    suspend fun refreshCards(version: String, current: suspend (from: String, cards: List<ReviewCard>) -> List<ReviewCard>) {
        if (kv["content"] == version) return
        val new = cards.groupBy { it.lang to it.lessonId }.flatMap { (from, c) -> current(from.second, c) }.associateBy { it.lang to it.word }
        val changed = ArrayList<ReviewCard>()
        cards = cards.map { c ->
            val n = new[c.lang to c.word] ?: return@map c
            c.copy(reading = n.reading, meaning = n.meaning, example = n.example, exampleZh = n.exampleZh).also { if (it != c) changed += it }
        }
        db.write { d -> changed.forEach { d.put(it) } }
        put("content", version)
    }

    companion object {
        /** A day ends at four in the morning: studying past midnight still belongs to the evening before. */
        fun dayOf(now: LocalDateTime): Long = now.minusHours(4).toLocalDate().toEpochDay()
    }

    // --------------------------------------------------------------------------------------------- app 0.6 and older

    /**
     * Up to 0.6 all progress sat in the preferences file "babel". It is taken over once; the file stays as it was, and
     * a copy goes to the `legacy` table. Japanese lesson numbers haven't changed. The Spanish and English courses were
     * laid out anew, so their lessons wait for [carryOver], which needs the course to be open.
     */
    private fun importOld(p: SharedPreferences) {
        if (db.all("SELECT 1 FROM kv WHERE key='imported'") { 1 }.isNotEmpty()) return
        db.inTransaction { d ->
            for ((k, v) in p.all) {
                val text = if (v is Set<*>) JsonArray(v.map { JsonPrimitive(it.toString()) }).toString() else v.toString()
                d.execSQL("INSERT OR REPLACE INTO legacy(key, value) VALUES(?,?)", arrayOf(k, text))
                if (k == "lang" || k == "new_per_day" || k.startsWith("book_") || k == "last_ja") d.set(k, text)
            }
            fun old(state: String, key: String) = p.getStringSet(key, null).orEmpty().filter { it.startsWith("ja.") }
                .forEach { d.execSQL("INSERT OR IGNORE INTO lesson(id, state, day, carried) VALUES(?,?,0,1)", arrayOf(it, state)) }
            old("done", "done"); old("skipped", "skipped")
            runCatching { Json.parseToJsonElement(p.getString("cards", "[]") ?: "[]") as JsonArray }.getOrNull()?.forEach { e ->
                val o = e as? JsonObject ?: return@forEach
                val from = o.s("s").orEmpty()
                val due = o["due"].str()?.toLongOrNull() ?: 0L
                val l = o.s("l") ?: "ja"
                val memory = Fsrs.fromLadder(o.int("lv") ?: 0, due)
                val moved = l != "ja" && from.startsWith("$l.")
                d.put(ReviewCard(o.s("w") ?: return@forEach, l, if (moved) "old:$from" else from, o.s("r").orEmpty(), o.s("m").orEmpty(),
                    o.s("x").orEmpty(), o.s("xz").orEmpty(), memory, o["ad"].str()?.toLongOrNull() ?: memory.last))
            }
            d.set("imported", "1")
        }
    }

    /** Second half of [importOld]: Spanish and English lessons done in the old course count for the ones that cover them now. */
    fun carryOver(units: Map<String, List<String>>, size: (String) -> Int) {
        if (kv["carried"] != null) return
        val old = db.all("SELECT key, value FROM legacy") { it.getString(0) to it.getString(1) }.toMap()
        fun ids(key: String) = old[key]?.let { v -> runCatching { (Json.parseToJsonElement(v) as JsonArray).mapNotNull { it.str() } }.getOrNull() }.orEmpty().filter { !it.startsWith("ja.") }
        fun now(id: String) = CourseMove.lessons(id, 6, units, size)
        val moved = ids("done").flatMap(::now).toSet()
        val later = ids("skipped").flatMap(::now).toSet() - moved
        val lasts = listOf("es", "en").mapNotNull { l -> old["last_$l"]?.let { now(it).lastOrNull() }?.let { l to it } }.toMap()
        val words = cards.filter { it.lessonId.startsWith("old:") }.map { it.copy(lessonId = now(it.lessonId.removePrefix("old:")).firstOrNull().orEmpty()) }
        done = done + moved; skipped = skipped + later; last = last + lasts
        if (words.isNotEmpty()) words.associateBy { it.lang to it.word }.let { w -> cards = cards.map { w[it.lang to it.word] ?: it } }
        kv["carried"] = "1"
        db.write { d ->
            moved.forEach { d.execSQL("INSERT OR IGNORE INTO lesson(id, state, day, carried) VALUES(?,'done',0,1)", arrayOf(it)) }
            later.forEach { d.execSQL("INSERT OR IGNORE INTO lesson(id, state, day, carried) VALUES(?,'skipped',0,1)", arrayOf(it)) }
            lasts.forEach { (l, id) -> d.set("last_$l", id) }
            words.forEach { d.put(it) }
            d.set("carried", "1")
        }
    }
}
