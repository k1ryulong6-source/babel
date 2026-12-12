package com.babel.tower.data

import android.content.res.AssetManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.text.Normalizer

/** A word in a text: [start, end) of the surface, its dictionary form and, for Japanese, how it was inflected. */
data class Tok(val start: Int, val end: Int, val base: String, val why: String = "")

/** A set phrase or collocation found in a text. [col] = 固定搭配, otherwise 短语/惯用句. */
data class Phrase(val start: Int, val end: Int, val base: String, val zh: String, val col: Boolean)

/** Words and phrases of one text, ready for tap and long-press lookups. */
class TextMap(val text: String, val toks: List<Tok>, val phrases: List<Phrase>) {
    fun tokAt(off: Int): Tok? {
        var lo = 0; var hi = toks.size - 1
        while (lo <= hi) {
            val m = (lo + hi) ushr 1
            val t = toks[m]
            when {
                off < t.start -> hi = m - 1
                off >= t.end -> lo = m + 1
                else -> return t
            }
        }
        return null
    }

    fun nearTok(off: Int): Tok? = tokAt(off) ?: tokAt(off - 1) ?: tokAt(off + 1)

    fun phraseAt(off: Int): Phrase? = phrases.filter { off >= it.start && off < it.end }.maxByOrNull { it.end - it.start }

    fun toksIn(a: Int, b: Int) = toks.filter { it.start >= a && it.end <= b }
    fun phrasesIn(a: Int, b: Int) = phrases.filter { it.start >= a && it.end <= b }
}

internal fun deacc(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("[́̈]"), "").let { Normalizer.normalize(it, Normalizer.Form.NFC) }

internal fun fnv(s: String): Long {
    var h = 0x811c9dc5L
    for (b in s.toByteArray(Charsets.UTF_8)) {
        h = h xor (b.toLong() and 0xff)
        h = (h * 0x01000193L) and 0xffffffffL
    }
    return h
}

private val KJ = Regex("[一-鿿々〆ヶ㐀-䶿]")
private fun isWordCh(c: Char) = c in '぀'..'ヿ' || c == 'ー' || c in '一'..'鿿' || c == '々' || c == '〆' || c == 'ヶ' ||
    c in '㐀'..'䶿' || c in 'Ａ'..'Ｚ' || c in 'ａ'..'ｚ' || c in '０'..'９' || c.isLetterOrDigit()

/** Japanese de-inflection rules (after Yomichan): surface ending → dictionary ending. */
internal object Dein {
    class Rule(val from: String, val to: String, val ins: List<String>, val out: String, val why: String)
    class Cand(val t: String, val type: String, val why: List<String>)

    private val byLast: Map<String, List<Rule>>

