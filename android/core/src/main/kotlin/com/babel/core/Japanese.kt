package com.babel.core

import java.nio.ByteBuffer

/** Japanese de-inflection rules (after Yomichan): surface ending → dictionary ending. */
object Dein {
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
        // 行って is 行く before it is 行う
        add("った", "く", l("*", "ta"), "v5", "過去"); add("って", "く", l("*", "te"), "v5", "て形")
        for ((u, f) in ta5) { add(f, u, l("*", "ta"), "v5", "過去"); add(te5.getValue(u), u, l("*", "te"), "v5", "て形") }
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
 * Every Japanese word form that can be looked up (about 110 000), kept as one sorted text and searched by halves:
 * a few MB, where a hash map of strings took ten times that. Layout: tools/content/lexicon.py, ja_index().
 */
class WordIndex(data: ByteArray) {
    private val n: Int
    private val classes: Array<List<String>>
    private val cls: ByteArray
    private val off: IntArray
    private val text: CharArray

    init {
        val b = ByteBuffer.wrap(data)
        n = b.getInt()
        classes = Array(b.getInt()) { ByteArray(b.getShort().toInt()).let { a -> b.get(a); String(a, Charsets.UTF_8).split(',').filter { it.isNotEmpty() } } }
        cls = ByteArray(n).also { b.get(it) }
        off = IntArray(n + 1) { b.getInt() }
        text = CharArray(off[n]).also { b.asCharBuffer().get(it) }
    }

    val size get() = n

    /** Word classes of [w] ("v1", "adj-i" …), or null when it isn't a word. */
    operator fun get(w: String): List<String>? {
        var lo = 0; var hi = n - 1
        while (lo <= hi) {
            val m = (lo + hi) ushr 1
            val c = compare(m, w)
            if (c == 0) return classes[cls[m].toInt() and 0xff]
            if (c < 0) lo = m + 1 else hi = m - 1
        }
        return null
    }

    private fun compare(i: Int, w: String): Int {
        val a = off[i]; val len = off[i + 1] - a
        for (k in 0 until minOf(len, w.length)) { val d = text[a + k].compareTo(w[k]); if (d != 0) return d }
        return len - w.length
    }
}

/** Splits Japanese into words: the longest one the index knows from each position, inflections undone. */
class JapaneseText(private val index: WordIndex) {
    private val memo = object : LinkedHashMap<String, Pair<String, String>?>(512, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Pair<String, String>?>?) = size > 4000
    }

    /** Dictionary form of [s] and how it was inflected ("過去・否定"), or null. */
    @Synchronized fun base(s: String): Pair<String, String>? {
        if (s in memo) return memo[s]
        val r = if (index[s] != null) s to "" else if (!isHiragana(s.last())) null
        else Dein.run(s).firstNotNullOfOrNull { c -> index[c.t]?.takeIf { Dein.typeOK(c.type, it) }?.let { c.t to c.why.joinToString("・") } }
        memo[s] = r
        return r
    }

    fun scan(text: String, i: Int, max: Int = 14): Tok? {
        for (len in minOf(max, text.length - i) downTo 1) {
            if (!isWordChar(text[i + len - 1])) continue
            val s = text.substring(i, i + len)
            if (!s.all(::isWordChar)) continue
            base(s)?.let { (b, why) -> return Tok(i, i + len, b, why) }
        }
        return null
    }

    fun words(text: String): List<Tok> {
        val out = ArrayList<Tok>()
        val bi by lazy { java.text.BreakIterator.getWordInstance(java.util.Locale.JAPANESE).apply { setText(text) } }
        var i = 0
        while (i < text.length) {
            if (!text[i].isLetterOrDigit()) { i++; continue }
            val m = scan(text, i)
            if (m != null && (m.end - m.start > 1 || isKanji(text[i]))) { out += m; i = m.end; continue }
            val end = bi.following(i).let { if (it <= i) i + 1 else it }
            out += Tok(i, end, text.substring(i, end))
            i = end
        }
        return out
    }

    companion object {
        fun isKanji(c: Char) = c in '\u4e00'..'\u9fff' || c == '々' || c == '〆' || c == 'ヶ' || c in '\u3400'..'\u4dbf'
        fun isHiragana(c: Char) = c in '\u3041'..'\u3096'
        fun isWordChar(c: Char) = c in '\u3040'..'\u30ff' && c != '・' || isKanji(c) || c.isLetterOrDigit()
    }
}
