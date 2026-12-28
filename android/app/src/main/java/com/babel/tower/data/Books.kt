package com.babel.tower.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.babel.core.s
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File

/** One section of a book as shown in its table of contents; the text itself lives in its own file. */
data class Chapter(val title: String, val n: Int)

/**
 * A book or web page imported for reading. [kind]: "book" (epub / txt / pdf / html file) or "web" (fetched from [src]).
 * [at] is the section the learner is on and [scroll] how far down it they were; [read] holds the sections opened.
 */
data class Book(
    val id: String, val lang: String, val title: String, val kind: String, val src: String, val created: Long,
    val chapters: List<Chapter>, val at: Int = 0, val scroll: Int = 0, val read: Set<Int> = emptySet(), val opened: Long = 0,
)

/** The bookshelf: books.json for the list, books/<id>/<i>.txt for each section, read only when it is opened. */
class Books(context: Context) {
    private val dir = File(context.applicationContext.filesDir, "books")
    private val file = File(context.applicationContext.filesDir, "books.json")
    var all by mutableStateOf(load())
        private set

    fun of(lang: String) = all.filter { it.lang == lang }.sortedByDescending { maxOf(it.opened, it.created) }

    fun get(id: String) = all.firstOrNull { it.id == id }

    fun add(lang: String, parsed: Parsed, kind: String, title: String = parsed.title): Book {
        val id = "b" + System.currentTimeMillis()
        val d = File(dir, id).apply { mkdirs() }
        parsed.chapters.forEachIndexed { i, c -> File(d, "$i.txt").writeText(c.text) }
        val b = Book(id, lang, title.ifBlank { parsed.title }.ifBlank { "无题" }.take(80), kind, parsed.src, System.currentTimeMillis(),
            parsed.chapters.map { Chapter(it.title.take(80), it.text.length) })
        all = all + b
        save()
        return b
    }

    fun text(id: String, i: Int): String? = runCatching { File(File(dir, id), "$i.txt").readText() }.getOrNull()

    /** The learner opened section [i] (and is [scroll] px down it). */
    fun mark(id: String, i: Int, scroll: Int = 0) {
        all = all.map { if (it.id == id) it.copy(at = i, scroll = scroll, read = it.read + i, opened = System.currentTimeMillis()) else it }
        save()
    }

    fun delete(id: String) {
        File(dir, id).deleteRecursively()
        all = all.filter { it.id != id }
        save()
    }

    private fun load(): List<Book> = readOrSetAside(file) {
        (Json.parseToJsonElement(file.readText()) as JsonArray).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val ch = (o["chapters"] as? JsonArray)?.mapNotNull { c -> (c as? JsonObject)?.let { Chapter(it.s("t").orEmpty(), it["n"]?.jsonPrimitive?.intOrNull ?: 0) } }.orEmpty()
            Book(
                o.s("id") ?: return@mapNotNull null, o.s("lang") ?: "ja", o.s("title").orEmpty(), o.s("kind") ?: "book", o.s("src").orEmpty(),
                o["created"]?.jsonPrimitive?.longOrNull ?: 0L, ch, o["at"]?.jsonPrimitive?.int ?: 0, o["scroll"]?.jsonPrimitive?.int ?: 0,
                (o["read"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }?.toSet().orEmpty(), o["opened"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }
    }

    private fun save() {
        file.replace(JsonArray(all.map { b ->
            JsonObject(mapOf(
                "id" to JsonPrimitive(b.id), "lang" to JsonPrimitive(b.lang), "title" to JsonPrimitive(b.title), "kind" to JsonPrimitive(b.kind),
                "src" to JsonPrimitive(b.src), "created" to JsonPrimitive(b.created), "at" to JsonPrimitive(b.at), "scroll" to JsonPrimitive(b.scroll),
                "opened" to JsonPrimitive(b.opened), "read" to JsonArray(b.read.sorted().map { JsonPrimitive(it) }),
                "chapters" to JsonArray(b.chapters.map { JsonObject(mapOf("t" to JsonPrimitive(it.title), "n" to JsonPrimitive(it.n))) }),
            ))
        }).toString())
    }
}