    init {
        val r = ArrayList<Rule>()
        fun add(from: String, to: String, ins: List<String>, o: String, why: String) { r += Rule(from, to, ins, o, why) }
        val v5 = listOf(
            listOf("う", "わ", "い", "え", "お"), listOf("く", "か", "き", "け", "こ"), listOf("ぐ", "が", "ぎ", "げ", "ご"),
            listOf("す", "さ", "し", "せ", "そ"), listOf("つ", "た", "ち", "て", "と"), listOf("ぬ", "な", "に", "ね", "の"),
            listOf("ぶ", "ば", "び", "べ", "ぼ"), listOf("む", "ま", "み", "め", "も"), listOf("る", "ら", "り", "れ", "ろ"),
        )
        val te5 = mapOf("う" to "って", "く" to "いて", "ぐ" to "いで", "す" to "して", "つ" to "って", "ぬ" to "んで", "ぶ" to "んで", "む" to "んで", "る" to "って")
        val ta5 = mapOf("う" to "った", "く" to "いた", "ぐ" to "いだ", "す" to "した", "つ" to "った", "ぬ" to "んだ", "ぶ" to "んだ", "む" to "んだ", "る" to "った")
        val any = listOf("*")
        fun l(vararg s: String) = s.toList()
        add("ない", "る", l("*", "adj-i"), "v1", "否定"); add("ず", "る", any, "v1", "否定"); add("ぬ", "る", any, "v1", "否定")
        for (v in v5) { add(v[1] + "ない", v[0], l("*", "adj-i"), "v5", "否定"); add(v[1] + "ず", v[0], any, "v5", "否定"); add(v[1] + "ぬ", v[0], any, "v5", "否定") }
        add("こない", "くる", l("*", "adj-i"), "vk", "否定"); add("しない", "する", l("*", "adj-i"), "vs", "否定"); add("せず", "する", any, "vs", "否定"); add("こず", "くる", any, "vk", "否定")
        add("くない", "い", l("*", "adj-i"), "adj-i", "否定")
        add("た", "る", l("*", "ta"), "v1", "過去"); add("て", "る", l("*", "te"), "v1", "て形")
        for ((u, f) in ta5) { add(f, u, l("*", "ta"), "v5", "過去"); add(te5.getValue(u), u, l("*", "te"), "v5", "て形") }
        add("った", "く", l("*", "ta"), "v5", "過去"); add("って", "く", l("*", "te"), "v5", "て形")
        add("きた", "くる", l("*", "ta"), "vk", "過去"); add("きて", "くる", l("*", "te"), "vk", "て形")
        add("した", "する", l("*", "ta"), "vs", "過去"); add("して", "する", l("*", "te"), "vs", "て形")
        add("かった", "い", l("*", "ta"), "adj-i", "過去"); add("くて", "い", l("*", "te"), "adj-i", "て形")
        add("たら", "た", any, "ta", "仮定"); add("だら", "だ", any, "ta", "仮定"); add("たり", "た", any, "ta", "並列"); add("だり", "だ", any, "ta", "並列")
        add("ずに", "ず", any, "*", "否定"); add("ずにいる", "ず", l("*", "v1"), "*", "否定継続"); add("ずには", "ず", any, "*", "否定")
        add("ても", "て", any, "te", "逆接"); add("でも", "で", any, "te", "逆接")
        for ((aux, t, why) in listOf(
            Triple("いる", "v1", "継続"), Triple("る", "v1", "継続"), Triple("おく", "v5", "準備"), Triple("しまう", "v5", "完了"), Triple("ある", "v5", "結果"),
            Triple("いく", "v5", "進行"), Triple("くる", "vk", "変化"), Triple("くれる", "v1", "授受"), Triple("もらう", "v5", "授受"), Triple("あげる", "v1", "授受"),
            Triple("いただく", "v5", "授受"), Triple("ほしい", "adj-i", "願望"), Triple("みる", "v1", "試み"),
        )) { add("て$aux", "て", l("*", t), "te", why); add("で$aux", "で", l("*", t), "te", why) }
        add("ちゃう", "て", l("*", "v5"), "te", "完了"); add("じゃう", "で", l("*", "v5"), "te", "完了")
        add("ます", "る", l("*", "masu"), "v1", "丁寧")
        for (v in v5) add(v[2] + "ます", v[0], l("*", "masu"), "v5", "丁寧")
        add("きます", "くる", l("*", "masu"), "vk", "丁寧"); add("します", "する", l("*", "masu"), "vs", "丁寧")
        for ((f, why) in listOf("ません" to "否定", "ました" to "過去", "ましょう" to "意向", "まして" to "て形", "ませんでした" to "過去否定")) add(f, "ます", any, "masu", why)
        add("られる", "る", l("*", "v1"), "v1", "受身・可能"); add("させる", "る", l("*", "v1"), "v1", "使役")
        for (v in v5) {
            add(v[3] + "る", v[0], l("*", "v1"), "v5", "可能")
            add(v[1] + "れる", v[0], l("*", "v1"), "v5", "受身")
            add(v[1] + "せる", v[0], l("*", "v1"), "v5", "使役")
            add(v[1] + "される", v[0], l("*", "v1"), "v5", "使役受身")
        }
        add("こられる", "くる", l("*", "v1"), "vk", "受身・可能"); add("こさせる", "くる", l("*", "v1"), "vk", "使役")
        add("される", "する", l("*", "v1"), "vs", "受身"); add("させる", "する", l("*", "v1"), "vs", "使役"); add("させられる", "する", l("*", "v1"), "vs", "使役受身")
        add("させられる", "る", l("*", "v1"), "v1", "使役受身")
        add("よう", "る", any, "v1", "意向"); add("ろ", "る", any, "v1", "命令"); add("れば", "る", any, "v1", "仮定")
        for (v in v5) { add(v[4] + "う", v[0], any, "v5", "意向"); add(v[3], v[0], any, "v5", "命令"); add(v[3] + "ば", v[0], any, "v5", "仮定") }
        add("こよう", "くる", any, "vk", "意向"); add("しよう", "する", any, "vs", "意向"); add("しろ", "する", any, "vs", "命令"); add("せよ", "する", any, "vs", "命令")
        add("くれば", "くる", any, "vk", "仮定"); add("すれば", "する", any, "vs", "仮定"); add("ければ", "い", any, "adj-i", "仮定")
        for ((suf, it, why) in listOf(
            Triple("たい", "adj-i", "願望"), Triple("ながら", "*", "同時"), Triple("そう", "*", "様態"), Triple("すぎる", "v1", "過度"), Triple("やすい", "adj-i", "容易"),
            Triple("にくい", "adj-i", "困難"), Triple("がたい", "adj-i", "困難"), Triple("つつ", "*", "同時"), Triple("たがる", "v5", "願望"), Triple("", "*", "連用形"),
        )) {
            val ins = if (it == "*") any else l("*", it)
            if (suf.isNotEmpty()) add(suf, "る", ins, "v1", why)
            for (v in v5) add(v[2] + suf, v[0], ins, "v5", why)
            add("き$suf", "くる", ins, "vk", why); add("し$suf", "する", ins, "vs", why)
        }
        add("そう", "い", any, "adj-i", "様態"); add("すぎる", "い", l("*", "v1"), "adj-i", "過度"); add("さ", "い", any, "adj-i", "名詞化"); add("く", "い", any, "adj-i", "連用"); add("げ", "い", any, "adj-i", "様子")
        add("する", "", l("*", "vs"), "vsn", "サ変")
        byLast = r.groupBy { it.from.takeLast(1) }
    }

