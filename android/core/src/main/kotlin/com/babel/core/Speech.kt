package com.babel.core

/** What to read aloud of a line as it is printed: readings in brackets, gaps, arrows and side notes are for the eye. */
object Speech {
    private val NOTE_JA = Regex("[（(][^（）()]*[＝=→][^（）()]*[）)]")
    private val NOTE = Regex("[（(\\[][^（）()\\[\\]]*[\\u4e00-\\u9fff][^（）()\\[\\]]*[）)\\]]")
    private val CHINESE = Regex("[\\u3000-\\u303f\\u4e00-\\u9fff\\uff00-\\uffef]+")
    private val PHONETIC = Regex("/[^/\\s]*[ˈˌəɪʊɛæɑɔʌθðʃʒŋɡː][^/]*/")
    private val WORD_GAP = Regex("(?<=[\\u3040-\\u30ff\\u4e00-\\u9fff々、。？！])[ \\u3000]+(?=[\\u3040-\\u30ff\\u4e00-\\u9fff])")
    private val MARK = Regex("\\s*(?:→|⇒|_{2,}|＿+|[/／✗✓×○●])\\s*")

    fun text(line: String, lang: String): String {
        val plain = stripHtml(line)
        val said = if (lang == "ja") plain.replace(NOTE_JA, "").replace(Grader.RUBY, "$1").replace(MARK, "、").replace(WORD_GAP, "")
        else plain.replace(PHONETIC, " ").replace(NOTE, " ").replace(CHINESE, " ").replace(MARK, ", ").replace(Regex("[ \\t]+"), " ").replace(" ,", ",")
        return said.trim(' ', ',', '、').ifEmpty { plain }
    }

    /** A word on its own. The engine guesses how 辛い is read; where there are several ways ([homograph]), it is told. */
    fun word(word: String, reading: String, homograph: Boolean): String {
        val kana = reading.split('・', '／', '/', '、', ',', ' ').first().trim()
        return if (homograph && kana.isNotEmpty() && kana.none(JapaneseText::isKanji)) kana else word
    }
}

/** Can only be answered by hearing something read aloud. */
val Question.byEar get() = type == QType.Dictation || say.isNotBlank()

/** The lesson without what can only be answered by listening, for a phone that has no voice for the language. */
fun LessonDoc.unheard(): LessonDoc {
    val left = steps.mapNotNull { st ->
        when (st) {
            is Step.Ask -> st.takeUnless { it.question.byEar }
            is Step.Lecture -> st.copy(beats = st.beats.map { b -> if (b.pause?.byEar == true) b.copy(pause = null) else b }, checks = st.checks.filterNot { it.byEar })
            is Step.Revise -> st
        }
    }
    return if (left.isEmpty()) this else copy(steps = left)
}
