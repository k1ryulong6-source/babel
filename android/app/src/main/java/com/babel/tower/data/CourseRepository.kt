package com.babel.tower.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Reads the course data in assets/curriculum. index.json is parsed once; unit files are
 * parsed on demand (Dispatchers.IO) and kept in a small LRU cache.
 */
class CourseRepository(context: Context) {
    private val assets = context.applicationContext.assets
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    private val indexMutex = Mutex()
    @Volatile
    private var cachedIndex: CourseIndex? = null

    private val unitMutex = Mutex()
    private val unitCache = object : LinkedHashMap<String, UnitData>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, UnitData>?): Boolean = size > 6
    }

    suspend fun index(): CourseIndex = indexMutex.withLock {
        cachedIndex ?: withContext(Dispatchers.IO) {
            runCatching { parseIndex(readJson("curriculum/index.json")) }.getOrElse { CourseIndex(emptyMap()) }
        }.also { cachedIndex = it }
    }

    suspend fun loadUnit(u: UnitInfo): UnitData? {
        val file = u.file ?: return null
        unitMutex.withLock { unitCache[u.id] }?.let { return it }
        val data = withContext(Dispatchers.IO) {
            runCatching { parseUnit(u, readJson(file)) }.getOrNull()
        } ?: return null
        unitMutex.withLock { unitCache[u.id] = data }
        return data
    }

    suspend fun findUnitForLesson(lessonId: String): UnitInfo? {
        val idx = index()
        val unitId = lessonId.substringBeforeLast('.', "")
        val all = idx.langs.values.flatMap { it.units }
        return all.firstOrNull { it.id == unitId } ?: all.firstOrNull { lessonId.startsWith(it.id + ".") }
    }

    private fun readJson(path: String): JsonElement {
        val text = assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }.removePrefix("\uFEFF")
        return json.parseToJsonElement(text)
    }

    private fun parseIndex(root: JsonElement): CourseIndex {
        val langsObj = (root as? JsonObject)?.obj("langs") ?: return CourseIndex(emptyMap())
        val langs = LinkedHashMap<String, LangInfo>()
        for ((code, le) in langsObj) {
            val lo = le as? JsonObject ?: continue
            val stages = lo.arr("stages")?.mapIndexedNotNull stage@{ si, se ->
                val so = se as? JsonObject ?: return@stage null
                val stageTitle = so.s("title") ?: "第 ${si + 1} 阶段"
                val units = so.arr("units")?.mapIndexedNotNull unit@{ ui, ue ->
                    val uo = ue as? JsonObject ?: return@unit null
                    UnitInfo(
                        id = uo.s("id") ?: "$code.${si + 1}.${ui + 1}",
                        title = uo.s("title") ?: "单元 ${ui + 1}",
                        goal = uo.s("goal").orEmpty(),
                        n = uo.int("n") ?: 0,
                        file = uo.s("file"),
                        stageTitle = stageTitle,
                        lang = code,
                    )
                } ?: emptyList()
                StageInfo(so.s("id") ?: "$code.${si + 1}", stageTitle, units)
            } ?: emptyList()
            langs[code] = LangInfo(code, lo.s("name") ?: code, stages)
        }
        return CourseIndex(langs)
    }

    private fun parseUnit(info: UnitInfo, root: JsonElement): UnitData {
        val o = root as? JsonObject ?: return UnitData(info, info.title, emptyList())
        val lessons = o.arr("lessons")?.mapIndexedNotNull { i, e ->
            val lo = e as? JsonObject ?: return@mapIndexedNotNull null
            Lesson(
                id = lo.s("id") ?: "${info.id}.${i + 1}",
                title = lo.s("title") ?: "第 ${i + 1} 课",
                raw = lo,
            )
        } ?: emptyList()
        return UnitData(info, o.s("title") ?: info.title, lessons)
    }
}
