package com.babel.tower.data

import android.content.Context
import android.speech.tts.TextToSpeech
import com.babel.core.stripHtml
import java.util.Locale

/** Reads target-language text aloud with the system TTS engine (offline voices if installed). */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private var ready = false
    private var pending: Triple<String, String, String?>? = null
    private val tts = TextToSpeech(context.applicationContext, this)

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        // a line asked for before the engine was up (a listening question that plays on open) is read now
        if (ready) pending?.let { (t, l, v) -> say(t, l, v) }
        pending = null
    }

    /**
     * Reads [text] in [lang] ("ja" / "es" / "en"). [voice] is an optional accent tag from the question (e.g. "es-MX"
     * for a Latin American voice); when the device has no voice for it, the language's default accent is used.
     */
    fun say(text: String, lang: String, voice: String? = null) {
        if (!ready) { pending = Triple(text, lang, voice); return }
        val base = defaultLocale(lang)
        val want = voice?.takeIf { it.isNotBlank() }?.let { Locale.forLanguageTag(it.replace('_', '-')) }
            ?.takeIf { it.language == base.language }
        val loc = want?.takeIf { available(it) } ?: base
        tts.language = loc
        tts.speak(stripHtml(text), TextToSpeech.QUEUE_FLUSH, null, "babel")
    }

    private fun available(l: Locale) = try { tts.isLanguageAvailable(l) >= TextToSpeech.LANG_COUNTRY_AVAILABLE } catch (_: Exception) { false }

    fun shutdown() = tts.shutdown()

    companion object {
        fun defaultLocale(lang: String): Locale = when (lang) {
            "ja" -> Locale.JAPAN
            "es" -> Locale("es", "ES")
            else -> Locale.US
        }
    }
}
