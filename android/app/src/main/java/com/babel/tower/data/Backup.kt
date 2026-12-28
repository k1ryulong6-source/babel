package com.babel.tower.data

import android.content.Context
import com.babel.core.int
import com.babel.core.obj
import com.babel.core.s
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Everything the learner has done and brought in, as one zip file to keep outside the app: `babel.json` (the rows of
 * babel.db) and the imported articles and books. It outlives an uninstall and moves to another phone.
 */
class Backup(context: Context, private val db: UserDb = UserDb(context)) {
    private val files = context.applicationContext.filesDir
    private val kept = listOf("articles.json", "books.json", "books")

    /** What a backup holds, to be told before it is put in place. */
    data class Info(val day: String, val lessons: Int, val words: Int)

    fun here(): Info = info(db.dump(), LocalDate.now().toString())

    private fun info(tables: JsonObject, day: String): Info {
        fun rows(t: String) = tables.obj(t)?.let { it["rows"] as? JsonArray }.orEmpty()
        val state = tables.obj("lesson")?.let { it["cols"] as? JsonArray }.orEmpty().indexOf(JsonPrimitive("state"))
        return Info(day, rows("lesson").count { (it as JsonArray).getOrNull(state) == JsonPrimitive("done") }, rows("word").size)
    }

    fun write(out: OutputStream): Info {
        val day = LocalDate.now().toString()
        val tables = db.dump()
        ZipOutputStream(out).use { z ->
            fun entry(name: String, write: () -> Unit) { z.putNextEntry(ZipEntry(name)); write(); z.closeEntry() }
            entry(MAIN) { z.write(JsonObject(mapOf("format" to JsonPrimitive(FORMAT), "day" to JsonPrimitive(day), "tables" to tables)).toString().toByteArray()) }
            for (k in kept) File(files, k).walkTopDown().filter { it.isFile }.forEach { f -> entry(f.relativeTo(files).invariantSeparatorsPath) { f.inputStream().use { it.copyTo(z) } } }
        }
        return info(tables, day)
    }

    /** Unpacks a backup next to the current data, to be looked at and then [Opened.restore]d. */
    fun open(from: InputStream): Opened {
        val dir = File(files, "restore").apply { deleteRecursively(); mkdirs() }
        ZipInputStream(from).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                val f = File(dir, e.name)
                if (!f.canonicalPath.startsWith(dir.canonicalPath + File.separator)) throw IOException("bad entry ${e.name}")
                f.parentFile!!.mkdirs()
                f.outputStream().use { z.copyTo(it) }
            }
        }
        val main = runCatching { Json.parseToJsonElement(File(dir, MAIN).readText()) as JsonObject }.getOrElse { throw IOException("not a backup", it) }
        val tables = main.obj("tables") ?: throw IOException("not a backup")
        if ((main.int("format") ?: 0) > FORMAT) throw IOException("made by a newer version")
        return Opened(dir, tables, info(tables, main.s("day").orEmpty()))
    }

    inner class Opened internal constructor(private val dir: File, private val tables: JsonObject, val info: Info) {
        /** Takes the place of everything in the app; what was there is kept in files/before-restore.zip. */
        fun restore() {
            File(files, "before-restore.zip").outputStream().use { write(it) }
            db.load(tables)
            for (k in kept) {
                File(files, k).deleteRecursively()
                val new = File(dir, k)
                if (new.exists() && !new.renameTo(File(files, k))) throw IOException("could not put $k in place")
            }
            dir.deleteRecursively()
        }

        fun close() { dir.deleteRecursively() }
    }

    private companion object { const val MAIN = "babel.json"; const val FORMAT = 1 }
}
