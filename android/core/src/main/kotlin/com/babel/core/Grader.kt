package com.babel.core

import java.text.Normalizer

/** What the learner gave: whichever of these the question type uses. */
data class Answer(val choice: Int = -1, val text: String = "", val blanks: List<String> = emptyList(), val order: List<Int> = emptyList()) {
    fun given(q: Question): Boolean = when (q.type) {
        QType.Choice -> choice in q.options.indices
        QType.Order -> order.size == q.pieces.size
        QType.Fill -> if (q.blanks > 1) blanks.size == q.blanks && blanks.none { it.isBlank() } else text.isNotBlank()
        else -> text.isNotBlank()
    }

    /** The answer as one line of text. */
    fun line(q: Question): String = when (q.type) {
        QType.Choice -> q.options.getOrElse(choice) { "" }
        QType.Order -> order.joinToString(" ") { q.pieces.getOrElse(it) { "" } }
        QType.Fill -> if (q.blanks > 1) blanks.joinToString(", ") else text
        else -> text
    }.trim()
}

/**
 * [ok]: right / wrong; null when only the learner can tell (open question with nothing a machine can check).
 * [close]: wrong, but by a letter or an accent. [nearest]: the accepted answer closest to what was written.
 */
data class Verdict(val ok: Boolean?, val hint: String = "", val met: List<Boolean> = emptyList(), val close: Boolean = false, val nearest: String = "")

object Grader {
    /** [kana]: the readings of kanji, so that わたし is as good as 私. */
    fun grade(q: Question, a: Answer, lang: String, kana: Kana = Kana.NONE): Verdict {
        val text = a.line(q)
        if (q.type == QType.Choice) return Verdict(a.choice == q.right, q.why.getOrElse(a.choice) { "" })
        val met = q.needs.map { it.met(plain(text)) }
        val mistake = q.errors.firstOrNull { it.hit(plain(text)) }?.text.orEmpty()
        if (!q.type.closed) {
            val ok = when {
                met.any { !it } || mistake.isNotEmpty() -> false
                met.isEmpty() -> null
                else -> true
            }
            return Verdict(ok, mistake, met)
        }
        // asked for the short form, "do not" won't do: it is compared like a dictation, as written
        val exact = Variants.exacting(q)
        val how = if (exact && q.type != QType.Order) QType.Dictation else q.type
        val mine = key(text, how, lang)
        val keys = q.answers.flatMap { x -> readings(x, lang).map { x to key(it, how, lang) } }
        if (keys.any { it.second == mine }) return Verdict(true, met = q.needs.map { true })
        if (!exact && q.type != QType.Order && q.answers.any { x -> readings(x, lang).any { Variants.same(it, text, q.type, lang, kana) } }) return Verdict(true, met = q.needs.map { true })
        // a sentence of one's own can be right without being on the list, if it makes every point and no known mistake
        val sentence = q.type == QType.Translate || q.type == QType.Rewrite
        if (sentence && q.needs.any { it.readable } && met.all { it } && mistake.isEmpty()) return Verdict(true, met = met)
        val (near, dist) = keys.map { it.first to distance(it.second, mine) }.minByOrNull { it.second } ?: ("" to Int.MAX_VALUE)
        return Verdict(false, mistake, met, close = dist <= maxOf(1, mine.length / 20) && mine.length > 2, nearest = near)
    }

    /** Is "I had it right" worth offering? Only where a good answer may be missing from the list. */
    fun arguable(q: Question) = q.type != QType.Choice && q.type != QType.Dictation && q.type != QType.Order

    // ---------------------------------------------------------------------------------------------- comparing text

    /** Curly quotes, full-width letters and decomposed accents made ordinary; tags dropped. */
    fun plain(s: String): String = Normalizer.normalize(stripHtml(s), Normalizer.Form.NFC)
        .map { c -> when (c) { in '！'..'～' -> c - 0xFEE0; '　' -> ' '; '’', '‘', '´', '`' -> '\''; '“', '”' -> '"'; else -> c } }.joinToString("").trim()

    /** What has to match: case, punctuation and spacing never count; accents always do. */
    fun key(s: String, type: QType, lang: String): String {
        var t = plain(s).lowercase()
        if (lang == "en" && type != QType.Dictation) t = expand(t)
        return if (lang == "ja" || type == QType.Order) t.filter { it.isLetterOrDigit() || it in "ー々" }
        else t.replace(Regex("(?<=\\p{L})'(?=\\p{L})"), "").map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ")
    }

    private val SHORT = listOf("won't" to "will not", "can't" to "cannot", "can not" to "cannot", "shan't" to "shall not", "n't" to " not", "'re" to " are", "'ll" to " will", "'ve" to " have", "'m" to " am", "let's" to "let us")
    private val IS = Regex("\\b(it|that|he|she|there|here|what|who|where|how|this)'s\\b")
    private fun expand(s: String) = SHORT.fold(s) { a, (x, y) -> a.replace(x, y) }.replace(IS, "$1 is")

    internal val RUBY = Regex("([\\u4e00-\\u9fff々〆ヶ]+)[（(]([ぁ-ゖァ-ヺー]+)[）)]")

    /** Japanese answers carry readings, 鞄（かばん）: writing either the kanji or the kana is right. */
    private fun readings(s: String, lang: String): List<String> =
        if (lang != "ja" || !RUBY.containsMatchIn(s)) listOf(s) else listOf(RUBY.replace(s, "$1"), RUBY.replace(s, "$2"))

    /** Edit distance, given up past [cap]. */
    fun distance(a: String, b: String, cap: Int = 12): Int {
        if (kotlin.math.abs(a.length - b.length) > cap) return cap + 1
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (cur.min() > cap) return cap + 1
            prev = cur
        }
        return prev[b.length]
    }
}

private val BR = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val TAG = Regex("</?[a-zA-Z][^>]*>")

fun stripHtml(s: String): String = decodeEntities(if ('<' in s) s.replace(BR, "\n").replace(TAG, "") else s)

fun decodeEntities(s: String): String =
    if ('&' !in s) s else s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")
