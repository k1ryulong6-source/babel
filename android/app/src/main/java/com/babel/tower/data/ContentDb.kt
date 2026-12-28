package com.babel.tower.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.zip.InflaterInputStream

/**
 * content.db: the course and the dictionaries, compiled by tools/build_content.py and shipped as one asset. SQLite
 * can't read inside the APK, so it is copied out once for each new content version. Read-only; call off the main thread.
 */
class ContentDb(context: Context) {
    private val app = context.applicationContext
    private val dir = File(app.noBackupFilesDir, "content")

    val db: SQLiteDatabase by lazy { SQLiteDatabase.openDatabase(unpacked().path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS) }

    /** Changes with every change of the course or the word lists. */
    val version: String by lazy { app.assets.open("content.version").use { it.readBytes().decodeToString().trim() } }

    private fun unpacked(): File {
        val file = File(dir, "$version.db")
        if (file.exists()) return file
        dir.mkdirs()
        // the old version goes first: two of them may not fit on a full phone
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, "$version.part")
        app.assets.open("content.db").use { from -> part.outputStream().use { from.copyTo(it, 1 shl 18); it.fd.sync() } }
        if (!part.renameTo(file)) throw IOException("could not rename $part")
        return file
    }

    /** Every row of a query, read with [row]. */
    fun <T> all(sql: String, vararg args: String, row: (Cursor) -> T): List<T> =
        db.rawQuery(sql, args).use { c -> ArrayList<T>(c.count).also { out -> while (c.moveToNext()) out += row(c) } }

    fun <T> one(sql: String, vararg args: String, row: (Cursor) -> T): T? = db.rawQuery(sql, args).use { if (it.moveToFirst()) row(it) else null }

    /** A large binary kept in parts, because a row over 2 MB can't be read on Android. */
    fun blob(name: String): ByteArray = unzip(all("SELECT data FROM blob WHERE name=? ORDER BY part", name) { it.getBlob(0) }.fold(ByteArray(0)) { a, b -> a + b })

    companion object {
        fun unzip(b: ByteArray): ByteArray = InflaterInputStream(ByteArrayInputStream(b)).use { it.readBytes() }
    }
}
