package com.babel.tower.data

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
}

/** [n]: lessons in the unit, also when they aren't written yet ([ready] = false: planned, shown as 未上线). */
data class UnitInfo(val id: String, val title: String, val goal: String, val n: Int, val stageTitle: String, val lang: String, val ready: Boolean = true)

data class StageInfo(val id: String, val title: String, val units: List<UnitInfo>)

data class LangInfo(val code: String, val name: String, val stages: List<StageInfo>) {
    /** All units of the language in course order. */
    val units: List<UnitInfo> = stages.flatMap { it.units }
}

data class CourseIndex(val langs: Map<String, LangInfo>)

/** A lesson as listed; its contents are read with [CourseRepository.lesson]. */
data class Lesson(val id: String, val title: String, val goal: String = "", val steps: Int = 0, val questions: Int = 0)

data class UnitData(val info: UnitInfo, val title: String, val lessons: List<Lesson>)

data class DictEntry(
    val word: String,
    val reading: String,
    val senses: List<Pair<String, String>>,
    val examples: List<Pair<String, String>>,
    val note: String,
    val tag: String = "",
    val col: String = "",
) {
    val meaning: String get() = senses.joinToString("；") { it.second }
}
