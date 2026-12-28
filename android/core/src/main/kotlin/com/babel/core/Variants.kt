package com.babel.core

/** How a run of kanji can be read: 私 → わたし, わたくし; of 食べる only the kanji, 食 → た. Empty when unknown. */
fun interface Kana {
    fun of(kanji: String): List<String>

    companion object { val NONE = Kana { emptyList() } }
}

/**
 * Ways of writing the same answer that no answer list can spell out in full: kanji or kana, 15 or fifteen, I'd or
 * I would, colour or color. What the keyboard happens to produce shouldn't decide whether an answer is right.
 */
internal object Variants {
    /** The question is about the writing itself (填入汉字, 写出假名, 用缩略形式, 改成美式拼写): then it has to match as it stands. */
    fun exacting(q: Question): Boolean = WRITING.containsMatchIn(q.text) || WRITING.containsMatchIn(q.instruction) || WRITING.containsMatchIn(q.hint)

    private val WRITING = Regex("汉字|漢字|假名|仮名|かな|カナ|读音|讀音|読み|读法|缩写|缩略|缩约|拼写|拼法|英式|美式|数字|contraction|spelling|British|American", RegexOption.IGNORE_CASE)

    fun same(answer: String, mine: String, type: QType, lang: String, kana: Kana): Boolean = when (lang) {
        "ja" -> read(Grader.key(numerals(answer), type, lang), Grader.key(numerals(mine), type, lang), kana)
        else -> ways(answer, type, lang).let { a -> ways(mine, type, lang).any { it in a } }
    }

    // --------------------------------------------------------------------------------------------------- Japanese

    /** Do both read the same, one having in kanji what the other has in kana? Two different kanji never match. */
    private fun read(a: String, b: String, kana: Kana): Boolean {
        val dead = HashSet<Int>()
        fun go(i: Int, j: Int): Boolean {
            if (i == a.length && j == b.length) return true
            if (!dead.add(i * (b.length + 1) + j)) return false
            if (i < a.length && j < b.length && a[i] == b[j] && go(i + 1, j + 1)) return true
            return spoken(a, i, b, j, kana) { n, m -> go(i + n, j + m) } || spoken(b, j, a, i, kana) { n, m -> go(i + m, j + n) }
        }
        return go(0, 0)
    }

    /** Runs of kanji in [x] from [i] on that [y] writes in kana from [j] on. [then] gets how long both are. */
    private fun spoken(x: String, i: Int, y: String, j: Int, kana: Kana, then: (Int, Int) -> Boolean): Boolean {
        if (j >= y.length || JapaneseText.isKanji(y[j])) return false
        var n = 1
        while (n <= 6 && i + n <= x.length && JapaneseText.isKanji(x[i + n - 1])) {
            for (r in kana.of(x.substring(i, i + n))) if (y.startsWith(r, j) && then(n, r.length)) return true
            n++
        }
        return false
    }

    private val DIGITS = Regex("(?<![\\d.,])[1-9]\\d{0,3}(?![\\d.,])")

    /** 11時 → 十一時 */
    private fun numerals(s: String) = Grader.plain(s).replace(DIGITS) { m ->
        val d = m.value
        d.indices.joinToString("") { i ->
            val c = d[i] - '0'; val place = d.length - 1 - i
            if (c == 0) "" else (if (c == 1 && place > 0) "" else "一二三四五六七八九"[c - 1].toString()) + listOf("", "十", "百", "千")[place]
        }
    }

    // -------------------------------------------------------------------------------------------- Spanish, English

    /** Every way [s] can be taken, as keys. In a dictation the short forms are what was to be heard, so those stay. */
    private fun ways(s: String, type: QType, lang: String): Set<String> {
        val t = Grader.plain(s).lowercase()
        val long = if (lang == "en" && type != QType.Dictation) unfold(t) else listOf(t)
        return long.mapTo(HashSet()) { x ->
            val k = Grader.key(x, type, lang)
            // a single missing word is what the question is after: fifteen is not 15 there
            if (type == QType.Fill) k else if (lang == "en") figures(american(k), EN, "twenty thirty forty fifty sixty seventy eighty ninety", " ") else figures(k, ES, "veinte treinta cuarenta cincuenta sesenta setenta ochenta noventa", " y ")
        }
    }

    private val SHORT = Regex("'(d|s)\\b")

    /** I'd = I would or I had; it's = it is or it has; Grace's may also be just that. The first three in a sentence. */
    private fun unfold(s: String): List<String> {
        var out = listOf(s)
        repeat(3) {
            out = out.flatMap { x ->
                val m = SHORT.find(x) ?: return@flatMap listOf(x)
                (if (m.value == "'d") listOf(" would", " had") else listOf(" is", " has", "s")).map { x.replaceRange(m.range, it) }
            }
        }
        return out
    }

    private val EN = "one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen"
        .split(' ').withIndex().associate { (i, w) -> w to i + 1 }
    private val ES = ("uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve veinte " +
        "veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve").split(' ').withIndex().associate { (i, w) -> w to i + 1 }

    /** Numbers up to 99 in figures: twenty one → 21, treinta y cinco → 35. */
    private fun figures(s: String, small: Map<String, Int>, tens: String, and: String): String {
        val t = tens.split(' ').withIndex().associate { (i, w) -> w to (i + 2) * 10 }
        val units = small.filterValues { it < 10 }.keys.joinToString("|")
        return s.replace(Regex("\\b(${t.keys.joinToString("|")})(?:$and($units))?\\b")) { m -> "${t.getValue(m.groupValues[1]) + (small[m.groupValues[2]] ?: 0)}" }
            .split(' ').joinToString(" ") { w -> small[w]?.toString() ?: w }
            .replace(Regex("(\\d)([a-z])"), "$1 $2").replace(Regex("\\b([ap]) m\\b"), "$1m")
    }

    private val BRITISH = listOf(
        Regex("\\b(col|fav|neighb|behavi|flav|hon|lab|hum|rum|harb)our") to "$1or",
        Regex("\\b(organ|real|recogn|apolog|critic|emphas|memor|minim|maxim|priorit|summar|special|util|modern)is(e|ed|es|er|ing|ation)\\b") to "$1iz$2",
        Regex("\\b(cent|theat|lit|kilomet|met|fib)re(s?)\\b") to "$1er$2", Regex("\\b(travel|cancel|model|label|signal)l(ed|ing|er|ers)\\b") to "$1$2",
        Regex("\\banaly(s)(e|ed|es|ing)\\b") to "analyz$2", Regex("\\bprogramme(s?)\\b") to "program$1", Regex("\\bgrey\\b") to "gray", Regex("\\bdefence\\b") to "defense",
        Regex("\\bokay\\b") to "ok", Regex("\\be mail") to "email",
    )
    private fun american(s: String) = BRITISH.fold(s) { a, (re, to) -> a.replace(re, to) }
}
