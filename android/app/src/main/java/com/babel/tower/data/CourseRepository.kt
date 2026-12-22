package com.babel.tower.data

import com.babel.core.CourseJson
import com.babel.core.LessonDoc
import com.babel.core.Question
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The course in content.db: the index of all units, the list of a unit's lessons, and one lesson at a time. */
class CourseRepository(private val content: ContentDb) {
    private val mutex = Mutex()
    private var cached: CourseIndex? = null

    suspend fun index(): CourseIndex = mutex.withLock { cached ?: withContext(Dispatchers.IO) { readIndex() }.also { cached = it } }

    private fun readIndex(): CourseIndex {
        val stages = content.all("SELECT id, lang, title FROM stage ORDER BY lang, ord") { Triple(it.getString(0), it.getString(1), it.getString(2)) }
        val titles = stages.associate { it.first to it.third }
        val units = content.all("SELECT stage, id, title, goal, n, lang, ready FROM unit ORDER BY ord") {
            it.getString(0) to UnitInfo(it.getString(1), it.getString(2), it.getString(3), it.getInt(4), titles[it.getString(0)].orEmpty(), it.getString(5), it.getInt(6) == 1)
        }.groupBy({ it.first }, { it.second })
        return CourseIndex(Langs.order.associateWith { l ->
            LangInfo(l, Langs.long(l), stages.filter { it.second == l }.map { (id, _, title) -> StageInfo(id, title, units[id].orEmpty()) })
        })
    }

    /** The unit's lessons; none while it isn't [UnitInfo.ready]. */
    suspend fun loadUnit(u: UnitInfo): UnitData = withContext(Dispatchers.IO) {
        UnitData(u, u.title, content.all("SELECT id, title, goal, steps, questions FROM lesson WHERE unit=? ORDER BY ord", u.id) {
            Lesson(it.getString(0), it.getString(1), it.getString(2), it.getInt(3), it.getInt(4))
        })
    }

    suspend fun lesson(id: String): LessonDoc? = withContext(Dispatchers.IO) {
        content.one("SELECT body FROM lesson WHERE id=?", id) { it.getBlob(0) }?.let { CourseJson.lesson(ContentDb.unzip(it).decodeToString()) }
    }

    /** The questions a lesson wants asked again on the next day ("d1") or after a week ("w1"). */
    suspend fun review(id: String, round: String): List<Question> = withContext(Dispatchers.IO) {
        content.one("SELECT review FROM lesson WHERE id=?", id) { it.getBlob(0) }?.let { CourseJson.review(ContentDb.unzip(it).decodeToString())[round] }.orEmpty()
    }

    /** Units of the course before v3 → the units that cover them now. */
    suspend fun moved(): Map<String, List<String>> = withContext(Dispatchers.IO) {
        content.all("SELECT old, new FROM migrate ORDER BY old, ord") { it.getString(0) to it.getString(1) }.groupBy({ it.first }, { it.second })
    }
}