    fun run(src: String): List<Cand> {
        val out = arrayListOf(Cand(src, "*", emptyList()))
        val seen = hashSetOf("$src|*")
        var q = 0
        while (q < out.size && q < 80) {
            val cur = out[q++]
            if (cur.why.size >= 6) continue
            val rules = byLast[cur.t.takeLast(1)].orEmpty() + byLast[""].orEmpty()
            for (r in rules) {
                if (!cur.t.endsWith(r.from) || cur.type !in r.ins) continue
                val t = cur.t.substring(0, cur.t.length - r.from.length) + r.to
                if (t.isEmpty()) continue
                if (!seen.add("$t|${r.out}")) continue
                out += Cand(t, r.out, listOf(r.why) + cur.why)
            }
        }
        return out
    }

    fun typeOK(type: String, cls: List<String>): Boolean = when (type) {
        "*" -> true
        "v1" -> "v1" in cls || "vz" in cls
        "v5" -> cls.any { it.startsWith("v5") }
        "vk" -> "vk" in cls
        "vs" -> "vs-i" in cls || "vs-s" in cls
        "vsn" -> "vs" in cls
        "adj-i" -> "adj-i" in cls || "adj-ix" in cls
        else -> false
    }
}

/**
 * The full dictionaries bundled with the app, beyond the course word lists:
 * Japanese JMdict shards (ja/d, Chinese senses in ja/z) with the reading index ja/yomi.txt;
 * Spanish es/dict with the verb tables es/conj.json; English ECDICT (en/dict).
 */
internal class FullDict(private val assets: AssetManager) {
    class Y(val r: String, val c: List<String>, val p: Boolean)

    private var yomi: HashMap<String, Y>? = null
    private var esRev: HashMap<String, MutableList<Pair<String, String>>>? = null
    private val shards = HashMap<String, JsonObject>()

