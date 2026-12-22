package com.babel.core

/**
 * A set phrase to look for. Latin languages: [head] is the first word, [pattern] all of them. Japanese: [head] is the
 * first two characters. [bends]: its verb may be inflected. [col] = 固定搭配, otherwise 短语/惯用句.
 */
data class PhraseDef(val head: String, val pattern: String, val base: String, val zh: String, val bends: Boolean, val col: Boolean) {
    internal val words = pattern.split(' ')
}

/** Finds set phrases in a text by their first word or characters, instead of trying every phrase on it. */
class PhraseFinder(defs: List<PhraseDef>) {
    private val byHead = defs.groupBy { it.head }

    /** [bases]: the dictionary forms a word may come from. */
    fun latin(text: String, toks: List<Tok>, bases: (String) -> Collection<String>): List<Phrase> {
        val out = ArrayList<Phrase>()
        for (i in toks.indices) {
            if (i + 1 >= toks.size) break
            for (c in bases(toks[i].base)) for (d in byHead[c].orEmpty()) {
                if (c != toks[i].base && !d.bends) continue
                val fits = i + d.words.size <= toks.size && (1 until d.words.size).all { k ->
                    toks[i + k].base == d.words[k] && text.substring(toks[i + k - 1].end, toks[i + k].start).isBlank()
                }
                if (fits) out += Phrase(toks[i].start, toks[i + d.words.size - 1].end, d.base, d.zh, d.col)
            }
        }
        return out.distinctBy { it.start to it.end }
    }

    fun japanese(text: String): List<Phrase> {
        val out = ArrayList<Phrase>()
        for (i in 0 until text.length - 1) for (d in byHead[text.substring(i, i + 2)].orEmpty()) {
            val stem = if (d.bends) d.pattern.dropLast(1) else d.pattern
            if (!text.startsWith(stem, i)) continue
            end(text, i, stem, d)?.let { out += Phrase(i, it, d.base, d.zh, d.col) }
        }
        return out.distinctBy { it.start to it.end }
    }

    /** Where an inflected phrase ends: the longest run of kana after the stem that comes from its dictionary form. */
    private fun end(text: String, at: Int, stem: String, d: PhraseDef): Int? {
        val e = at + stem.length
        if (!d.bends) return e
        // only the last word inflects; going back to its last kanji is enough for the rules to work on
        val cut = stem.indexOfLast(JapaneseText::isKanji).coerceAtLeast(0)
        var kana = 0
        while (kana < 6 && e + kana < text.length && JapaneseText.isHiragana(text[e + kana])) kana++
        for (k in kana downTo 0) {
            val s = stem.substring(cut) + text.substring(e, e + k)
            if (s == d.pattern.substring(cut) || (k > 0 || cut < stem.length) && Dein.run(s).any { it.t == d.pattern.substring(cut) }) return e + k
        }
        return null
    }
}
