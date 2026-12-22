package com.babel.tower.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.babel.core.positional
import com.babel.core.s
import com.babel.core.str
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/** [pairs]: known translations of the text's sentences (source, Chinese), e.g. from course lines. */
data class Article(val id: String, val lang: String, val title: String, val text: String, val created: Long, val pairs: List<Pair<String, String>> = emptyList())

/** Articles the learner imported for reading, kept in files/articles.json. */
class Articles(context: Context) {
    private val file = File(context.applicationContext.filesDir, "articles.json")
    var all by mutableStateOf(load())
        private set

    fun of(lang: String) = all.filter { it.lang == lang }.sortedByDescending { it.created }

    fun get(id: String) = all.firstOrNull { it.id == id }

    fun add(lang: String, title: String, text: String, pairs: List<Pair<String, String>> = emptyList()): Article {
        val a = Article("a" + System.currentTimeMillis(), lang, title.ifBlank { text.lineSequence().firstOrNull { it.isNotBlank() }?.take(24) ?: "无题" }, text.trim(), System.currentTimeMillis(), pairs)
        all = all + a
        save()
        return a
    }

    fun delete(id: String) {
        all = all.filter { it.id != id }
        save()
    }

    private fun load(): List<Article> = readOrSetAside(file) {
        (Json.parseToJsonElement(file.readText()) as JsonArray).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val pairs = (o["pairs"] as? JsonArray)?.mapNotNull { x -> positional(x).takeIf { it.size >= 2 }?.let { it[0] to it[1] } }.orEmpty()
            Article(o.s("id") ?: return@mapNotNull null, o.s("lang") ?: "ja", o.s("title").orEmpty(), o.s("text").orEmpty(), o["created"].str()?.toLongOrNull() ?: 0L, pairs)
        }
    }

    private fun save() {
        file.replace(JsonArray(all.map {
            JsonObject(mapOf("id" to JsonPrimitive(it.id), "lang" to JsonPrimitive(it.lang), "title" to JsonPrimitive(it.title), "text" to JsonPrimitive(it.text), "created" to JsonPrimitive(it.created),
                "pairs" to JsonArray(it.pairs.map { (a, b) -> JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b))) })))
        }).toString())
    }
}
