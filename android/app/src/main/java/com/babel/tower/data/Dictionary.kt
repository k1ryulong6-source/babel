package com.babel.tower.data

import android.database.Cursor
import com.babel.core.JapaneseText
import com.babel.core.Kana
import com.babel.core.Latin
import com.babel.core.Phrase
import com.babel.core.PhraseDef
import com.babel.core.PhraseFinder
import com.babel.core.Speech
import com.babel.core.TextMap
import com.babel.core.WordIndex
import com.babel.core.rows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val JA_FUNC = mapOf(
    "は" to "提示主题（读 wa）", "が" to "提示主语；表示转折“但是”", "を" to "提示宾语", "に" to "表示时间、地点、对象、目的", "で" to "表示动作地点、手段、原因",
    "と" to "和；引用内容；如果", "も" to "也；连……都", "の" to "的；名词化", "へ" to "表示方向（读 e）", "や" to "……和……等（列举）", "から" to "从；因为",
    "まで" to "到……为止", "より" to "比；从", "か" to "表示疑问；或者", "ね" to "句末，求同感", "よ" to "句末，提醒、告知", "ば" to "如果……（假定）",
    "ので" to "因为（客观原因）", "のに" to "却；明明……", "けど" to "但是", "けれど" to "但是", "て" to "连接动作（て形）", "し" to "而且（并列理由）",
    "だけ" to "只；仅", "しか" to "只（后接否定）", "ほど" to "程度；越……越", "くらい" to "大约；程度", "ぐらい" to "大约；程度", "など" to "等等", "って" to "（口语）引用；说是",
)

/**
 * Word lists and dictionaries in content.db. Two layers per language: the word list the word books teach from (`lex`,
 * with examples) and the full dictionary behind it (`dict`). Everything is looked up on disk; only what cutting a text
 * into words needs is held in memory, from [prepare] on.
 */
class Dictionary(private val content: ContentDb) {
    private val mutex = Mutex()
    private val books = HashMap<String, Map<String, List<String>>>()
    private val phrases = HashMap<String, PhraseFinder>()
    private var japanese: JapaneseText? = null
    private var homographs: Set<String> = emptySet()
    private val readings = HashMap<String, List<String>>()

    /** The readings of a run of kanji, for judging answers typed in kana. Called where an answer is handed in; each run is read once. */
    val kana = Kana { run -> readings.getOrPut(run) { content.one("SELECT readings FROM kana WHERE run=?", run) { it.getString(0).split(' ') }.orEmpty() } }

    suspend fun loadHomographs() { homographs = withContext(Dispatchers.IO) { content.all("SELECT word FROM homograph") { it.getString(0) }.toHashSet() } }

    /** How to have [word] read aloud on its own. */
    fun spoken(lang: String, word: String, reading: String) = Speech.word(word, reading, lang == "ja" && word in homographs)

    /** The word books of a language: book id → words in learning order. */
    suspend fun books(lang: String): Map<String, List<String>> = mutex.withLock {
        books[lang] ?: withContext(Dispatchers.IO) {
            content.all("SELECT book, word FROM book WHERE lang=? ORDER BY book, ord", lang) { it.getString(0) to it.getString(1) }.groupBy({ it.first }, { it.second })
        }.also { books[lang] = it }
    }

    /** The word list's own entry for [word]. */
    suspend fun lookup(lang: String, word: String): DictEntry? = withContext(Dispatchers.IO) { lex(lang, word) }

    /** Many words at once, in the order asked; unknown ones are left out. */
    suspend fun lookup(lang: String, words: Collection<String>): List<DictEntry> = withContext(Dispatchers.IO) {
        val found = words.chunked(400).flatMap { part ->
            content.all("$LEX WHERE lang=? AND word IN (${part.joinToString(",") { "?" }})", lang, *part.toTypedArray(), row = ::lexRow)
        }.associateBy { it.word }
        words.mapNotNull { found[it] }
    }

    /** Gets ready to cut texts of [lang] into words. */
    suspend fun prepare(lang: String) = mutex.withLock {
        if (lang in phrases) return@withLock
        withContext(Dispatchers.IO) {
            if (lang == "ja") japanese = JapaneseText(WordIndex(content.blob("ja.index")))
            phrases[lang] = PhraseFinder(content.all("SELECT head, pattern, base, zh, bends, col FROM phrase WHERE lang=?", lang) {
                PhraseDef(it.getString(0), it.getString(1), it.getString(2), it.getString(3), it.getInt(4) == 1, it.getInt(5) == 1)
            })
        }
    }

    /** Splits [text] into dictionary words and finds the set phrases in it. */
    suspend fun textMap(lang: String, text: String): TextMap {
        prepare(lang)
        val finder = phrases.getValue(lang)
        if (lang == "ja") return withContext(Dispatchers.Default) { TextMap(text, japanese!!.words(text), finder.japanese(text)) }
        return withContext(Dispatchers.IO) {
            val toks = Latin.words(text)
            val bases = HashMap<String, Collection<String>>()
            TextMap(text, toks, finder.latin(text, toks) { w -> bases.getOrPut(w) { if (lang == "es") Latin.spanish(w, ::verbs).keys else Latin.english(w) } })
        }
    }

