package com.babel.tower.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class DictEntry(
    val word: String,
    val reading: String,
    val senses: List<Pair<String, String>>,
    val examples: List<Pair<String, String>>,
    val note: String,
    val tag: String = "",
    val col: String = "",
) {
    val meaning: String get() = senses.joinToString("；") { it.second }
}

private val LATIN = Regex("\\p{L}+(?:['’-]\\p{L}+)*")
private val JA_FUNC = mapOf(
    "は" to "提示主题（读 wa）", "が" to "提示主语；表示转折“但是”", "を" to "提示宾语", "に" to "表示时间、地点、对象、目的", "で" to "表示动作地点、手段、原因",
    "と" to "和；引用内容；如果", "も" to "也；连……都", "の" to "的；名词化", "へ" to "表示方向（读 e）", "や" to "……和……等（列举）", "から" to "从；因为",
    "まで" to "到……为止", "より" to "比；从", "か" to "表示疑问；或者", "ね" to "句末，求同感", "よ" to "句末，提醒、告知", "ば" to "如果……（假定）",
    "ので" to "因为（客观原因）", "のに" to "却；明明……", "けど" to "但是", "けれど" to "但是", "が、" to "但是", "て" to "连接动作（て形）", "し" to "而且（并列理由）",
    "だけ" to "只；仅", "しか" to "只（后接否定）", "ほど" to "程度；越……越", "くらい" to "大约；程度", "ぐらい" to "大约；程度", "など" to "等等", "って" to "（口语）引用；说是",
)
private val PARTICLES = setOf("up", "down", "out", "off", "over", "away", "back", "through", "around", "along", "into", "apart", "aside", "forward")
private val FUNC_START = setOf("in", "on", "at", "by", "for", "with", "as", "of", "to", "from", "under", "out", "ahead", "instead", "according", "due", "so", "such", "even", "no", "all")

/** Word lists: ja/words.json, es/words.json, data/words.json (English). Loaded once per language. */
class Dictionary(context: Context) {
    private val assets = context.applicationContext.assets
    private val mutex = Mutex()
    private val cache = HashMap<String, List<DictEntry>>()
    private val byWord = HashMap<String, Map<String, DictEntry>>()
    private val full = FullDict(assets)
    private val phraseLists = HashMap<String, List<PhraseDef>>()
    private val bookLists = HashMap<String, Map<String, List<String>>>()

    /** The word books of a language (words.json "books"): book id → words in learning order. */
    suspend fun books(lang: String): Map<String, List<String>> { entries(lang); return bookLists[lang].orEmpty() }

    private class PhraseDef(val parts: List<String>, val base: String, val zh: String, val verb: Boolean, val col: Boolean)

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

    /** Course word list plus the full dictionary indexes a language needs for reading. */
    suspend fun prepare(lang: String) {
        val list = entries(lang)
        withContext(Dispatchers.IO) { if (lang == "ja") full.jaYomi(list.map { it.word }) }
    }

    /** Splits [text] into dictionary words and finds the set phrases in it. Call [prepare] first. */
    suspend fun textMap(lang: String, text: String): TextMap = withContext(Dispatchers.Default) {
        if (lang == "ja") TextMap(text, jaToks(text), jaPhrases(text)) else {
            val toks = LATIN.findAll(text).map { Tok(it.range.first, it.range.last + 1, it.value.lowercase()) }.toList()
            TextMap(text, toks, latinPhrases(lang, text, toks))
        }
    }

    /** The entry for a word in a text: course word list first, then the full dictionary, with inflections undone. */
    suspend fun find(lang: String, surface: String, base: String = surface, why: String = ""): DictEntry? = withContext(Dispatchers.IO) {
        val lex = byWord[lang].orEmpty()
        when (lang) {
            "ja" -> {
                JA_FUNC[surface]?.let { g -> if (lex[surface] == null) return@withContext DictEntry(surface, "", listOf("助词" to g), emptyList(), "") }
                if (surface.length == 1 && surface[0] in '\u3041'..'\u3096' && lex[surface] == null) return@withContext null
                val e = lex[base] ?: lex[surface] ?: full.jaEntries(base, "") ?: full.jaEntries(surface, "")
                    ?: full.jaScan(surface, 0, surface.length)?.takeIf { it.end == surface.length }?.let { t -> lex[t.base] ?: full.jaEntries(t.base, "") }
                e?.withWhy(if (e.word != surface && why.isNotEmpty()) "$surface：$why" else "")
            }
            "es" -> {
                for ((c, how) in full.esCands(surface)) {
                    val e = lex[c] ?: full.esEntry(c) ?: continue
                    return@withContext e.withWhy(if (c != surface.lowercase() && how.isNotEmpty()) "$surface：$how" else "")
                }
                null
            }
            else -> {
                for (c in full.enCands(surface)) {
                    lex[c]?.let { return@withContext it }
                    when (val raw = full.enRaw(c)) {
                        is JsonPrimitive -> { val t = raw.content; return@withContext lex[t] ?: full.enEntry(t) }
                        is JsonArray -> {
                            val b = raw.getOrNull(2).str().orEmpty()
                            return@withContext (if (b.isNotEmpty() && b != c) lex[b] else null) ?: full.enEntry(c)
                        }
                        else -> {}
                    }
                }
                null
            }
        }
    }

    /** A phrase as an entry: the course word list's own entry when it has one. */
    fun phraseEntry(lang: String, p: Phrase): DictEntry =
        byWord[lang]?.get(p.base) ?: DictEntry(p.base, "", listOf((if (p.col) "搭配" else "短语") to p.zh), emptyList(), "")

