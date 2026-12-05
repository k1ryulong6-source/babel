package com.babel.tower.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/** Lenient helpers over kotlinx JsonElement: every accessor tolerates missing / wrong-typed data. */

fun JsonElement?.str(): String? {
    val p = this as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.content
}

fun JsonObject.s(key: String): String? = this[key].str()?.takeIf { it.isNotBlank() }

fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.int(key: String): Int? {
    val p = this[key] as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.intOrNull ?: p.content.trim().toIntOrNull()
}

fun JsonObject.bool(key: String): Boolean {
    val p = this[key] as? JsonPrimitive ?: return false
    if (p is JsonNull) return false
    return p.booleanOrNull ?: false
}

/** Non-blank strings of an array, or a single string as a one-item list. */
fun JsonElement?.strList(): List<String> = when (this) {
    is JsonArray -> this.mapNotNull { it.str()?.takeIf { s -> s.isNotBlank() } }
    is JsonPrimitive -> listOfNotNull(this.str()?.takeIf { it.isNotBlank() })
    else -> emptyList()
}

/** Strings of an array keeping positions (blank / non-string entries become ""). */
fun positional(e: JsonElement?): List<String> = when (e) {
    is JsonArray -> e.map { it.str() ?: "" }
    else -> emptyList()
}

/**
 * Rows of strings: `[[a,b],[c,d]]` → two rows; a flat `[a,b]` → one row.
 */
fun JsonElement?.rows(): List<List<String>> {
    val a = this as? JsonArray ?: return emptyList()
    if (a.isEmpty()) return emptyList()
    return if (a.any { it is JsonArray }) {
        a.mapNotNull { row -> (row as? JsonArray)?.map { it.str() ?: "" } }
    } else {
        listOf(a.map { it.str() ?: "" })
    }
}