    /** The entry for a word in a text: the word list first, then the full dictionary, with inflections undone. */
    suspend fun find(lang: String, surface: String, base: String = surface, why: String = ""): DictEntry? {
        if (lang == "ja") prepare(lang)
        return withContext(Dispatchers.IO) {
            when (lang) {
                "ja" -> {
                    lex(lang, surface)?.takeIf { base == surface }?.let { return@withContext it }
                    JA_FUNC[surface]?.let { return@withContext DictEntry(surface, "", listOf("助词" to it), emptyList(), "") }
                    if (surface.length == 1 && JapaneseText.isHiragana(surface[0])) return@withContext null
                    val (b, how) = if (base != surface) base to why else japanese!!.base(surface) ?: (surface to "")
                    val e = lex(lang, b) ?: lex(lang, surface) ?: full(lang, b) ?: full(lang, surface)
                    e?.because(if (e.word != surface && how.isNotEmpty()) "$surface：$how" else "")
                }
                "es" -> Latin.spanish(surface, ::verbs).firstNotNullOfOrNull { (c, how) ->
                    (lex(lang, c) ?: full(lang, c))?.because(if (c != surface.lowercase() && how.isNotEmpty()) "$surface：$how" else "")
                }
                else -> Latin.english(surface).firstNotNullOfOrNull { c -> lex(lang, c) ?: full(lang, c) }
            }
        }
    }

    /** A phrase as an entry: the word list's own when it has one. */
    suspend fun phraseEntry(lang: String, p: Phrase): DictEntry =
        lookup(lang, p.base) ?: DictEntry(p.base, "", listOf((if (p.col) "搭配" else "短语") to p.zh), emptyList(), "")

    /** Words matching what was typed: the word itself, words starting with it, then words containing it or meaning it. */
    suspend fun search(lang: String, query: String, limit: Int = 100): List<DictEntry> = withContext(Dispatchers.IO) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return@withContext content.all("$LEX WHERE lang=? ORDER BY ord LIMIT 30", lang, row = ::lexRow)
        val like = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val out = LinkedHashMap<String, DictEntry>()
        content.all(
            "$LEX WHERE lang=?1 AND (word LIKE ?2 ESCAPE '\\' OR reading LIKE ?2 ESCAPE '\\' OR senses LIKE ?2 ESCAPE '\\') " +
                "ORDER BY CASE WHEN lower(word)=?3 OR reading=?3 THEN 0 WHEN word LIKE ?4 ESCAPE '\\' OR reading LIKE ?4 ESCAPE '\\' THEN 1 ELSE 2 END, length(word), ord LIMIT $limit",
            lang, "%$like%", q, "$like%", row = ::lexRow,
        ).forEach { out[it.word] = it }
        // the full dictionary by its beginning, which its key finds directly
        if (out.size < limit) content.all("SELECT word, reading, senses, base FROM dict WHERE lang=? AND word>=? AND word<? AND senses<>'[]' ORDER BY length(word), word LIMIT ${limit - out.size}",
            lang, q, q + "\uffff", row = ::dictRow).forEach { out.putIfAbsent(it.word, it) }
        out.values.sortedBy { if (it.word.lowercase() == q) 0 else 1 }
    }

    // --------------------------------------------------------------------------------------------------------- rows

    private fun lex(lang: String, w: String) = content.one("$LEX WHERE lang=? AND word=?", lang, w, row = ::lexRow)

    /** An entry of the full dictionary; one that only points to its base form gives the base form. */
    private fun full(lang: String, w: String): DictEntry? {
        val (e, base) = content.one("SELECT word, reading, senses, base FROM dict WHERE lang=? AND word=?", lang, w) { dictRow(it) to it.getString(3) } ?: return null
        val b = if (base.isEmpty()) null else lex(lang, base) ?: if (e.senses.isEmpty()) content.one("SELECT word, reading, senses, base FROM dict WHERE lang=? AND word=?", lang, base, row = ::dictRow) else null
        return b ?: e.takeIf { it.senses.isNotEmpty() }
    }

    private fun verbs(form: String) = content.all("SELECT base, why FROM form WHERE lang='es' AND form=?", form) { it.getString(0) to it.getString(1) }

    private fun DictEntry.because(w: String) = if (w.isEmpty()) this else copy(note = listOf(w, note).filter { it.isNotBlank() }.joinToString(" · "))

    private companion object {
        const val LEX = "SELECT word, reading, senses, ex, note, tag, col FROM lex"
        fun pairs(json: String) = Json.parseToJsonElement(json).rows().map { it[0] to it.getOrElse(1) { "" } }
        fun lexRow(c: Cursor) = DictEntry(c.getString(0), c.getString(1), pairs(c.getString(2)), pairs(c.getString(3)), c.getString(4), c.getString(5), c.getString(6))
        fun dictRow(c: Cursor) = DictEntry(c.getString(0), c.getString(1), pairs(c.getString(2)), emptyList(), "")
    }
}