    private fun DictEntry.withWhy(w: String) = if (w.isEmpty()) this else copy(note = listOf(w, note).filter { it.isNotBlank() }.joinToString(" · "))

    private fun jaToks(text: String): List<Tok> {
        val out = ArrayList<Tok>()
        val bi = java.text.BreakIterator.getWordInstance(java.util.Locale.JAPANESE).apply { setText(text) }
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (!ch.isLetterOrDigit()) { i++; continue }
            var m = full.jaScan(text, i)
            if (m != null && m.end - m.start < 2 && !isKanji(text[i])) m = null
            if (m != null) { out += m; i = m.end; continue }
            val end = bi.following(i).let { if (it == java.text.BreakIterator.DONE || it <= i) i + 1 else it }
            out += Tok(i, end, text.substring(i, end))
            i = end
        }
        return out
    }

    private fun isKanji(c: Char) = c in '\u4e00'..'\u9fff' || c == '々' || c in '\u3400'..'\u4dbf'

    private fun jaPhrases(text: String): List<Phrase> {
        val out = ArrayList<Phrase>()
        fun pat(w0: String): Regex? {
            val w = w0.removePrefix("〜").replace(Regex("^[をがにでとはもの]"), "").trim()
            if (w.length < 3) return null
            val endV = w.last() in "うくぐすつぬぶむるい" && w.any(::isKanji)
            return Regex(Regex.escape(if (endV) w.dropLast(1) else w) + if (endV) "[ぁ-ゖ]{0,4}" else "")
        }
        fun firstZh(e: DictEntry) = e.senses.firstOrNull()?.second.orEmpty()
        val all = cache["ja"].orEmpty()
        for (e in all) {
            if (!(e.tag.contains("慣用句") || e.tag.contains("諺")) || e.word.none(::isKanji)) continue
            val re = pat(e.word) ?: continue
            re.findAll(text).forEach { out += Phrase(it.range.first, it.range.last + 1, e.word, firstZh(e), false) }
        }
        for (e in all) {
            if (Regex("慣用句|諺|四字熟語|オノマトペ").containsMatchIn(e.tag) || e.col.isBlank()) continue
            val w = e.word
            val stem = if (w.last() in '\u3041'..'\u3096' && w.any(::isKanji)) w.dropLast(1) else w
            if (stem.length < 2 || !text.contains(stem)) continue
            for (c in e.col.split('、', ',').map { it.trim() }.filter { it.length >= 3 && it.contains(stem) }) {
                val re = pat(c) ?: continue
                re.findAll(text).forEach { out += Phrase(it.range.first, it.range.last + 1, c.removePrefix("〜").replace(Regex("^[をがにでとはもの]"), ""), "$w：${firstZh(e)}", true) }
            }
        }
        return out.distinctBy { it.start to it.end }
    }

    private fun phraseDefs(lang: String): List<PhraseDef> = phraseLists.getOrPut(lang) {
        val lex = byWord[lang].orEmpty()
        val keys = LinkedHashSet<String>()
        lex.keys.filter { it.contains(' ') && it.length <= 40 && !it.contains('(') }.forEach { keys += it }
        if (lang == "en") keys += full.enPhrases()
        keys.mapNotNull { k ->
            val parts = k.lowercase().split(' ').map { it.trim('¿', '?', '¡', '!', '.', ',') }.filter { it.isNotEmpty() }
            if (parts.size < 2) return@mapNotNull null
            val e = lex[k] ?: if (lang == "en") full.enEntry(k) else null
            val zh = e?.senses?.firstOrNull()?.second?.replace(Regex("^([a-z]+\\.\\s*)+"), "").orEmpty()
            val head = parts[0]
            val verb = if (lang == "es") head.matches(Regex(".*(ar|er|ir|ír|arse|erse|irse)$"))
            else head == "be" || head in full.irrRev.values || lex[head]?.senses?.any { it.first.startsWith("v") || it.first.contains("动") } == true ||
                full.enEntry(head)?.senses?.any { it.first == "v." } == true
            val p = if (head == "be") parts.drop(1) else parts
            val col = lang == "en" && !(p.firstOrNull() in FUNC_START || (verb && p.getOrNull(1) in PARTICLES))
            PhraseDef(parts, e?.word ?: k, zh, verb, col)
        }
    }

    private fun latinPhrases(lang: String, text: String, toks: List<Tok>): List<Phrase> {
        val defs = phraseDefs(lang)
        val byHead = defs.groupBy { it.parts[0] }
        val out = ArrayList<Phrase>()
        for (i in toks.indices) {
            val t = toks[i].base
            val cands = if (lang == "es") full.esCands(t).map { it.first } else full.enCands(t)
            for (c in cands) for (d in byHead[c].orEmpty()) {
                if (c != t && !d.verb) continue
                var ok = true
                for (k in 1 until d.parts.size) {
                    val nx = toks.getOrNull(i + k)
                    if (nx == null || nx.base != d.parts[k] || text.substring(toks[i + k - 1].end, nx.start).isNotBlank()) { ok = false; break }
                }
                if (ok) out += Phrase(toks[i].start, toks[i + d.parts.size - 1].end, d.base, d.zh, d.col)
            }
        }
        return out.distinctBy { it.start to it.end }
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
        (root.obj("books"))?.let { b -> bookLists[lang] = b.mapValues { (_, v) -> v.strList() } }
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
            DictEntry(word, reading, senses, ex, note, a.getOrNull(3).str().orEmpty(), a.getOrNull(4).str().orEmpty())
        }
    }.getOrElse { emptyList() }
}
