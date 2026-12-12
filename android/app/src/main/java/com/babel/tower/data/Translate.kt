package com.babel.tower.data

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device sentence translation into Chinese (ML Kit). The language pack (~30 MB) downloads once, then works offline. */
object Translate {
    private val clients = HashMap<String, Translator>()

    private fun client(lang: String): Translator = clients.getOrPut(lang) {
        val src = when (lang) { "ja" -> TranslateLanguage.JAPANESE; "es" -> TranslateLanguage.SPANISH; else -> TranslateLanguage.ENGLISH }
        Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(TranslateLanguage.CHINESE).build())
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
    }

    /** Chinese translation of [text]; fails when the pack can't be fetched (offline on first use). */
    suspend fun zh(lang: String, text: String): Result<String> = runCatching {
        val t = client(lang)
        withTimeout(90_000) { t.downloadModelIfNeeded(DownloadConditions.Builder().build()).await() }
        t.translate(text).await()
    }
}
