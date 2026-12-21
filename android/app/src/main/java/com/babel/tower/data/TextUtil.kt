package com.babel.tower.data

private val BR = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^>]*>")
private val SPACES = Regex("\\s+")

fun decodeEntities(s: String): String {
    if (!s.contains('&')) return s
    return s.replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}

fun stripHtml(s: String): String = decodeEntities(s.replace(BR, "\n").replace(TAG, ""))

/** Fill-in answers: case-insensitive, trimmed, leading/trailing punctuation ignored. */
fun normFill(s: String): String =
    stripHtml(s).lowercase().trim().trim { !it.isLetterOrDigit() }.replace(SPACES, " ")

/** Translation answers: lowercase, all punctuation and whitespace removed. */
fun normTranslate(s: String): String = stripHtml(s).lowercase().filter { it.isLetterOrDigit() }

/** Word-order answers: compared ignoring whitespace. */
fun normOrder(s: String): String = stripHtml(s).filter { !it.isWhitespace() }
