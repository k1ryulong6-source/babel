package com.babel.core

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

private val ACUTE = Regex("[\u0301\u0308]")

/** á → a, ü → u; ñ stays. */
fun deacc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(ACUTE, "").let { Normalizer.normalize(it, Normalizer.Form.NFC) }

/** Spanish and English: the dictionary forms a written form may come from, likeliest first. */
object Latin {
    val WORD = Regex("\\p{L}+(?:['’-]\\p{L}+)*")

    fun words(text: String): List<Tok> = WORD.findAll(text).map { Tok(it.range.first, it.range.last + 1, it.value.lowercase()) }.toList()

    private val esEnd = listOf(
        "aríamos", "eríamos", "iríamos", "ábamos", "aremos", "eremos", "iremos", "aríais", "eríais", "iríais", "asteis", "isteis", "ieron", "arían", "erían", "irían",
        "aréis", "eréis", "iréis", "aban", "abas", "abais", "íamos", "íais", "aron", "aste", "iste", "ando", "iendo", "yendo", "arán", "erán", "irán", "aría", "ería", "iría",
        "arías", "erías", "irías", "ados", "adas", "idos", "idas", "aba", "ían", "ías", "aré", "eré", "iré", "arás", "erás", "irás", "ará", "erá", "irá",
        "amos", "emos", "imos", "áis", "éis", "ís", "ado", "ada", "ido", "ida", "ía", "ió", "as", "es", "an", "en", "é", "ó", "í", "a", "e", "o",
    )
    private val clitic = Regex("(me|te|se|nos|os|lo|la|los|las|le|les)$")
    private val LAST = "(?=[^aeiouáéíóú]*$)"
    /** Stem changes undone: pienso → pens-, puedo → pod-, pido → ped-, conozco → conoc-, busqué → busc-, llegué → lleg-. */
    private val STEMS = listOf(Regex("ie$LAST") to "e", Regex("ue$LAST") to "o", Regex("ue$LAST") to "u", Regex("i$LAST") to "e", Regex("u$LAST") to "o",
        Regex("zc$") to "c", Regex("qu$") to "c", Regex("gu$") to "g", Regex("j$") to "g", Regex("c$") to "z", Regex("ig$") to "", Regex("g$") to "", Regex("y$") to "")

    /** [verbs]: the irregular forms known for a word, base → explanation. Result: base → explanation ("" = as written). */
    fun spanish(word: String, verbs: (String) -> List<Pair<String, String>>): Map<String, String> {
        val w = word.lowercase()
        val out = LinkedHashMap<String, String>()
        fun add(s: String, why: String = "") { if (s.length >= 2 && s !in out) out[s] = why }
        add(w)
        verbs(w).forEach { (v, why) -> add(v, why) }
        if (w.endsWith("ces")) add(w.dropLast(3) + "z", "复数")
        if (w.endsWith("es")) { add(w.dropLast(2), "复数"); if (w.endsWith("ones")) add(w.dropLast(4) + "ón", "复数") }
        if (w.endsWith("s")) add(w.dropLast(1), "复数")
        if (w.endsWith("as")) add(w.dropLast(2) + "o", "阴性复数")
        if (w.endsWith("a")) add(w.dropLast(1) + "o", "阴性")
        if (w.endsWith("ísimo") || w.endsWith("ísima")) { val s = w.dropLast(5); add(s + "o", "最高级"); add(s, "最高级"); add(s + "e", "最高级") }
        // infinitive / gerund / command with pronouns attached: dámelo, levantarse
        var x = w
        repeat(2) {
            clitic.find(x)?.let { m ->
                val s = x.dropLast(m.value.length)
                if (s.endsWith("r") || s.endsWith("ndo") || (s.length > 2 && s != deacc(s))) {
                    x = s; add(deacc(s), "带代词"); verbs(deacc(s)).forEach { (v, _) -> add(v, "$v 带代词") }
                }
            }
        }
        for (e in esEnd) if (x.endsWith(e) && x.length > e.length + 1) {
            val stem = x.dropLast(e.length)
            for (s in (listOf(stem) + STEMS.mapNotNull { (re, to) -> stem.replace(re, to).takeIf { it != stem } })) for (inf in listOf("ar", "er", "ir")) {
                add(deacc(s) + inf, "$inf 动词变位"); add(deacc(s) + inf + "se", "$inf 动词变位")
            }
        }
        return out
    }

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
    private val irrRev: Map<String, String> = HashMap<String, String>().also { m -> irr.forEach { (v, fs) -> fs.split(' ').forEach { if (it !in m) m[it] = v } } }

    fun english(word: String): List<String> {
        val w = word.lowercase().replace('’', '\'').removeSuffix("'s").trim('\'')
        val c = linkedSetOf(w)
        irrRev[w]?.let { c += it }
        fun undouble(s: String) = if (s.length > 2 && s.last() == s[s.length - 2]) c += s.dropLast(1) else false
        if (w.endsWith("ies")) c += w.dropLast(3) + "y"
        if (w.endsWith("es")) c += w.dropLast(2)
        if (w.endsWith("s")) c += w.dropLast(1)
        if (w.endsWith("ied")) c += w.dropLast(3) + "y"
        if (w.endsWith("ed")) { c += w.dropLast(2); c += w.dropLast(1); undouble(w.dropLast(2)) }
        if (w.endsWith("ing") && w.length > 4) { c += w.dropLast(3); c += w.dropLast(3) + "e"; undouble(w.dropLast(3)) }
        if (w.endsWith("ly")) { c += w.dropLast(2); if (w.endsWith("ily")) c += w.dropLast(3) + "y" }
        if (w.endsWith("ier")) c += w.dropLast(3) + "y"
        if (w.endsWith("iest")) c += w.dropLast(4) + "y"
        if (w.endsWith("er")) { c += w.dropLast(2); c += w.dropLast(1); undouble(w.dropLast(2)) }
        if (w.endsWith("est")) { c += w.dropLast(3); c += w.dropLast(2); undouble(w.dropLast(3)) }
        if (w.contains('-')) c += w.split('-')
        return c.filter { it.isNotEmpty() }
    }
}
