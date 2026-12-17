package com.babel.tower.data

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Reads target-language text aloud with the system TTS engine (offline voices if installed). */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private var ready = false
    private val tts = TextToSpeech(context.applicationContext, this)

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
    }

    fun say(text: String, lang: String) {
        if (!ready) return
        tts.language = when (lang) {
            "ja" -> Locale.JAPAN
            "es" -> Locale("es", "ES")
            else -> Locale.US
        }
        tts.speak(stripHtml(text), TextToSpeech.QUEUE_FLUSH, null, "babel")
    }

    fun shutdown() = tts.shutdown()
}
