package com.babel.tower.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.babel.tower.data.CourseIndex
import com.babel.tower.data.CourseRepository
import com.babel.tower.data.Dictionary
import com.babel.tower.data.Lesson
import com.babel.tower.data.Progress
import com.babel.tower.data.Speaker
import com.babel.tower.data.UnitInfo
import kotlin.math.max

class AppModel(context: Context) {
    val repo = CourseRepository(context)
    val progress = Progress(context)
    val dict = Dictionary(context)
    val speaker: Speaker = Speaker(context)
    var index by mutableStateOf<CourseIndex?>(null)

    suspend fun load() {
        if (index == null) index = repo.index()
    }

    fun units(lang: String = progress.lang): List<UnitInfo> = index?.langs?.get(lang)?.units.orEmpty()

    fun lessonId(u: UnitInfo, i: Int) = "${u.id}.${i + 1}"

    /** First lesson of the language (in course order) that is not laid yet. */
    fun next(lang: String = progress.lang): Pair<UnitInfo, Int>? {
        for (u in units(lang)) {
            for (i in 0 until u.n) if (lessonId(u, i) !in progress.done) return u to i
        }
        return null
    }

    fun laidCount(lang: String = progress.lang) = units(lang).sumOf { u -> (0 until u.n).count { lessonId(u, it) in progress.done } }
    fun totalCount(lang: String = progress.lang) = units(lang).sumOf { it.n }
}

sealed interface Route {
    data class Main(val tab: Tab) : Route
    data class LessonR(val unit: UnitInfo, val index: Int) : Route
    data class DoneR(val unit: UnitInfo, val lesson: Lesson) : Route
}

@Composable
fun BabelApp(model: AppModel, start: Route = Route.Main(Tab.Home)) {
    LaunchedEffect(Unit) { model.load() }
    val stack = remember { mutableStateListOf(start) }
    fun go(r: Route) { stack.add(r) }
    fun replace(r: Route) { stack.removeAt(stack.lastIndex); stack.add(r) }
    fun tab(t: Tab) { stack.clear(); stack.add(Route.Main(t)) }
    BackHandler(stack.size > 1) { stack.removeAt(stack.lastIndex) }

    PixelRoot {
            when (val r = stack.last()) {
                is Route.Main -> when (r.tab) {
                    Tab.Home -> HomeScreen(model, onTab = ::tab, onLesson = { un, i -> go(Route.LessonR(un, i)) })
                    Tab.Course -> CourseScreen(model, onTab = ::tab, onLesson = { un, i -> go(Route.LessonR(un, i)) })
                    Tab.Review -> ReviewScreen(model, onTab = ::tab)
                    Tab.Dict -> DictScreen(model, onTab = ::tab)
                }
                is Route.LessonR -> LessonScreen(
                    model, r.unit, r.index,
                    onClose = { stack.removeAt(stack.lastIndex) },
                    onFinish = { lesson -> replace(Route.DoneR(r.unit, lesson)) },
                )
                is Route.DoneR -> DoneScreen(model, r.unit, r.lesson, onBack = { tab(Tab.Home) })
            }
    }
}

/** Sets the art-pixel scale (device px per art px) from the screen width. */
@Composable
fun PixelRoot(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = max(1, constraints.maxWidth / 195).toFloat()
        CompositionLocalProvider(LocalU provides u) { content() }
    }
}