    private fun json(path: String): JsonObject? = shards.getOrPut(path) {
        runCatching { Json.parseToJsonElement(assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }) as JsonObject }.getOrElse { JsonObject(emptyMap()) }
    }.takeIf { it.isNotEmpty() }

    @Synchronized fun jaYomi(extra: Collection<String>): HashMap<String, Y> = yomi ?: HashMap<String, Y>(160_000).also { m ->
        runCatching {
            assets.open("ja/yomi.txt").bufferedReader().useLines { lines ->
                for (ln in lines) {
                    val p = ln.split('\t')
                    val s = p.getOrNull(0).orEmpty()
                    if (s.isEmpty()) continue
                    val c = p.getOrNull(2).orEmpty()
                    m[s] = Y(p.getOrNull(1)?.ifEmpty { s } ?: s, if (c.isEmpty()) emptyList() else c.split(','), p.getOrNull(3) == "1")
                }
            }
        }
        for (w in extra) if (w !in m && !w.contains(' ')) m[w] = Y(w, emptyList(), true)
        yomi = m
    }

    /** Longest dictionary word starting at [i], de-inflected. */
    fun jaScan(text: String, i: Int, maxL: Int = 14): Tok? {
        val y = yomi ?: return null
        for (len in minOf(maxL, text.length - i) downTo 1) {
            val s = text.substring(i, i + len)
            if (!isWordCh(s.last())) continue
            for (c in Dein.run(s)) {
                val hit = y[c.t] ?: continue
                if (Dein.typeOK(c.type, hit.c)) return Tok(i, i + len, c.t, c.why.joinToString("・"))
            }
        }
        return null
    }

    fun jaEntries(word: String, why: String): DictEntry? {
        val i = (fnv(word) % 64).toInt()
        val d = json("ja/d/$i.json") ?: return null
        val v = d[word] as? JsonArray ?: return null
        val list = ArrayList<Triple<String, Int, JsonArray>>()
        for ((k, x) in v.withIndex()) {
            if (x is JsonPrimitive) {
                val tgt = x.content
                val d2 = json("ja/d/${(fnv(tgt) % 64).toInt()}.json") ?: continue
                (d2[tgt] as? JsonArray)?.forEachIndexed { j, y ->
                    val ya = y as? JsonArray ?: return@forEachIndexed
                    if (ya.getOrNull(0).strList().contains(word) || ya.getOrNull(1).strList().contains(word)) list += Triple(tgt, j, ya)
                }
            } else if (x is JsonArray) list += Triple(word, k, x)
        }
        if (list.isEmpty()) return null
        val senses = ArrayList<Pair<String, String>>()
        var reading = ""
        for ((key, idx, e) in list.take(2)) {
            if (reading.isEmpty()) reading = e.getOrNull(1).strList().firstOrNull().orEmpty()
            val zh = (json("ja/z/${(fnv(key) % 64).toInt()}.json")?.get(key) as? JsonObject)?.get(idx.toString()) as? JsonArray
            if (zh != null) zh.forEach { s -> val r = s.strList(); if (r.size >= 2) senses += r[0] to r[1] }
            else (e.getOrNull(2) as? JsonArray)?.forEach { s -> val r = s.strList(); if (r.size >= 2) senses += r[0] to r[1] }
        }
        return DictEntry(word, if (reading == word) "" else reading, senses.take(5), emptyList(), why)
    }

    // ---------- Spanish ----------
    @Synchronized private fun esRev(): HashMap<String, MutableList<Pair<String, String>>> = esRev ?: HashMap<String, MutableList<Pair<String, String>>>().also { rev ->
        val conj = json("es/conj.json") ?: JsonObject(emptyMap())
        val names = mapOf("pres" to "现在时", "indef" to "简单过去时", "imperf" to "未完成过去时", "fut" to "将来时", "cond" to "条件式", "subj" to "虚拟现在时", "perf" to "现在完成时")
        val pers = listOf("yo", "tú", "él", "nosotros", "vosotros", "ellos")
        for ((v, o) in conj) {
            val obj = o as? JsonObject ?: continue
            for ((t, zh) in names) positional(obj[t]).forEachIndexed { p, f ->
                if (f.isBlank()) return@forEachIndexed
                val k = f.lowercase().replace(Regex("^(me|te|se|nos|os|he|has|ha|hemos|habéis|han) "), "")
                rev.getOrPut(k) { ArrayList() } += v to "$v 的$zh（${pers.getOrElse(p) { "" }}）"
            }
            obj["part"].str()?.let { rev.getOrPut(it.lowercase()) { ArrayList() } += v to "$v 的过去分词" }
            obj["ger"].str()?.let { rev.getOrPut(it.lowercase()) { ArrayList() } += v to "$v 的副动词" }
        }
        esRev = rev
    }

    private val esEnd = listOf(
        "aríamos", "eríamos", "iríamos", "ábamos", "aremos", "eremos", "iremos", "aríais", "eríais", "iríais", "asteis", "isteis", "ieron", "arían", "erían", "irían",
        "aréis", "eréis", "iréis", "aban", "abas", "abais", "íamos", "íais", "aron", "aste", "iste", "ando", "iendo", "yendo", "arán", "erán", "irán", "aría", "ería", "iría",
        "arías", "erías", "irías", "ados", "adas", "idos", "idas", "aba", "ían", "ías", "aré", "eré", "iré", "arás", "erás", "irás", "ará", "erá", "irá",
        "amos", "emos", "imos", "áis", "éis", "ís", "ado", "ada", "ido", "ida", "ía", "ió", "as", "es", "an", "en", "é", "ó", "í", "a", "e", "o",
    )
    private val clitic = Regex("(me|te|se|nos|os|lo|la|los|las|le|les)$")

    fun esCands(w0: String): List<Pair<String, String>> {
        val w = w0.lowercase()
        val out = LinkedHashMap<String, String>()
        fun add(s: String, why: String = "") { if (s.length >= 2 && s !in out) out[s] = why }
        add(w)
        esRev()[w]?.forEach { (v, why) -> add(v, why) }
        if (w.endsWith("ces")) add(w.dropLast(3) + "z", "复数")
        if (w.endsWith("es")) add(w.dropLast(2), "复数")
        if (w.endsWith("s")) add(w.dropLast(1), "复数")
        if (w.endsWith("as")) add(w.dropLast(2) + "o", "阴性复数")
        if (w.endsWith("a")) add(w.dropLast(1) + "o", "阴性")
        if (w.endsWith("ísimo") || w.endsWith("ísima")) add(w.dropLast(5) + "o", "最高级")
        // infinitive / gerund with pronouns attached: dámelo, levantarse
        var x = w
        repeat(2) { clitic.find(x)?.let { m -> val s = x.dropLast(m.value.length); if (s.endsWith("r") || s.endsWith("ndo") || s.length > 3) { x = s; add(deacc(s), "带代词") } } }
        if (x.endsWith("ndo")) add(deacc(x), "")
        for (e in esEnd) if (x.endsWith(e) && x.length > e.length + 1) {
            val stem = x.dropLast(e.length)
            val stems = linkedSetOf(stem, stem.replace(Regex("ie(?=[^aeiou]*$)"), "e"), stem.replace(Regex("ue(?=[^aeiou]*$)"), "o"), stem.replace(Regex("i(?=[^aeiou]*$)"), "e"),
                stem.replace(Regex("zc$"), "c"), stem.replace(Regex("qu$"), "c"), stem.replace(Regex("gu$"), "g"), stem.replace(Regex("j$"), "g"), stem.replace(Regex("y$"), ""))
            for (s in stems) for (inf in listOf("ar", "er", "ir")) add(deacc(s) + inf, "变位")
        }
        return out.map { it.key to it.value }
    }

    fun esEntry(word: String): DictEntry? {
        val c = deacc(word).firstOrNull()?.lowercaseChar() ?: return null
        val shard = json("es/dict/${if (c in 'a'..'z') c else '_'}.json") ?: return null
        val v = shard[word] as? JsonArray ?: return null
        val senses = (v.getOrNull(1) as? JsonArray)?.mapNotNull { s -> val r = s.strList(); if (r.size >= 2) r[0] to r[1] else null }.orEmpty()
        return DictEntry(word, Langs.displayReading("es", v.getOrNull(0).str().orEmpty()), senses, emptyList(), "")
    }

    // ---------- English ----------
    private val irr = mapOf(
        "be" to "is am are was were been being", "take" to "took taken", "make" to "made", "get" to "got gotten", "go" to "went gone", "come" to "came",
        "give" to "gave given", "run" to "ran", "keep" to "kept", "hold" to "held", "bring" to "brought", "think" to "thought", "find" to "found", "leave" to "left",
        "break" to "broke broken", "fall" to "fell fallen", "stand" to "stood", "see" to "saw seen", "pay" to "paid", "say" to "said", "tell" to "told", "send" to "sent",
        "lay" to "laid", "lead" to "led", "deal" to "dealt", "catch" to "caught", "wear" to "wore worn", "write" to "wrote written", "speak" to "spoke spoken",
        "draw" to "drew drawn", "grow" to "grew grown", "throw" to "threw thrown", "have" to "has had having", "do" to "does did done doing", "buy" to "bought",
        "teach" to "taught", "feel" to "felt", "meet" to "met", "sell" to "sold", "build" to "built", "spend" to "spent", "lose" to "lost", "win" to "won",
        "begin" to "began begun", "drive" to "drove driven", "eat" to "ate eaten", "drink" to "drank drunk", "sing" to "sang sung", "swim" to "swam swum",
        "know" to "knew known", "fly" to "flew flown", "choose" to "chose chosen", "forget" to "forgot forgotten", "rise" to "rose risen", "sleep" to "slept",
        "understand" to "understood", "become" to "became", "sit" to "sat", "hear" to "heard", "mean" to "meant", "read" to "read", "ride" to "rode ridden",
        "hide" to "hid hidden", "shake" to "shook shaken", "steal" to "stole stolen", "wake" to "woke woken", "freeze" to "froze frozen", "bite" to "bit bitten",
        "lie" to "lay lain lying", "die" to "dying", "tie" to "tying", "feed" to "fed", "fight" to "fought", "seek" to "sought", "light" to "lit", "shoot" to "shot",
    )
    val irrRev: Map<String, String> = HashMap<String, String>().also { m -> irr.forEach { (v, fs) -> fs.split(' ').forEach { if (it !in m) m[it] = v } } }

    fun enCands(w0: String): List<String> {
        val w = w0.lowercase().replace('’', '\'').removeSuffix("'s").trim('\'')
        val c = linkedSetOf(w)
        irrRev[w]?.let { c += it }
        if (w.endsWith("ies")) c += w.dropLast(3) + "y"
        if (w.endsWith("es")) c += w.dropLast(2)
        if (w.endsWith("s")) c += w.dropLast(1)
        if (w.endsWith("ied")) c += w.dropLast(3) + "y"
        if (w.endsWith("ed")) { c += w.dropLast(2); c += w.dropLast(1); if (w.length > 4 && w[w.length - 3] == w[w.length - 4]) c += w.dropLast(3) }
        if (w.endsWith("ing")) { c += w.dropLast(3); c += w.dropLast(3) + "e"; if (w.length > 5 && w[w.length - 4] == w[w.length - 5]) c += w.dropLast(4) }
        if (w.endsWith("ly")) { c += w.dropLast(2); if (w.endsWith("ily")) c += w.dropLast(3) + "y" }
        if (w.endsWith("er")) { c += w.dropLast(2); c += w.dropLast(1) }
        if (w.endsWith("est")) { c += w.dropLast(3); c += w.dropLast(2) }
        if (w.contains('-')) c += w.split('-')
        return c.filter { it.length >= 1 }
    }

    /** ECDICT: word → [phonetic, "n. 释义\nv. 释义", base, forms, rank], or a redirect string. */
    fun enRaw(k: String): JsonElement? {
        val c = k.firstOrNull() ?: return null
        if (c !in 'a'..'z') return null
        return json("en/dict/$c.json")?.get(k)
    }

    fun enEntry(word: String): DictEntry? {
        val v = enRaw(word) as? JsonArray ?: return null
        val ph = v.getOrNull(0).str().orEmpty()
        val senses = v.getOrNull(1).str().orEmpty().split('\n').filter { it.isNotBlank() }.take(4).map { l ->
            val m = Regex("^([a-z]+\\.)\\s*(.*)$").find(l)
            if (m != null) m.groupValues[1].replace(Regex("^a\\.$"), "adj.").replace(Regex("^(vt|vi)\\.$"), "v.") to m.groupValues[2].replace(", ", "；") else "" to l
        }
        return DictEntry(word, if (ph.isBlank()) "" else "/$ph/", senses, emptyList(), "")
    }

    fun enPhrases(): List<String> = runCatching { assets.open("en/phrases.txt").bufferedReader().readLines().filter { it.isNotBlank() } }.getOrElse { emptyList() }
}
