package com.babel.tower.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * babel.db: everything the learner has done. Changes are single rows written in order on one background thread, so
 * answering a question never waits for the disk and never rewrites the whole history.
 */
class UserDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "babel.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }

    private val writer = Executors.newSingleThreadExecutor { Thread(it, "babel-db") }
    private val latest = ConcurrentHashMap<String, (SQLiteDatabase) -> Unit>()

    override fun onCreate(db: SQLiteDatabase) = SCHEMA.trim().split(";\n").filter { it.isNotBlank() }.forEach { db.execSQL(it) }

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

    /** All of [block] is written, or none of it. */
    fun write(block: (SQLiteDatabase) -> Unit) { writer.execute { now(block) } }

    /** Like [write], but of several waiting writes with the same [key] only the last is done (text being typed). */
    fun writeLatest(key: String, block: (SQLiteDatabase) -> Unit) {
        if (latest.put(key, block) == null) writer.execute { latest.remove(key)?.let(::now) }
    }

    private fun now(block: (SQLiteDatabase) -> Unit) {
        try { inTransaction(block) } catch (e: Exception) { Log.e("babel", "progress not saved", e) }
    }

    fun <T> inTransaction(block: (SQLiteDatabase) -> T): T = writableDatabase.let { db ->
        db.beginTransaction()
        try { block(db).also { db.setTransactionSuccessful() } } finally { db.endTransaction() }
    }

    fun <T> all(sql: String, vararg args: String, row: (Cursor) -> T): List<T> =
        writableDatabase.rawQuery(sql, args).use { c -> ArrayList<T>(c.count).also { out -> while (c.moveToNext()) out += row(c) } }

    /** Waits until everything asked for so far is on disk. */
    fun flush() { writer.submit {}.get(5, TimeUnit.SECONDS) }

    private val tables get() = all("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name<>'android_metadata'") { it.getString(0) }

    /** Every row of every table, for a backup: table → {"cols": […], "rows": [[…]…]}. */
    fun dump(): JsonObject = inTransaction { db ->
        JsonObject(tables.associateWith { t ->
            db.rawQuery("SELECT * FROM $t", null).use { c ->
                val rows = ArrayList<JsonArray>(c.count)
                while (c.moveToNext()) rows += JsonArray(c.columnNames.indices.map { i ->
                    when (c.getType(i)) { Cursor.FIELD_TYPE_NULL -> JsonNull; Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(c.getLong(i)); Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(c.getDouble(i)); else -> JsonPrimitive(c.getString(i)) }
                })
                JsonObject(mapOf("cols" to JsonArray(c.columnNames.map(::JsonPrimitive)), "rows" to JsonArray(rows)))
            }
        })
    }

    /** Puts a [dump] in the place of what is here, all of it or, if anything goes wrong, nothing. */
    fun load(dump: JsonObject) = inTransaction { db ->
        for (t in tables) {
            db.execSQL("DELETE FROM $t")
            val o = dump[t] as? JsonObject ?: continue
            val here = db.rawQuery("SELECT * FROM $t LIMIT 0", null).use { it.columnNames.toSet() }
            // columns this version doesn't know are left out; ones it has more take their default
            val cols = (o["cols"] as JsonArray).map { (it as JsonPrimitive).content }.withIndex().filter { it.value in here }
            val sql = "INSERT INTO $t(${cols.joinToString(",") { it.value }}) VALUES(${cols.joinToString(",") { "?" }})"
            for (r in o["rows"] as JsonArray) db.execSQL(sql, cols.map { (i, _) ->
                val v = (r as JsonArray)[i] as JsonPrimitive
                when { v is JsonNull -> null; v.isString -> v.content; else -> v.content.toLongOrNull() ?: v.content.toDouble() }
            }.toTypedArray())
        }
    }

    private companion object {
        // word.due and the like are epoch days; review.at is milliseconds
        const val SCHEMA = """
CREATE TABLE kv(key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE lesson(id TEXT PRIMARY KEY, state TEXT NOT NULL, day INTEGER NOT NULL, score REAL, seconds INTEGER NOT NULL DEFAULT 0, carried INTEGER NOT NULL DEFAULT 0);
CREATE TABLE started(lesson TEXT PRIMARY KEY, state TEXT NOT NULL, progress REAL NOT NULL, at INTEGER NOT NULL);
CREATE TABLE recall(lesson TEXT NOT NULL, round TEXT NOT NULL, due INTEGER NOT NULL, tries INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(lesson, round));
CREATE TABLE word(lang TEXT NOT NULL, word TEXT NOT NULL, lesson TEXT NOT NULL, reading TEXT NOT NULL, meaning TEXT NOT NULL, ex TEXT NOT NULL, ex_zh TEXT NOT NULL, added INTEGER NOT NULL,
  stability REAL NOT NULL, difficulty REAL NOT NULL, last INTEGER NOT NULL, due INTEGER NOT NULL, reps INTEGER NOT NULL, lapses INTEGER NOT NULL, PRIMARY KEY(lang, word));
CREATE TABLE review(at INTEGER NOT NULL, lang TEXT NOT NULL, word TEXT NOT NULL, ask TEXT NOT NULL, rating INTEGER NOT NULL, millis INTEGER NOT NULL);
CREATE TABLE day(lang TEXT NOT NULL, day INTEGER NOT NULL, seconds INTEGER NOT NULL DEFAULT 0, lessons INTEGER NOT NULL DEFAULT 0, words INTEGER NOT NULL DEFAULT 0, reviews INTEGER NOT NULL DEFAULT 0, correct INTEGER NOT NULL DEFAULT 0, recalls INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(lang, day));
CREATE TABLE legacy(key TEXT PRIMARY KEY, value TEXT NOT NULL);
"""
    }
}
