package com.babel.tower.data

import kotlinx.serialization.json.JsonObject

object Langs {
    /** Display / switch order: 日 / 西 / 英. */
    val order = listOf("ja", "es", "en")

    fun short(code: String): String = when (code) {
        "ja" -> "日"
        "es" -> "西"
        "en" -> "英"
        else -> code
    }

    fun long(code: String): String = when (code) {
        "ja" -> "日语"
        "es" -> "西语"
        "en" -> "英语"
        else -> code
    }

    /** Spanish word lists store the noun gender in the reading slot. */
    fun displayReading(code: String, reading: String): String {
        if (code != "es") return reading
        return when (reading.trim()) {
            "m" -> "阳性名词 m."
            "f" -> "阴性名词 f."
            "mf" -> "阴阳同形 m./f."
            else -> reading
        }
    }
}

data class UnitInfo(
    val id: String,
    val title: String,
    val goal: String,
    val n: Int,
    val file: String?,
    val stageTitle: String,
    val lang: String,
)

data class StageInfo(val id: String, val title: String, val units: List<UnitInfo>)

data class LangInfo(val code: String, val name: String, val stages: List<StageInfo>) {
    /** All units of the language in course order. */
    val units: List<UnitInfo> = stages.flatMap { it.units }
}

data class CourseIndex(val langs: Map<String, LangInfo>)

data class Lesson(val id: String, val title: String, val raw: JsonObject)

data class UnitData(val info: UnitInfo, val title: String, val lessons: List<Lesson>)
