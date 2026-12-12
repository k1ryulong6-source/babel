package com.babel.tower.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

/** One word waiting to be "repaired" (spaced review). Meaning is a snapshot taken when the lesson was laid. */
data class ReviewCard(
    val word: String,
    val lang: String,
    val lessonId: String,
    val reading: String,
    val meaning: String,
    val example: String,
    val exampleZh: String,
    val level: Int,
    val due: Long,
    /** epoch day the word was first learned */
    val added: Long = 0,
)

/** Learner progress, kept in SharedPreferences as small JSON blobs. All state is Compose-observable. */
class Progress(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("babel", Context.MODE_PRIVATE)

    var lang by mutableStateOf(prefs.getString("lang", "ja") ?: "ja")
        private set
    var done by mutableStateOf(prefs.getStringSet("done", emptySet())!!.toSet())
        private set
    var cards by mutableStateOf(loadCards())
        private set
    /** Lessons put off with 「以后再学」: they stay as empty slots until learned. */
    var skipped by mutableStateOf(prefs.getStringSet("skipped", emptySet())!!.toSet())
        private set

    /** Last lesson laid per language: the tower and 「砌砖」 carry on from there (so jumping ahead sticks). */
    var last by mutableStateOf(Langs.order.associateWith { prefs.getString("last_$it", null) }.filterValues { it != null }.mapValues { it.value!! })
        private set

    /** Word book being learned per language (背单词), and how many new words a day. */
    fun book(l: String): String? = prefs.getString("book_$l", null)
    fun setBook(l: String, b: String) { prefs.edit().putString("book_$l", b).apply(); bookTick++ }
    var bookTick by mutableStateOf(0)
        private set
    var newPerDay by mutableStateOf(prefs.getInt("new_per_day", 10))
        private set
    fun changeNewPerDay(n: Int) { newPerDay = n; prefs.edit().putInt("new_per_day", n).apply() }
    /** New words learned today in [l]. */
    fun learnedToday(l: String): Int = cards.count { it.lang == l && it.lessonId.startsWith("book:") && it.added == today() }

    fun skip(lessonId: String) {
        skipped = skipped + lessonId
        prefs.edit().putStringSet("skipped", skipped).apply()
    }

    /** Adds words picked while reading; returns how many were new. */
    fun addCards(newCards: List<ReviewCard>): Int {
        val have = cards.map { it.lang + "|" + it.word }.toHashSet()
        val fresh = newCards.filter { have.add(it.lang + "|" + it.word) }
        if (fresh.isNotEmpty()) { cards = cards + fresh; saveCards() }
        return fresh.size
    }

    fun hasCard(lang: String, word: String) = cards.any { it.lang == lang && it.word == word }

    fun today(): Long = LocalDate.now().toEpochDay()

    fun dueCards(l: String = lang): List<ReviewCard> = cards.filter { it.lang == l && it.due <= today() }

    fun crackedLessons(l: String = lang): Set<String> = dueCards(l).map { it.lessonId }.filter { !it.startsWith("book:") }.toSet()

    fun setLanguage(code: String) {
        lang = code
        prefs.edit().putString("lang", code).apply()
    }

    fun completeLesson(lessonId: String, newCards: List<ReviewCard>) {
        done = done + lessonId
        val l = lessonId.substringBefore('.')
        last = last + (l to lessonId)
        prefs.edit().putString("last_$l", lessonId).apply()
        if (lessonId in skipped) { skipped = skipped - lessonId; prefs.edit().putStringSet("skipped", skipped).apply() }
        val have = cards.map { it.lang + "|" + it.word }.toHashSet()
        cards = cards + newCards.filter { have.add(it.lang + "|" + it.word) }
        prefs.edit().putStringSet("done", done).apply()
        saveCards()
    }

    /** A cracked lesson learned again: its due words count as repaired. */
    fun repairLesson(lessonId: String) {
        dueCards(lessonId.substringBefore('.')).filter { it.lessonId == lessonId }.forEach { grade(it, 2) }
    }

    /** grade: 0 = forgot, 1 = fuzzy, 2 = remembered. Intervals 1/3/7/15/30 days. */
    fun grade(card: ReviewCard, grade: Int) {
        val lv = when (grade) {
            2 -> (card.level + 1).coerceAtMost(INTERVALS.size - 1)
            1 -> card.level
            else -> 0
        }
        val days = if (grade == 0) 1 else INTERVALS[lv]
        val updated = card.copy(level = lv, due = today() + days)
        cards = cards.map { if (it.lang == card.lang && it.word == card.word) updated else it }
        saveCards()
    }

    private fun loadCards(): List<ReviewCard> = runCatching {
        val arr = Json.parseToJsonElement(prefs.getString("cards", "[]") ?: "[]") as JsonArray
        arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            ReviewCard(
                word = o.s("w") ?: return@mapNotNull null,
                lang = o.s("l") ?: "ja",
                lessonId = o.s("s").orEmpty(),
                reading = o.s("r").orEmpty(),
                meaning = o.s("m").orEmpty(),
                example = o.s("x").orEmpty(),
                exampleZh = o.s("xz").orEmpty(),
                level = o.int("lv") ?: 0,
                due = o["due"].str()?.toLongOrNull() ?: 0L,
                added = o["ad"].str()?.toLongOrNull() ?: 0L,
            )
        }
    }.getOrElse { emptyList() }

    private fun saveCards() {
        val arr = JsonArray(cards.map {
            JsonObject(
                mapOf(
                    "w" to JsonPrimitive(it.word), "l" to JsonPrimitive(it.lang), "s" to JsonPrimitive(it.lessonId),
                    "r" to JsonPrimitive(it.reading), "m" to JsonPrimitive(it.meaning), "x" to JsonPrimitive(it.example),
                    "xz" to JsonPrimitive(it.exampleZh), "lv" to JsonPrimitive(it.level), "due" to JsonPrimitive(it.due), "ad" to JsonPrimitive(it.added),
                )
            )
        })
        prefs.edit().putString("cards", arr.toString()).apply()
    }

    companion object {
        val INTERVALS = intArrayOf(1, 3, 7, 15, 30)
    }
}
