package com.babel.tower.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

data class DictEntry(
    val word: String,
    val reading: String,
    val senses: List<Pair<String, String>>,
    val examples: List<Pair<String, String>>,
    val note: String,
) {
    val meaning: String get() = senses.joinToString("；") { it.second }
}

/** Word lists: ja/words.json, es/words.json, data/words.json (English). Loaded once per language. */
class Dictionary(context: Context) {
    private val assets = context.applicationContext.assets
    private val mutex = Mutex()
    private val cache = HashMap<String, List<DictEntry>>()
    private val byWord = HashMap<String, Map<String, DictEntry>>()

    private fun path(lang: String) = when (lang) {
        "ja" -> "ja/words.json"
        "es" -> "es/words.json"
        else -> "data/words.json"
    }

    suspend fun entries(lang: String): List<DictEntry> = mutex.withLock {
        cache[lang] ?: withContext(Dispatchers.IO) { load(lang) }.also {
            cache[lang] = it
            byWord[lang] = it.associateBy { e -> e.word }
        }
    }

    suspend fun lookup(lang: String, word: String): DictEntry? {
        entries(lang)
        return byWord[lang]?.get(word)
    }

    /**
     * The dictionary word under [offset] in [text] (word list must be loaded with [entries] first).
     * Japanese: longest word in the list covering the position; Spanish/English: the letters around it,
     * with simple inflection endings stripped.
     */
    fun wordAt(lang: String, text: String, offset: Int): Pair<IntRange, DictEntry?>? {
        val map = byWord[lang] ?: return null
        if (offset !in text.indices) return null
        if (lang == "ja") {
            var best: Pair<IntRange, DictEntry>? = null
            for (start in maxOf(0, offset - 7)..offset) {
                for (end in minOf(text.length, start + 8) downTo offset + 1) {
                    val w = text.substring(start, end)
                    val e = map[w] ?: continue
                    if (best == null || w.length > best.first.count()) best = (start until end) to e
                    break
                }
            }
            return best ?: if (text[offset].isLetter()) (offset..offset) to null else null
        }
        if (!text[offset].isLetter()) return null
        var a = offset; var b = offset
        while (a > 0 && (text[a - 1].isLetter() || text[a - 1] == '\'')) a--
        while (b < text.length - 1 && (text[b + 1].isLetter() || text[b + 1] == '\'')) b++
        val w = text.substring(a, b + 1).lowercase().trim('\'')
        val tries = listOf(w, w.removeSuffix("s"), w.removeSuffix("es"), w.removeSuffix("ed"), w.removeSuffix("d"),
            w.removeSuffix("ing"), w.removeSuffix("ing") + "e", w.removeSuffix("ly"), w.removeSuffix("ies") + "y", w.removeSuffix("ied") + "y")
        return (a..b) to tries.firstNotNullOfOrNull { map[it] }
    }

    suspend fun search(lang: String, query: String, limit: Int = 100): List<DictEntry> {
        val q = query.trim().lowercase()
        val all = entries(lang)
        if (q.isEmpty()) return all.take(30)
        return withContext(Dispatchers.Default) {
            val exact = ArrayList<DictEntry>()
            val prefix = ArrayList<DictEntry>()
            val contains = ArrayList<DictEntry>()
            for (e in all) {
                val w = e.word.lowercase()
                val r = e.reading.lowercase()
                when {
                    w == q || r == q -> exact += e
                    w.startsWith(q) || r.startsWith(q) -> prefix += e
                    contains.size < limit && (w.contains(q) || e.meaning.contains(q)) -> contains += e
                }
            }
            (exact + prefix.sortedBy { it.word.length } + contains).take(limit)
        }
    }

    private fun load(lang: String): List<DictEntry> = runCatching {
        val text = assets.open(path(lang)).use { it.readBytes().toString(Charsets.UTF_8) }
        val root = Json.parseToJsonElement(text) as JsonObject
        val e = root.obj("e") ?: return emptyList()
        e.mapNotNull { (word, v) ->
            val a = v as? JsonArray ?: return@mapNotNull null
            val reading = Langs.displayReading(lang, a.getOrNull(0).str().orEmpty())
            val senses = (a.getOrNull(1) as? JsonArray)?.mapNotNull { s ->
                val row = s.strList()
                when (row.size) {
                    0 -> null
                    1 -> "" to row[0]
                    else -> row[0] to row[1]
                }
            } ?: emptyList()
            val ex = (a.getOrNull(2) as? JsonArray)?.mapNotNull { x ->
                val row = positional(x)
                if (row.isEmpty() || row[0].isBlank()) null else row[0] to row.getOrElse(1) { "" }
            } ?: emptyList()
            val note = a.drop(3).mapNotNull { it.str()?.takeIf { s -> s.isNotBlank() && s.length > 2 } }.joinToString(" · ")
            DictEntry(word, reading, senses, ex, note)
        }
    }.getOrElse { emptyList() }
}
