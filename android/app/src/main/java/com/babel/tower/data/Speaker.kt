package com.babel.tower.data

import android.content.Context
import android.speech.tts.TextToSpeech
import android.widget.Toast
import com.babel.core.Speech
import java.util.Locale

/**
 * Reads target-language text aloud with the phone's speech engine (offline voices if installed). When that engine has
 * no voice for a language, as on many phones sold in China, the other engines on the phone are tried, Google's first.
 */
class Speaker(context: Context) {
    private val app = context.applicationContext
    private val engines = ArrayList<Engine>()
    private var searched = false
    private var pending: Line? = null
    private val told = HashSet<String>()

    private class Line(val text: String, val lang: String, val voice: String?)

    private inner class Engine(name: String?) : TextToSpeech.OnInitListener {
        /** null while it starts. */
        var ready: Boolean? = null
        private val can = HashSet<Locale>()
        val tts: TextToSpeech = TextToSpeech(app, this, name)

        override fun onInit(status: Int) { ready = status == TextToSpeech.SUCCESS; settle() }

        /** A voice that is there stays there; one that isn't may be installed any time, so that is asked again. */
        fun has(l: Locale) = ready == true && (l in can || (runCatching { tts.isLanguageAvailable(l) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE).also { if (it) can += l })
    }

    init { engines += Engine(null) }

    /** An engine has started: if a language still has no voice, the others are started; then what was waiting is read. */
    private fun settle() {
        if (engines.any { it.ready == null }) return
        if (!searched && Langs.order.any { l -> engines.none { it.has(defaultLocale(l)) } }) {
            searched = true
            val first = engines.first().tts
            val others = runCatching { first.engines.map { it.name } - first.defaultEngine }.getOrDefault(emptyList()).sortedByDescending { it == GOOGLE }
            if (others.isNotEmpty()) { others.mapTo(engines) { Engine(it) }; return }
        }
        pending?.let { pending = null; read(it) }
    }

    /** Is there a voice for [lang]? Null while that isn't known yet. */
    fun speaks(lang: String): Boolean? = when {
        engines.any { it.has(defaultLocale(lang)) } -> true
        engines.any { it.ready == null } -> null
        else -> false
    }

    /**
     * Reads [text] in [lang] ("ja" / "es" / "en"). [voice] is an optional accent tag from the question (e.g. "es-MX"
     * for a Latin American voice); when the device has no voice for it, the language's default accent is used.
     */
    fun say(text: String, lang: String, voice: String? = null) = read(Line(Speech.text(text, lang), lang, voice))

    private fun read(line: Line) {
        val base = defaultLocale(line.lang)
        val want = line.voice?.takeIf { it.isNotBlank() }?.let { Locale.forLanguageTag(it.replace('_', '-')) }?.takeIf { it.language == base.language }
        val pick = listOfNotNull(want, base).firstNotNullOfOrNull { l -> engines.firstOrNull { it.has(l) }?.let { it to l } }
        if (pick == null) {
            // a line asked for before an engine was up (a listening question that plays on open) is read when it is
            if (engines.any { it.ready == null }) pending = line
            else if (told.add(line.lang)) Toast.makeText(app, "手机里没有${Langs.long(line.lang)}语音。在系统设置里搜「文字转语音」，装上${Langs.long(line.lang)}就能听了。", Toast.LENGTH_LONG).show()
            return
        }
        val (engine, locale) = pick
        engines.forEach { if (it !== engine && it.ready == true) it.tts.stop() }
        engine.tts.language = locale
        engine.tts.speak(line.text.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "babel")
    }

    fun shutdown() = engines.forEach { it.tts.shutdown() }

    companion object {
        private const val GOOGLE = "com.google.android.tts"

        fun defaultLocale(lang: String): Locale = when (lang) {
            "ja" -> Locale.JAPAN
            "es" -> Locale("es", "ES")
            else -> Locale.US
        }
    }
}
